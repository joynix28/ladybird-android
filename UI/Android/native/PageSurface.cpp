/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/HashMap.h>
#include <AK/OwnPtr.h>
#include <LibGfx/AndroidHardwareBuffer.h>
#include <UI/Android/native/Engine.h>
#include <UI/Android/native/PageSurface.h>

#include <android/data_space.h>
#include <android/native_window.h>
#include <android/surface_control.h>
#include <poll.h>
#include <string.h>
#include <unistd.h>

namespace AndroidUI {

PresentedFrame::~PresentedFrame()
{
    if (!m_has_backing_store.load())
        return;
    // NB: The last one to hold on to the frame can be a thread of the system.
    Engine::the().post([page_id = m_page_id, bitmap_id = m_bitmap_id] {
        Engine::the().release_backing_store(page_id, bitmap_id);
    });
}

PageSurface& PageSurface::of_window(u32 window)
{
    // NB: Tabs hold on to the surface of their window, so none ever goes away. There are as few as there are windows.
    static NeverDestroyed<Mutex> mutex;
    static NeverDestroyed<HashMap<u32, PageSurface*>> surfaces;
    MutexLocker locker(*mutex);
    return *surfaces->ensure(window, [] { return new PageSurface; });
}

PageSurface& PageSurface::of_picture_in_picture()
{
    static NeverDestroyed<PageSurface> surface;
    return *surface;
}

void PageSurface::set_window(ANativeWindow* window)
{
    RefPtr<PresentedFrame> frame_that_left_the_screen;
    MutexLocker locker(m_mutex);
    if (m_frames) {
        auto* transaction = ASurfaceTransaction_create();
        ASurfaceTransaction_reparent(transaction, m_frames, nullptr);
        ASurfaceTransaction_apply(transaction);
        ASurfaceTransaction_delete(transaction);
        ASurfaceControl_release(m_frames);
        m_frames = nullptr;
    }
    frame_that_left_the_screen = move(m_frame_on_screen);
    if (m_window)
        ANativeWindow_release(m_window);
    m_window = window;
    m_buffer_size = {};
    m_painted_background_color = {};
}

bool PageSurface::has_window() const
{
    MutexLocker locker(m_mutex);
    return m_window != nullptr;
}

void PageSurface::set_background_color(Gfx::Color color)
{
    MutexLocker locker(m_mutex);
    m_background_color = color;
    if (m_frames)
        paint_background();
}

// NB: The system stretches the buffers of the window over all of it, so a few pixels are enough for a color.
void PageSurface::paint_background()
{
    static constexpr int side = 4;
    if (!m_window || m_painted_background_color == m_background_color)
        return;
    if (m_buffer_size != Gfx::IntSize { side, side }) {
        if (ANativeWindow_setBuffersGeometry(m_window, side, side, WINDOW_FORMAT_RGBX_8888) != 0)
            return;
        m_buffer_size = { side, side };
    }
    ANativeWindow_Buffer buffer;
    if (ANativeWindow_lock(m_window, &buffer, nullptr) != 0)
        return;
    auto pixel = 0xff000000u | (static_cast<u32>(m_background_color.blue()) << 16) | (static_cast<u32>(m_background_color.green()) << 8) | m_background_color.red();
    auto* pixels = static_cast<u32*>(buffer.bits);
    for (int y = 0; y < buffer.height; ++y) {
        for (int x = 0; x < min(buffer.width, buffer.stride); ++x)
            pixels[y * buffer.stride + x] = pixel;
    }
    if (ANativeWindow_unlockAndPost(m_window) == 0)
        m_painted_background_color = m_background_color;
}

// The frame that a newer one takes the place of on the screen.
struct ReplacedFrame {
    AK_ALLOC_WITH_KMALLOC;

