/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/HashMap.h>
#include <AK/Noncopyable.h>
#include <AK/OwnPtr.h>
#include <LibGfx/Bitmap.h>
#include <LibGfx/Color.h>
#include <LibGfx/Forward.h>
#include <LibGfx/Size.h>

#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>

struct ANativeWindow;

namespace AndroidUI {

// Has the graphics chip copy the frames of the Compositor into a window.
//
// NB: The system can also show the image of a frame itself, as a layer above the window, which saves the copy. What becomes
//     of such a layer differs between devices though: some stretch it along with the window, and nothing of the page is to
//     be seen. Every device has to show what is painted into the window.
class FramePainter {
    AK_MAKE_NONCOPYABLE(FramePainter);
    AK_MAKE_NONMOVABLE(FramePainter);

public:
    AK_ALLOC_WITH_KMALLOC;

    static OwnPtr<FramePainter> create(ANativeWindow*);
    ~FramePainter();

    enum class Outcome {
        Shown,
        // There is nothing in the image, not even a background. The GPU of the Compositor paints elsewhere, or not at all.
        Empty,
        Failed,
    };

    // The frame is in the top left of the image. The background is around it while the window is larger.
    Outcome paint(Gfx::AndroidHardwareBuffer const&, Gfx::IntSize frame_size, Gfx::Color background);
    Outcome paint(Gfx::Bitmap const&, Gfx::IntSize frame_size, Gfx::Color background);

private:
    explicit FramePainter(EGLSurface);

    // An image of the Compositor as the graphics chip reads it.
    struct Image {
        EGLImageKHR image { EGL_NO_IMAGE_KHR };
        GLuint texture { 0 };
    };

    // Waits until the graphics chip has read the last image, which then can be painted into again.
    void finish_reading();
    Optional<GLuint> texture_of(Gfx::AndroidHardwareBuffer const&);
    Outcome draw(GLenum target, GLuint texture, Gfx::IntSize frame_size, Gfx::IntSize image_size, bool has_blue_first, Gfx::Color background);
    bool is_empty(GLenum target, GLuint texture);
    void forget_images();

    EGLSurface m_surface { EGL_NO_SURFACE };
    HashMap<u64, Image> m_images;
    GLuint m_bitmap_texture { 0 };
    EGLSyncKHR m_last_read { EGL_NO_SYNC_KHR };
    // How many frames are still looked at, to find out whether there is anything in them.
    int m_frames_to_check { 6 };
};

}
