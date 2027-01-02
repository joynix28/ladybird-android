/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Atomic.h>
#include <AK/AtomicRefCounted.h>
#include <AK/Mutex.h>
#include <AK/NeverDestroyed.h>
#include <AK/Noncopyable.h>
#include <AK/OwnPtr.h>
#include <AK/RefPtr.h>
#include <LibGfx/Bitmap.h>
#include <LibGfx/Color.h>
#include <LibGfx/Forward.h>
#include <LibGfx/Size.h>
#include <UI/Android/native/FramePainter.h>

struct ANativeWindow;

namespace AndroidUI {

// A frame in one of the Compositor's backing stores, which the Compositor may paint into again once nothing shows the frame
// any more: neither the tab nor the screen.
class PresentedFrame final : public AtomicRefCounted<PresentedFrame> {
    AK_MAKE_NONCOPYABLE(PresentedFrame);
    AK_MAKE_NONMOVABLE(PresentedFrame);

public:
    AK_ALLOC_WITH_KMALLOC;

    PresentedFrame(u64 page_id, i32 bitmap_id)
        : m_page_id(page_id)
        , m_bitmap_id(bitmap_id)
    {
    }
    ~PresentedFrame();

    i32 bitmap_id() const { return m_bitmap_id; }

    // For a frame whose backing store the Compositor let go of already.
    void forget_backing_store() { m_has_backing_store.store(false); }

private:
    u64 m_page_id { 0 };
    i32 m_bitmap_id { -1 };
    Atomic<bool> m_has_backing_store { true };
};

// A surface of the application, which shows the frames of one view: that in the page area of a window, or that in the
// small window in which a video goes on.
//
// NB: The system takes the surface away on the thread of the window, and may not get it back while the engine draws into
//     it. So the thread of the window and that of the engine share this, under its lock.
class PageSurface {
    AK_MAKE_NONCOPYABLE(PageSurface);
    AK_MAKE_NONMOVABLE(PageSurface);

public:
    // The windows of the application that show pages: that of the browser, and one for each web application that is open.
    static constexpr u32 browser_window = 0;
    // Where the page of an extension shows that its button opens, above the page of the tab that it is for.
    static constexpr u32 extension_popup = 1'000'000;
    static PageSurface& of_window(u32 window);
    static PageSurface& of_picture_in_picture();

    // Takes over the reference to the window, if there is one. Without one, nothing is shown.
    void set_window(ANativeWindow*);

    bool has_window() const;

    // These show a frame, which is in the top left of an image that can be larger, and return whether the frame is on its
    // way to the screen.

    // Has the graphics chip copy the frame, and keeps the frame until the next one is there.
    bool show(Gfx::AndroidHardwareBuffer const&, Gfx::IntSize frame_size, RefPtr<PresentedFrame>);
    // Has the processor copy the frame, unless the graphics chip shows the others.
    bool show(Gfx::Bitmap const&, Gfx::IntSize frame_size);

    // What the surface shows where the frame does not reach, such as while the page grows.
    void set_background_color(Gfx::Color);

private:
    friend class AK::NeverDestroyed<PageSurface>;

    PageSurface() = default;

    // Tells the application if the frames of the GPU do not get to the screen, which has the processor paint then.
    static bool handle(FramePainter::Outcome);

    mutable Mutex m_mutex;
    ANativeWindow* m_window { nullptr };
    // The size of the buffers of the window while the processor copies frames into them.
    Gfx::IntSize m_buffer_size;
    Gfx::Color m_background_color { Gfx::Color::White };
    // Copies frames into the window from the first one of the GPU on. The processor cannot draw into the window any more then.
    OwnPtr<FramePainter> m_painter;
    RefPtr<PresentedFrame> m_frame_on_screen;
};

}