    ASurfaceControl* layer { nullptr };
    RefPtr<PresentedFrame> frame;
};

static void wait_for_fence(int fence)
{
    // NB: No frame stays on the screen for this long once there is a newer one. This only keeps a driver that never lets
    //     go of an image from holding up the frames after it for good.
    static constexpr int timeout_in_milliseconds = 500;
    pollfd descriptor { .fd = fence, .events = POLLIN, .revents = 0 };
    while (poll(&descriptor, 1, timeout_in_milliseconds) < 0 && errno == EINTR) { }
    close(fence);
}

// The system calls this on a thread of its own once the newer frame is on the screen.
static void did_replace_frame(void* context, ASurfaceTransactionStats* stats)
{
    auto replaced = adopt_own(*static_cast<ReplacedFrame*>(context));
    if (auto fence = ASurfaceTransactionStats_getPreviousReleaseFenceFd(stats, replaced->layer); fence >= 0)
        wait_for_fence(fence);
    ASurfaceControl_release(replaced->layer);
}

bool PageSurface::show(Gfx::AndroidHardwareBuffer const& buffer, Gfx::IntSize frame_size, RefPtr<PresentedFrame> frame)
{
    MutexLocker locker(m_mutex);
    if (!m_window)
        return false;
    Gfx::IntSize size { min(frame_size.width(), buffer.size().width()), min(frame_size.height(), buffer.size().height()) };
    if (size.is_empty())
        return false;

    paint_background();
    if (!m_frames) {
        m_frames = ASurfaceControl_createFromWindow(m_window, "Page");
        if (!m_frames)
            return false;
    }

    auto* transaction = ASurfaceTransaction_create();
    ASurfaceTransaction_setBuffer(transaction, m_frames, buffer.buffer(), -1);
    ASurfaceTransaction_setBufferDataSpace(transaction, m_frames, ADATASPACE_SRGB);
    ASurfaceTransaction_setBufferTransparency(transaction, m_frames, ASURFACE_TRANSACTION_TRANSPARENCY_OPAQUE);
    // NB: While the page changes its size, the frames still have the size from before for a moment. They stay as they are
    //     in the corner then, rather than being stretched.
    ARect area { 0, 0, size.width(), size.height() };
    ASurfaceTransaction_setGeometry(transaction, m_frames, area, area, ANATIVEWINDOW_TRANSFORM_IDENTITY);
    ASurfaceTransaction_setVisibility(transaction, m_frames, ASURFACE_TRANSACTION_VISIBILITY_SHOW);

    auto replaced = make<ReplacedFrame>();
    ASurfaceControl_acquire(m_frames);
    replaced->layer = m_frames;
    replaced->frame = exchange(m_frame_on_screen, move(frame));
    ASurfaceTransaction_setOnComplete(transaction, replaced.leak_ptr(), did_replace_frame);
    ASurfaceTransaction_apply(transaction);
    ASurfaceTransaction_delete(transaction);
    return true;
}

void PageSurface::hide_frames()
{
    if (!m_frames)
        return;
    auto* transaction = ASurfaceTransaction_create();
    ASurfaceTransaction_setVisibility(transaction, m_frames, ASURFACE_TRANSACTION_VISIBILITY_HIDE);
    ASurfaceTransaction_apply(transaction);
    ASurfaceTransaction_delete(transaction);
}

// The engine paints blue, green, red and alpha in this order, and the buffers of the surface have red first.
static void copy_row_with_red_and_blue_swapped(u32* __restrict destination, u32 const* __restrict source, int width)
{
    for (int x = 0; x < width; ++x) {
        auto pixel = source[x];
        destination[x] = (pixel & 0xff00ff00u) | ((pixel & 0x00ff0000u) >> 16) | ((pixel & 0x000000ffu) << 16);
    }
}

bool PageSurface::show(Gfx::Bitmap const& bitmap, Gfx::IntSize frame_size)
{
    MutexLocker locker(m_mutex);
    if (!m_window)
        return false;

    auto size = frame_size;
    size.set_width(min(size.width(), bitmap.width()));
    size.set_height(min(size.height(), bitmap.height()));
    if (size.is_empty())
        return false;

    if (m_buffer_size != size) {
        if (ANativeWindow_setBuffersGeometry(m_window, size.width(), size.height(), WINDOW_FORMAT_RGBX_8888) != 0)
            return false;
        m_buffer_size = size;
    }

    ANativeWindow_Buffer buffer;
    if (ANativeWindow_lock(m_window, &buffer, nullptr) != 0)
        return false;

    auto width = min(size.width(), buffer.width);
    auto height = min(size.height(), buffer.height);
    auto source_has_red_first = bitmap.format() == Gfx::BitmapFormat::RGBA8888 || bitmap.format() == Gfx::BitmapFormat::RGBx8888;
    auto* destination = static_cast<u32*>(buffer.bits);
    for (int y = 0; y < height; ++y) {
        auto const* source = bitmap.scanline(y);
        auto* destination_row = destination + static_cast<size_t>(y) * buffer.stride;
        if (source_has_red_first)
            memcpy(destination_row, source, static_cast<size_t>(width) * sizeof(u32));
        else
            copy_row_with_red_and_blue_swapped(destination_row, source, width);
    }
    m_painted_background_color = {};
    if (ANativeWindow_unlockAndPost(m_window) != 0)
        return false;
    hide_frames();
    return true;
}

}
