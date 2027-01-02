/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/Array.h>
#include <AK/Format.h>
#include <AK/Mutex.h>
#include <AK/NeverDestroyed.h>
#include <LibGfx/AndroidHardwareBuffer.h>
#include <UI/Android/native/FramePainter.h>

#include <GLES2/gl2ext.h>
#include <android/hardware_buffer.h>
#include <android/native_window.h>

namespace AndroidUI {

// The corners of the frame, as parts of the window, and the part of the image that the frame is in.
static constexpr char const* vertex_program = R"~~~(#version 300 es
uniform vec4 area;
out vec2 place;
void main()
{
    vec2 corner = vec2(gl_VertexID & 1, gl_VertexID >> 1);
    place = corner * area.zw;
    gl_Position = vec4(corner.x * area.x * 2.0 - 1.0, 1.0 - corner.y * area.y * 2.0, 0.0, 1.0);
}
)~~~";

static constexpr char const* image_program = R"~~~(#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
uniform samplerExternalOES page;
uniform vec2 kind;
in vec2 place;
out vec4 color;
void main()
{
    color = texture(page, place);
    color.a = max(color.a, kind.y);
}
)~~~";

static constexpr char const* bitmap_program = R"~~~(#version 300 es
precision highp float;
uniform sampler2D page;
// Whether blue comes first, and whether what is not painted on is to look as if it was.
uniform vec2 kind;
in vec2 place;
out vec4 color;
void main()
{
    color = texture(page, place);
    if (kind.x > 0.5)
        color = color.bgra;
    color.a = max(color.a, kind.y);
}
)~~~";

struct Program {
    GLuint name { 0 };
    GLint area { -1 };
    GLint kind { -1 };
};

// What all windows share. It lives for as long as the process does.
struct Graphics {
    EGLDisplay display { EGL_NO_DISPLAY };
    EGLConfig config { nullptr };
    EGLContext context { EGL_NO_CONTEXT };
    PFNEGLGETNATIVECLIENTBUFFERANDROIDPROC get_native_client_buffer { nullptr };
    PFNEGLCREATEIMAGEKHRPROC create_image { nullptr };
    PFNEGLDESTROYIMAGEKHRPROC destroy_image { nullptr };
    PFNEGLCREATESYNCKHRPROC create_sync { nullptr };
    PFNEGLDESTROYSYNCKHRPROC destroy_sync { nullptr };
    PFNEGLCLIENTWAITSYNCKHRPROC wait_for_sync { nullptr };
    PFNGLEGLIMAGETARGETTEXTURE2DOESPROC set_image_of_texture { nullptr };

    bool has_everything() const
    {
        return context != EGL_NO_CONTEXT && get_native_client_buffer && create_image && destroy_image && create_sync && destroy_sync && wait_for_sync && set_image_of_texture;
    }
};

static Graphics const& graphics()
{
    static Graphics const graphics = [] {
        Graphics result;
        result.display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        if (result.display == EGL_NO_DISPLAY || !eglInitialize(result.display, nullptr, nullptr))
            return result;
        static constexpr Array<EGLint, 13> wanted_config { EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT, EGL_SURFACE_TYPE, EGL_WINDOW_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE };
        EGLint count = 0;
        if (!eglChooseConfig(result.display, wanted_config.data(), &result.config, 1, &count) || count == 0)
            return result;
        static constexpr Array<EGLint, 3> wanted_context { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE };
        result.context = eglCreateContext(result.display, result.config, EGL_NO_CONTEXT, wanted_context.data());

        auto find = [](auto& function, char const* name) { function = reinterpret_cast<RemoveReference<decltype(function)>>(eglGetProcAddress(name)); };
        find(result.get_native_client_buffer, "eglGetNativeClientBufferANDROID");
        find(result.create_image, "eglCreateImageKHR");
        find(result.destroy_image, "eglDestroyImageKHR");
        find(result.create_sync, "eglCreateSyncKHR");
        find(result.destroy_sync, "eglDestroySyncKHR");
        find(result.wait_for_sync, "eglClientWaitSyncKHR");
        find(result.set_image_of_texture, "glEGLImageTargetTexture2DOES");
        return result;
    }();
    return graphics;
}

