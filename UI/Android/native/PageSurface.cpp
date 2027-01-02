/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/HashMap.h>
#include <AK/JsonObject.h>
#include <LibGfx/AndroidHardwareBuffer.h>
#include <UI/Android/native/Engine.h>
#include <UI/Android/native/JavaApplication.h>
#include <UI/Android/native/PageSurface.h>

#include <android/native_window.h>
#include <string.h>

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
    m_painter = nullptr;
    frame_that_left_the_screen = move(m_frame_on_screen);
    if (m_window)
        ANativeWindow_release(m_window);
    m_window = window;
    m_buffer_size = {};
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
}

// Returns whether the frame is on its way to the screen.
bool PageSurface::handle(FramePainter::Outcome outcome)
{
    if (outcome == FramePainter::Outcome::Shown)
        return true;
    // NB: Once is enough, as the application starts the engine anew on hearing it.
    static Atomic<bool> has_failed { false };
    if (!has_failed.exchange(true)) {
        JsonObject event;
        event.set("event"sv, "displayFailed"sv);
        event.set("reason"sv, outcome == FramePainter::Outcome::Empty ? "The GPU left a frame empty"sv : "A frame could not be copied into the window"sv);
        JavaApplication::send(event);
    }
    return false;
}

bool PageSurface::show(Gfx::AndroidHardwareBuffer const& buffer, Gfx::IntSize frame_size, RefPtr<PresentedFrame> frame)
{
    RefPtr<PresentedFrame> replaced_frame;
    MutexLocker locker(m_mutex);
    if (!m_window)
        return false;
    Gfx::IntSize size { min(frame_size.width(), buffer.size().width()), min(frame_size.height(), buffer.size().height()) };
    if (size.is_empty())
        return false;
    if (!m_painter)
        m_painter = FramePainter::create(m_window);
    if (!m_painter)
        return handle(FramePainter::Outcome::Failed);
    if (!handle(m_painter->paint(buffer, size, m_background_color)))
        return false;
    // NB: The painter waited until the frame before this one was read.
    replaced_frame = exchange(m_frame_on_screen, move(frame));
    return true;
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
    if (m_painter)
        return handle(m_painter->paint(bitmap, size, m_background_color));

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
    return ANativeWindow_unlockAndPost(m_window) == 0;
}

}
