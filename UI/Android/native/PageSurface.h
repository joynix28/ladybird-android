/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Mutex.h>
#include <AK/NeverDestroyed.h>
#include <AK/Noncopyable.h>
#include <LibGfx/Bitmap.h>
#include <LibGfx/Size.h>

struct ANativeWindow;

namespace AndroidUI {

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
    static PageSurface& of_window(u32 window);
    static PageSurface& of_picture_in_picture();

    // Takes over the reference to the window, if there is one. Without one, nothing is shown.
    void set_window(ANativeWindow*);

    bool has_window() const;

    // Shows a frame, which is in the top left of a bitmap that can be larger. Returns whether the frame is on its way to
    // the screen.
    bool show(Gfx::Bitmap const&, Gfx::IntSize frame_size);

private:
    friend class AK::NeverDestroyed<PageSurface>;

    PageSurface() = default;

    mutable Mutex m_mutex;
    ANativeWindow* m_window { nullptr };
    Gfx::IntSize m_buffer_size;
};

}