// Lets this thread use the graphics chip for as long as it lasts.
//
// NB: The thread of the engine paints, and that of the window takes surfaces away. Only one thread at a time can have the
//     context, so none of them keeps it.
class Turn {
    AK_MAKE_NONCOPYABLE(Turn);
    AK_MAKE_NONMOVABLE(Turn);

public:
    explicit Turn(EGLSurface surface)
    {
        mutex().lock();
        m_is_ours = eglMakeCurrent(graphics().display, surface, surface, graphics().context) == EGL_TRUE;
    }
    ~Turn()
    {
        eglMakeCurrent(graphics().display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        mutex().unlock();
    }

    bool is_ours() const { return m_is_ours; }

private:
    static Mutex& mutex()
    {
        static NeverDestroyed<Mutex> mutex;
        return *mutex;
    }

    bool m_is_ours { false };
};

static GLuint compile(GLenum kind, char const* source)
{
    auto shader = glCreateShader(kind);
    glShaderSource(shader, 1, &source, nullptr);
    glCompileShader(shader);
    GLint is_compiled = GL_FALSE;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &is_compiled);
    if (is_compiled == GL_TRUE)
        return shader;
    Array<char, 512> message {};
    glGetShaderInfoLog(shader, message.size(), nullptr, message.data());
    warnln("The program that shows frames does not compile: {}", message.data());
    glDeleteShader(shader);
    return 0;
}

// NB: This needs the context to be current, so the first window makes the programs.
static Program const& program_for(GLenum target)
{
    static Array<Program, 2> programs;
    auto& program = programs[target == GL_TEXTURE_EXTERNAL_OES ? 0 : 1];
    if (program.name != 0)
        return program;
    auto vertex_shader = compile(GL_VERTEX_SHADER, vertex_program);
    auto fragment_shader = compile(GL_FRAGMENT_SHADER, target == GL_TEXTURE_EXTERNAL_OES ? image_program : bitmap_program);
    if (vertex_shader != 0 && fragment_shader != 0) {
        auto name = glCreateProgram();
        glAttachShader(name, vertex_shader);
        glAttachShader(name, fragment_shader);
        glLinkProgram(name);
        GLint is_linked = GL_FALSE;
        glGetProgramiv(name, GL_LINK_STATUS, &is_linked);
        if (is_linked == GL_TRUE)
            program = { name, glGetUniformLocation(name, "area"), glGetUniformLocation(name, "kind") };
        else
            glDeleteProgram(name);
    }
    glDeleteShader(vertex_shader);
    glDeleteShader(fragment_shader);
    return program;
}

OwnPtr<FramePainter> FramePainter::create(ANativeWindow* window)
{
    auto const& graphics = AndroidUI::graphics();
    if (!graphics.has_everything())
        return {};
    EGLint format = 0;
    eglGetConfigAttrib(graphics.display, graphics.config, EGL_NATIVE_VISUAL_ID, &format);
    // The buffers of the window have the size of the window.
    if (ANativeWindow_setBuffersGeometry(window, 0, 0, format) != 0)
        return {};
    auto surface = eglCreateWindowSurface(graphics.display, graphics.config, window, nullptr);
    if (surface == EGL_NO_SURFACE) {
        warnln("There is no surface for the window: {:#x}", eglGetError());
        return {};
    }
    return adopt_own(*new FramePainter(surface));
}

FramePainter::FramePainter(EGLSurface surface)
    : m_surface(surface)
{
    // NB: The Compositor paints in the rhythm of the screen already. Waiting for the screen here as well would only hold up
    //     what the engine has to say.
    Turn turn { surface };
    if (turn.is_ours())
        eglSwapInterval(graphics().display, 0);
}

