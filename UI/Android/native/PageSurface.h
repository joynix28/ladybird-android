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

// The surface in the page area of the application's window, which shows the frames of one tab.
//
// NB: The system takes the surface away on the thread of the window, and may not get it back while the engine draws into
//     it. So the thread of the window and that of the engine share this, under its lock.
class PageSurface {
    AK_MAKE_NONCOPYABLE(PageSurface);
    AK_MAKE_NONMOVABLE(PageSurface);

public:
    static PageSurface& the();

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
