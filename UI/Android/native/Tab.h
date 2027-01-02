/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/JsonObject.h>
#include <AK/Noncopyable.h>
#include <AK/NonnullOwnPtr.h>
#include <Hub/HubClientEndpoint.h>
#include <Hub/HubServerEndpoint.h>
#include <LibCore/Timer.h>
#include <LibGfx/Bitmap.h>
#include <LibGfx/Color.h>
#include <LibWebCommon/Page/InputEvent.h>
#include <LibWebView/PageBackingStores.h>

namespace AndroidUI {

class HubConnection;
class PageSurface;

// The application's side of a tab. Its view lives in the Hub. This holds the frames that the Compositor presents for it,
// and turns what the application asks for into what the Hub takes.
class Tab {
    AK_MAKE_NONCOPYABLE(Tab);
    AK_MAKE_NONMOVABLE(Tab);

public:
    AK_ALLOC_WITH_KMALLOC;

    Tab(HubConnection&, u64 view_id, Hub::ViewState, PageSurface&);
    ~Tab();

    u64 view_id() const { return m_view_id; }
    Hub::ViewState const& state() const { return m_state; }
    void set_state(Hub::ViewState);

    // What the application shows of the tab, such as its title.
    JsonObject describe() const;
    JsonArray describe_blocked_hosts() const;
    JsonObject describe_input_method_state() const;

    // Only the tab that the surface is for shows its frames.
    void set_shown(bool);
    void show_current_frame();

    // Writes the frame that the tab shows, or last showed, to a file, at half its size.
    void write_snapshot(ByteString path, Function<void(ErrorOr<void>)> on_complete);

    void did_install_backing_stores(u64 page_id, Vector<i32> bitmap_ids, Vector<Gfx::SharedImage>);
    void did_add_backing_stores(Vector<i32> bitmap_ids, Vector<Gfx::SharedImage>);
    void did_present_backing_store(u64 page_id, i32 bitmap_id, Gfx::IntSize, double device_pixel_ratio);
    WebView::PageBackingStores& backing_stores() { return m_backing_stores; }

    // The actions of MotionEvent, as far as a page hears of them.
    enum class TouchAction {
        Down = 0,
        Up = 1,
        Move = 2,
        Cancel = 3,
        // What the application hears of a scroll that the page has no use for.
        ScrollLeftToApplication = 4,
    };
    void touch(TouchAction, i32 pointer_id, Gfx::FloatPoint position, double pressure, Gfx::FloatSize contact);
    void scroll(Gfx::FloatPoint position, Gfx::FloatPoint delta, Web::ScrollGesturePhase);
    void pinch(Gfx::FloatPoint position, double scale_delta, bool continues_gesture);
    void secondary_click(Gfx::FloatPoint position);
    void select_text(TouchAction, Gfx::FloatPoint position);
    void key(JsonObject const&);
    void did_finish_handling_mouse_event(u64 input_id, Web::MouseEvent const&, Web::EventResult);

private:
    void enqueue(Web::MouseEvent);

    // The colors along the top and the bottom of the page, which the application goes on with up to the edges of the
    // screen.
    struct EdgeColors {
        Gfx::Color top;
        Gfx::Color bottom;
        bool operator==(EdgeColors const&) const = default;
    };
    // Calls back with a bitmap that has the displayed frame in its top left, and the size of the frame, or with none. The
    // tab may be gone by then.
    void with_displayed_bitmap(Function<void(RefPtr<Gfx::Bitmap const>, Gfx::IntSize)>);
    void schedule_look_at_edges();
    void look_at_edges();
    void report_edge_colors(EdgeColors);

    HubConnection& m_hub;
    PageSurface& m_surface;
    u64 m_view_id { 0 };
    Hub::ViewState m_state;
    WebView::PageBackingStores m_backing_stores;
    bool m_is_shown { false };
    Optional<EdgeColors> m_reported_edge_colors;
    RefPtr<Core::Timer> m_edge_colors_timer;
    Optional<MonotonicTime> m_last_frame_time;
    Optional<MonotonicTime> m_last_look_at_edges;
    // The frame in the front backing store.
    RefPtr<PresentedFrame> m_front_frame;
    u64 m_next_input_id { 1 };
};

}