FramePainter::~FramePainter()
{
    {
        Turn turn { m_surface };
        finish_reading();
        if (turn.is_ours()) {
            forget_images();
            if (m_bitmap_texture != 0)
                glDeleteTextures(1, &m_bitmap_texture);
        }
    }
    eglDestroySurface(graphics().display, m_surface);
}

void FramePainter::forget_images()
{
    for (auto const& entry : m_images) {
        glDeleteTextures(1, &entry.value.texture);
        graphics().destroy_image(graphics().display, entry.value.image);
    }
    m_images.clear();
}

Optional<GLuint> FramePainter::texture_of(Gfx::AndroidHardwareBuffer const& buffer)
{
    // The Compositor has a few images that it paints into in turn, and gets new ones when the page changes its size.
    static constexpr size_t maximum_number_of_images = 8;
    u64 id = 0;
    if (AHardwareBuffer_getId(buffer.buffer(), &id) != 0)
        return {};
    if (auto known = m_images.get(id); known.has_value())
        return known->texture;
    if (m_images.size() >= maximum_number_of_images)
        forget_images();

    auto const& graphics = AndroidUI::graphics();
    static constexpr Array<EGLint, 3> attributes { EGL_IMAGE_PRESERVED_KHR, EGL_TRUE, EGL_NONE };
    Image image;
    image.image = graphics.create_image(graphics.display, EGL_NO_CONTEXT, EGL_NATIVE_BUFFER_ANDROID, graphics.get_native_client_buffer(buffer.buffer()), attributes.data());
    if (image.image == EGL_NO_IMAGE_KHR) {
        warnln("The graphics chip cannot read a frame: {:#x}", eglGetError());
        return {};
    }
    glGenTextures(1, &image.texture);
    glBindTexture(GL_TEXTURE_EXTERNAL_OES, image.texture);
    glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    graphics.set_image_of_texture(GL_TEXTURE_EXTERNAL_OES, static_cast<GLeglImageOES>(image.image));
    m_images.set(id, image);
    return image.texture;
}

FramePainter::Outcome FramePainter::paint(Gfx::AndroidHardwareBuffer const& buffer, Gfx::IntSize frame_size, Gfx::Color background)
{
    Turn turn { m_surface };
    if (!turn.is_ours())
        return Outcome::Failed;
    auto texture = texture_of(buffer);
    if (!texture.has_value())
        return Outcome::Failed;
    if (m_frames_to_check > 0) {
        --m_frames_to_check;
        if (is_empty(GL_TEXTURE_EXTERNAL_OES, *texture))
            return Outcome::Empty;
    }
    return draw(GL_TEXTURE_EXTERNAL_OES, *texture, frame_size, buffer.size(), false, background);
}

FramePainter::Outcome FramePainter::paint(Gfx::Bitmap const& bitmap, Gfx::IntSize frame_size, Gfx::Color background)
{
    Turn turn { m_surface };
    if (!turn.is_ours())
        return Outcome::Failed;
    if (m_bitmap_texture == 0) {
        glGenTextures(1, &m_bitmap_texture);
        glBindTexture(GL_TEXTURE_2D, m_bitmap_texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }
    glBindTexture(GL_TEXTURE_2D, m_bitmap_texture);
    glPixelStorei(GL_UNPACK_ROW_LENGTH, static_cast<GLint>(bitmap.pitch() / sizeof(u32)));
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, bitmap.width(), bitmap.height(), 0, GL_RGBA, GL_UNSIGNED_BYTE, bitmap.scanline(0));
    glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
    auto has_blue_first = bitmap.format() != Gfx::BitmapFormat::RGBA8888 && bitmap.format() != Gfx::BitmapFormat::RGBx8888;
    return draw(GL_TEXTURE_2D, m_bitmap_texture, frame_size, bitmap.size(), has_blue_first, background);
}

FramePainter::Outcome FramePainter::draw(GLenum target, GLuint texture, Gfx::IntSize frame_size, Gfx::IntSize image_size, bool has_blue_first, Gfx::Color background)
{
    auto const& graphics = AndroidUI::graphics();
    EGLint width = 0;
    EGLint height = 0;
    if (!eglQuerySurface(graphics.display, m_surface, EGL_WIDTH, &width) || !eglQuerySurface(graphics.display, m_surface, EGL_HEIGHT, &height) || width <= 0 || height <= 0)
        return Outcome::Failed;
    auto const& program = program_for(target);
    if (program.name == 0)
        return Outcome::Failed;

    finish_reading();
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glDisable(GL_BLEND);
    glViewport(0, 0, width, height);
    if (frame_size.width() < width || frame_size.height() < height) {
        glClearColor(background.red() / 255.f, background.green() / 255.f, background.blue() / 255.f, 1);
        glClear(GL_COLOR_BUFFER_BIT);
    }
    glUseProgram(program.name);
    glActiveTexture(GL_TEXTURE0);
    glBindTexture(target, texture);
    // NB: While the page changes its size, the frames still have the size from before for a moment. They stay as they are in
    //     the corner then, rather than being stretched.
    glUniform4f(program.area,
        static_cast<float>(frame_size.width()) / static_cast<float>(width), static_cast<float>(frame_size.height()) / static_cast<float>(height),
        static_cast<float>(frame_size.width()) / static_cast<float>(image_size.width()), static_cast<float>(frame_size.height()) / static_cast<float>(image_size.height()));
    glUniform2f(program.kind, has_blue_first ? 1 : 0, 1);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    m_last_read = graphics.create_sync(graphics.display, EGL_SYNC_FENCE_KHR, nullptr);
    return eglSwapBuffers(graphics.display, m_surface) ? Outcome::Shown : Outcome::Failed;
}

// The Compositor leaves no pixel of a frame transparent. An image that has nothing but those was never painted into.
bool FramePainter::is_empty(GLenum target, GLuint texture)
{
    static constexpr int side = 8;
    auto const& program = program_for(target);
    if (program.name == 0)
        return false;
    GLuint small = 0;
    GLuint framebuffer = 0;
    glGenTextures(1, &small);
    glBindTexture(GL_TEXTURE_2D, small);
    glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, side, side);
    glGenFramebuffers(1, &framebuffer);
    glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, small, 0);
    Array<u8, side * side * 4> pixels {};
    pixels[3] = 0xff;
    if (glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) {
        glViewport(0, 0, side, side);
        glDisable(GL_BLEND);
        glUseProgram(program.name);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(target, texture);
        glUniform4f(program.area, 1, 1, 1, 1);
        glUniform2f(program.kind, 0, 0);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        glReadPixels(0, 0, side, side, GL_RGBA, GL_UNSIGNED_BYTE, pixels.data());
    }
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glDeleteFramebuffers(1, &framebuffer);
    glDeleteTextures(1, &small);
    for (size_t i = 3; i < pixels.size(); i += 4) {
        if (pixels[i] != 0)
            return false;
    }
    return true;
}

void FramePainter::finish_reading()
{
    // NB: No driver takes this long to read an image. This only keeps one that hangs from holding up the engine for good.
    static constexpr EGLTimeKHR timeout_in_nanoseconds = 250'000'000;
    if (m_last_read == EGL_NO_SYNC_KHR)
        return;
    auto const& graphics = AndroidUI::graphics();
    graphics.wait_for_sync(graphics.display, m_last_read, EGL_SYNC_FLUSH_COMMANDS_BIT_KHR, timeout_in_nanoseconds);
    graphics.destroy_sync(graphics.display, m_last_read);
    m_last_read = EGL_NO_SYNC_KHR;
}

}
