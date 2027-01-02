/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/Array.h>
#include <AK/JsonArray.h>
#include <LibCore/File.h>
#include <LibGfx/ImageFormats/JPEGWriter.h>
#include <UI/Android/native/HubConnection.h>
#include <UI/Android/native/JavaApplication.h>
#include <UI/Android/native/PageSurface.h>
#include <UI/Android/native/Tab.h>

namespace AndroidUI {

static Web::DevicePixelPoint device_position(Gfx::FloatPoint position)
{
    return { Web::DevicePixels(static_cast<int>(roundf(position.x()))), Web::DevicePixels(static_cast<int>(roundf(position.y()))) };
}

static StringView name_of(Web::HTML::InputMode mode)
{
    switch (mode) {
    case Web::HTML::InputMode::None:
        return "none"sv;
    case Web::HTML::InputMode::Text:
        return "text"sv;
    case Web::HTML::InputMode::Telephone:
        return "telephone"sv;
    case Web::HTML::InputMode::URL:
        return "url"sv;
    case Web::HTML::InputMode::Email:
        return "email"sv;
    case Web::HTML::InputMode::Numeric:
        return "numeric"sv;
    case Web::HTML::InputMode::Decimal:
        return "decimal"sv;
    case Web::HTML::InputMode::Search:
        return "search"sv;
    }
    VERIFY_NOT_REACHED();
}

Tab::Tab(HubConnection& hub, u64 view_id, Hub::ViewState state, PageSurface& surface)
    : m_hub(hub)
    , m_surface(surface)
    , m_view_id(view_id)
    , m_state(move(state))
{
    m_surface.set_background_color(m_state.page_background_color);
}

Tab::~Tab() = default;

void Tab::set_state(Hub::ViewState state)
{
    m_state = move(state);
    if (m_is_shown)
        m_surface.set_background_color(m_state.page_background_color);
}

// What was kept from loading, by the host that it is from, so that a page with hundreds of them stays cheap to describe.
JsonArray Tab::describe_blocked_hosts() const
{
    constexpr size_t maximum_host_count = 100;

    OrderedHashMap<String, size_t> counts;
    for (auto const& resource : m_state.content_blocking_snapshot.blocked_resources) {
        if (counts.contains(resource.host) || counts.size() < maximum_host_count)
            ++counts.ensure(resource.host);
    }

    JsonArray hosts;
    for (auto const& [name, count] : counts) {
        JsonObject host;
        host.set("host"sv, name);
        host.set("count"sv, static_cast<u64>(count));
        hosts.must_append(move(host));
    }
    return hosts;
}

JsonObject Tab::describe() const
{
    JsonObject object;
    object.set("url"sv, m_state.url.serialize());
    object.set("displayedUrl"sv, m_state.displayed_url.serialize());
    object.set("title"sv, m_state.title.to_well_formed_utf8());
    object.set("isLoading"sv, m_state.is_loading);
    object.set("canGoBack"sv, m_state.can_navigate_back);
    object.set("canGoForward"sv, m_state.can_navigate_forward);
    object.set("zoomLevel"sv, m_state.zoom_level);
    object.set("isMuted"sv, m_state.page_mute_state == Web::HTML::MuteState::Muted);
    object.set("hasCrashed"sv, m_state.crash_overlay_active);
    object.set("ranOutOfMemory"sv, m_state.crash_overlay_is_for_memory_limit);
    object.set("backgroundColor"sv, static_cast<i64>(static_cast<i32>(m_state.page_background_color.value())));
    object.set("blockedCount"sv, static_cast<u64>(m_state.content_blocking_snapshot.blocked_resources.size()));
    object.set("blocking"sv, static_cast<u64>(to_underlying(m_state.content_blocking_snapshot.state)));
    object.set("blockedHosts"sv, describe_blocked_hosts());
    if (m_state.content_blocking_snapshot.site.has_value())
        object.set("site"sv, *m_state.content_blocking_snapshot.site);
    if (m_state.permission_origin.has_value())
        object.set("origin"sv, m_state.permission_origin->serialize());

    JsonArray indicators;
    for (auto indicator : m_state.visible_tab_indicators)
        indicators.must_append(static_cast<u64>(to_underlying(indicator)));
    object.set("indicators"sv, move(indicators));

    JsonArray permissions;
    for (auto const& row : m_state.site_permission_rows) {
        JsonObject permission;
        permission.set("name"sv, Web::Permissions::to_string(row.name));
        if (row.decision.has_value())
            permission.set("decision"sv, static_cast<u64>(to_underlying(*row.decision)));
        permission.set("isRequested"sv, row.requested_by_page);
        permissions.must_append(move(permission));
    }
    object.set("permissions"sv, move(permissions));
    return object;
}

JsonObject Tab::describe_input_method_state() const
{
    auto const& state = m_state.input_method_state;
    JsonObject object;
    object.set("isEnabled"sv, state.is_enabled);
    object.set("isSensitive"sv, state.is_sensitive);
    object.set("mode"sv, name_of(state.input_mode));
    object.set("cursor"sv, state.cursor_position);
    object.set("anchor"sv, state.anchor_position);
    object.set("textBefore"sv, state.text_before_cursor.to_well_formed_utf8());
    object.set("textAfter"sv, state.text_after_cursor.to_well_formed_utf8());
    if (state.caret_rect.has_value()) {
        object.set("caretX"sv, state.caret_rect->x().value());
        object.set("caretY"sv, state.caret_rect->y().value());
        object.set("caretHeight"sv, state.caret_rect->height().value());
    }
    if (state.selection_start.has_value() && state.selection_end.has_value()) {
        auto describe_caret = [](auto const& caret) {
            JsonObject place;
            place.set("x"sv, caret.x().value());
            place.set("y"sv, caret.y().value());
            place.set("height"sv, caret.height().value());
            return place;
        };
        JsonObject selection;
        selection.set("start"sv, describe_caret(*state.selection_start));
        selection.set("end"sv, describe_caret(*state.selection_end));
        object.set("selection"sv, move(selection));
    }
    return object;
}

void Tab::set_shown(bool shown)
{
    m_is_shown = shown;
    if (!shown)
        return;
    m_surface.set_background_color(m_state.page_background_color);
    show_current_frame();
}

void Tab::show_current_frame()
{
    if (!m_is_shown)
        return;
    auto frame = m_backing_stores.displayed_frame();
    if (!frame.has_value() || !frame->shared_image_buffer)
        return;
    bool is_on_its_way = false;
#ifdef USE_ANDROID_HARDWARE_BUFFERS
    if (auto buffer = frame->shared_image_buffer->android_hardware_buffer())
        is_on_its_way = m_surface.show(*buffer, frame->size, frame->bitmap_id.has_value() ? m_front_frame : nullptr);
#endif
    if (auto bitmap = frame->shared_image_buffer->bitmap_if_present(); !is_on_its_way && bitmap)
        is_on_its_way = m_surface.show(*bitmap, frame->size);
    if (!is_on_its_way)
        return;
    JavaApplication::did_show_frame(m_view_id);
    m_last_frame_time = MonotonicTime::now();
    schedule_look_at_edges();
}

void Tab::with_displayed_bitmap(Function<void(RefPtr<Gfx::Bitmap const>, Gfx::IntSize)> callback)
{
    auto frame = m_backing_stores.displayed_frame();
    if (!frame.has_value() || !frame->shared_image_buffer) {
        callback(nullptr, {});
        return;
    }
    if (auto bitmap = frame->shared_image_buffer->bitmap_if_present()) {
        // NB: A frame is in the top left of a bitmap that can be larger.
        callback(bitmap, { min(frame->size.width(), bitmap->width()), min(frame->size.height(), bitmap->height()) });
        return;
    }
    // NB: Only the GPU can read what it painted for the screen, so the Compositor makes a copy.
    m_hub.async_view_take_frame_snapshot(m_view_id, [callback = move(callback)](auto reply) {
        if (reply.is_error() || !reply.value().has_value() || !reply.value()->is_valid()) {
            callback(nullptr, {});
            return;
        }
        RefPtr<Gfx::Bitmap const> bitmap = reply.value()->bitmap();
        callback(bitmap, bitmap->size());
    });
}

// NB: A look at the page costs a copy of it. So this waits for the page to rest, or takes one look in a while at a page that
//     never does.
void Tab::schedule_look_at_edges()
{
    static constexpr auto time_to_rest = AK::Duration::from_milliseconds(150);
    static constexpr auto time_between_looks = AK::Duration::from_milliseconds(1500);
    if (!m_edge_colors_timer) {
        m_edge_colors_timer = Core::Timer::create_single_shot(time_to_rest, [this] {
            auto now = MonotonicTime::now();
            auto is_at_rest = now - *m_last_frame_time >= time_to_rest - AK::Duration::from_milliseconds(10);
            if (is_at_rest || !m_last_look_at_edges.has_value() || now - *m_last_look_at_edges >= time_between_looks)
                look_at_edges();
            else
                schedule_look_at_edges();
        });
    }
    if (!m_edge_colors_timer->is_active())
        m_edge_colors_timer->start();
}

// The color that most of a row has. Colors that only differ in the lower bits look the same.
static Gfx::Color color_of_row(Gfx::Bitmap const& bitmap, int width, int y)
{
    static constexpr size_t sample_count = 24;
    Array<u32, sample_count> samples;
    for (size_t i = 0; i < sample_count; ++i)
        samples[i] = bitmap.get_pixel(static_cast<int>((2 * i + 1) * width / (2 * sample_count)), y).value();
    size_t best_count = 0;
    u32 best = 0;
    for (auto candidate : samples) {
        size_t count = 0;
        for (auto sample : samples)
            count += (sample & 0xf0f0f0) == (candidate & 0xf0f0f0);
        if (count > best_count) {
            best_count = count;
            best = candidate;
        }
    }
    return Gfx::Color::from_bgrx(best);
}

void Tab::look_at_edges()
{
    m_last_look_at_edges = MonotonicTime::now();
    if (!m_is_shown)
        return;
    with_displayed_bitmap([&hub = m_hub, view_id = m_view_id](auto bitmap, auto size) {
        auto* tab = hub.find_tab(view_id);
        if (!tab || !bitmap || size.is_empty())
            return;
        tab->report_edge_colors({ color_of_row(*bitmap, size.width(), 0), color_of_row(*bitmap, size.width(), size.height() - 1) });
    });
}

void Tab::report_edge_colors(EdgeColors colors)
{
    if (!m_is_shown || colors == m_reported_edge_colors)
        return;
    m_reported_edge_colors = colors;
    JsonObject event;
    event.set("event"sv, "pageEdgesChanged"sv);
    event.set("view"sv, m_view_id);
    event.set("top"sv, static_cast<i64>(static_cast<i32>(colors.top.value())));
    event.set("bottom"sv, static_cast<i64>(static_cast<i32>(colors.bottom.value())));
    JavaApplication::send(event);
}

// A picture that is only ever shown small takes a quarter of the time to write and to read this way.
static ErrorOr<NonnullRefPtr<Gfx::Bitmap>> at_half_size(Gfx::Bitmap const& bitmap, Gfx::IntSize size)
{
    auto result = TRY(Gfx::Bitmap::create(bitmap.format(), bitmap.alpha_type(), { size.width() / 2, size.height() / 2 }));
    for (int y = 0; y < result->height(); ++y) {
        auto const* above = reinterpret_cast<u8 const*>(bitmap.scanline(2 * y));
        auto const* below = reinterpret_cast<u8 const*>(bitmap.scanline(2 * y + 1));
        auto* target = reinterpret_cast<u8*>(result->scanline(y));
        for (size_t x = 0; x < static_cast<size_t>(result->width()); ++x) {
            for (size_t channel = 0; channel < 4; ++channel) {
                auto source = 8 * x + channel;
                target[4 * x + channel] = static_cast<u8>((above[source] + above[source + 4] + below[source] + below[source + 4] + 2) / 4);
            }
        }
    }
    return result;
}

static ErrorOr<void> write_picture(Gfx::Bitmap const& bitmap, Gfx::IntSize size, ByteString const& path)
{
    auto picture = TRY(at_half_size(bitmap, size));
    auto file = TRY(Core::OutputBufferedFile::create(TRY(Core::File::open(path, Core::File::OpenMode::Write | Core::File::OpenMode::Truncate))));
    TRY(Gfx::JPEGWriter::encode(*file, picture, { .icc_data = {}, .quality = 88 }));
    return file->flush_buffer();
}

void Tab::write_snapshot(ByteString path, Function<void(ErrorOr<void>)> on_complete)
{
    with_displayed_bitmap([path = move(path), on_complete = move(on_complete)](auto bitmap, auto size) {
        if (!bitmap || size.width() < 2 || size.height() < 2)
            on_complete(Error::from_string_literal("The tab has not shown anything yet"));
        else
            on_complete(write_picture(*bitmap, size, path));
    });
}

void Tab::did_install_backing_stores(u64 page_id, Vector<i32> bitmap_ids, Vector<Gfx::SharedImage> backing_stores)
{
    if (bitmap_ids.is_empty())
        return;
    // A publication that can't be imported is refused, so the backing stores stay as they were. Its front backing store
    // goes straight back, since nothing here will ever present from it.
    auto front_bitmap_id = bitmap_ids.first();
    if (auto result = m_backing_stores.install(move(bitmap_ids), move(backing_stores)); result.is_error()) {
        warnln("Could not install backing stores for page {}: {}", page_id, result.error());
        m_hub.async_release_backing_store(page_id, front_bitmap_id);
        return;
    }
    // The Compositor has let go of the backing stores from before. The screen can go on with the frame that it has.
    if (m_front_frame)
        m_front_frame->forget_backing_store();
    m_front_frame = nullptr;
}

void Tab::did_add_backing_stores(Vector<i32> bitmap_ids, Vector<Gfx::SharedImage> backing_stores)
{
    if (auto result = m_backing_stores.add(move(bitmap_ids), move(backing_stores)); result.is_error())
        warnln("Could not add backing stores: {}", result.error());
}

void Tab::did_present_backing_store(u64 page_id, i32 bitmap_id, Gfx::IntSize size, double device_pixel_ratio)
{
    auto result = m_backing_stores.present(bitmap_id, size, device_pixel_ratio);
    if (!result.did_swap) {
        m_hub.async_release_backing_store(page_id, result.bitmap_id_to_release);
        return;
    }
    // NB: The frame that this one replaces stays on the screen until the system shows this one. The Compositor gets its
    //     backing store back when the last one to hold on to it lets go.
    auto replaced_frame = exchange(m_front_frame, make_ref_counted<PresentedFrame>(page_id, bitmap_id));
    if (!replaced_frame || replaced_frame->bitmap_id() != result.bitmap_id_to_release)
        m_hub.async_release_backing_store(page_id, result.bitmap_id_to_release);
    show_current_frame();
}

void Tab::enqueue(Web::MouseEvent event)
{
    event.id = m_next_input_id;
    m_hub.async_view_enqueue_mouse_event(m_view_id, m_next_input_id++, event);
}

void Tab::touch(TouchAction action, i32 pointer_id, Gfx::FloatPoint position, double pressure, Gfx::FloatSize contact)
{
    using Web::UIEvents::MouseButton;
    Web::MouseEvent event {
        .type = Web::MouseEvent::Type::MouseMove,
        .position = device_position(position),
        .screen_position = device_position(position),
    };
    Web::PointerProperties pointer;
    // NB: The pointer with the number 0 is the mouse.
    pointer.pointer_id = pointer_id + 2;
    pointer.pointer_type = Web::PointerType::Touch;
    pointer.pressure = clamp(pressure, 0.0, 1.0);
    pointer.width = max(1.0f, contact.width());
    pointer.height = max(1.0f, contact.height());

    switch (action) {
    case TouchAction::Down:
        event.type = Web::MouseEvent::Type::MouseDown;
        event.button = MouseButton::Primary;
        event.buttons = MouseButton::Primary;
        event.click_count = 1;
        break;
    case TouchAction::Move:
        event.buttons = MouseButton::Primary;
        break;
    case TouchAction::Up:
        event.type = Web::MouseEvent::Type::MouseUp;
        event.button = MouseButton::Primary;
        event.click_count = 1;
        pointer.pressure = 0;
        break;
    case TouchAction::Cancel:
        event.type = Web::MouseEvent::Type::MouseCancel;
        pointer.pressure = 0;
        break;
    case TouchAction::ScrollLeftToApplication:
        VERIFY_NOT_REACHED();
    }
    event.pointer_data = Web::PointerInputData { pointer };
    enqueue(move(event));
}

// Selects the word at a position, and more words as the finger goes on, as a mouse does with its second click held.
void Tab::select_text(TouchAction action, Gfx::FloatPoint position)
{
    using Web::UIEvents::MouseButton;
    Web::MouseEvent event {
        .type = Web::MouseEvent::Type::MouseMove,
        .position = device_position(position),
        .screen_position = device_position(position),
        .buttons = MouseButton::Primary,
    };
    if (action == TouchAction::Down) {
        event.type = Web::MouseEvent::Type::MouseDown;
        event.button = MouseButton::Primary;
        event.click_count = 2;
    } else if (action == TouchAction::Up || action == TouchAction::Cancel) {
        event.type = action == TouchAction::Up ? Web::MouseEvent::Type::MouseUp : Web::MouseEvent::Type::MouseCancel;
        event.button = MouseButton::Primary;
        event.buttons = MouseButton::None;
        event.click_count = 2;
    }
    enqueue(move(event));
}

void Tab::did_finish_handling_mouse_event(u64, Web::MouseEvent const& event, Web::EventResult result)
{
    // The page cannot scroll in the direction of the gesture, so the application may use the gesture for itself.
    if (event.type == Web::MouseEvent::Type::MouseWheel) {
        if (result == Web::EventResult::NothingToScroll)
            JavaApplication::did_finish_handling_touch(m_view_id, to_underlying(TouchAction::ScrollLeftToApplication), JavaApplication::TouchAnswer::Handled);
        return;
    }

    auto pointer = event.pointer_data.properties();
    if (!pointer.has_value() || pointer->pointer_type != Web::PointerType::Touch)
        return;
    auto action = TouchAction::Move;
    if (event.type == Web::MouseEvent::Type::MouseDown)
        action = TouchAction::Down;
    else if (event.type == Web::MouseEvent::Type::MouseUp)
        action = TouchAction::Up;
    else if (event.type == Web::MouseEvent::Type::MouseCancel)
        action = TouchAction::Cancel;
    auto answer = JavaApplication::TouchAnswer::Handled;
    if (result == Web::EventResult::Cancelled)
        answer = JavaApplication::TouchAnswer::Canceled;
    else if (result == Web::EventResult::Accepted)
        answer = JavaApplication::TouchAnswer::LeftToApplication;
    JavaApplication::did_finish_handling_touch(m_view_id, to_underlying(action), answer);
}

void Tab::scroll(Gfx::FloatPoint position, Gfx::FloatPoint delta, Web::ScrollGesturePhase phase)
{
    Web::MouseEvent event {
        .type = Web::MouseEvent::Type::MouseWheel,
        .position = device_position(position),
        .screen_position = device_position(position),
    };
    event.wheel_delta_x = delta.x();
    event.wheel_delta_y = delta.y();
    event.wheel_tick_120ths_x = Web::wheel_tick_120ths_from_pixel_delta(delta.x(), Web::WheelDeltaPrecision::Precise);
    event.wheel_tick_120ths_y = Web::wheel_tick_120ths_from_pixel_delta(delta.y(), Web::WheelDeltaPrecision::Precise);
    event.wheel_delta_precision = Web::WheelDeltaPrecision::Precise;
    event.scroll_gesture_phase = phase;
    enqueue(move(event));
}

void Tab::pinch(Gfx::FloatPoint position, double scale_delta, bool continues_gesture)
{
    Web::PinchEvent event {
        .position = device_position(position),
        .scale_delta = scale_delta,
        .continues_gesture = continues_gesture,
    };
    m_hub.async_view_enqueue_pinch_event(m_view_id, event);
}

// What opens the menu of a link or of an image. The page hears of a long press as of the other button of a mouse.
void Tab::secondary_click(Gfx::FloatPoint position)
{
    using Web::UIEvents::MouseButton;
    Web::MouseEvent event {
        .type = Web::MouseEvent::Type::MouseDown,
        .position = device_position(position),
        .screen_position = device_position(position),
        .button = MouseButton::Secondary,
        .buttons = MouseButton::Secondary,
    };
    event.click_count = 1;
    enqueue(event.clone_without_browser_data());
    event.type = Web::MouseEvent::Type::MouseUp;
    event.buttons = MouseButton::None;
    enqueue(move(event));
}

static Web::UIEvents::KeyCode key_code_from_name(StringView name, u32 code_point)
{
    using Web::UIEvents::KeyCode;
    struct Name {
        StringView name;
        KeyCode key;
    };
    static constexpr Array names = {
        Name { "Backspace"sv, KeyCode::Key_Backspace },
        Name { "Delete"sv, KeyCode::Key_Delete },
        Name { "Enter"sv, KeyCode::Key_Return },
        Name { "Tab"sv, KeyCode::Key_Tab },
        Name { "Escape"sv, KeyCode::Key_Escape },
        Name { "ArrowLeft"sv, KeyCode::Key_Left },
        Name { "ArrowRight"sv, KeyCode::Key_Right },
        Name { "ArrowUp"sv, KeyCode::Key_Up },
        Name { "ArrowDown"sv, KeyCode::Key_Down },
        Name { "Home"sv, KeyCode::Key_Home },
        Name { "End"sv, KeyCode::Key_End },
        Name { "PageUp"sv, KeyCode::Key_PageUp },
        Name { "PageDown"sv, KeyCode::Key_PageDown },
    };
    for (auto const& entry : names) {
        if (entry.name == name)
            return entry.key;
    }
    if (code_point == ' ')
        return KeyCode::Key_Space;
    if (is_ascii_digit(code_point))
        return static_cast<KeyCode>(to_underlying(KeyCode::Key_0) + (code_point - '0'));
    if (is_ascii_alpha(code_point))
        return static_cast<KeyCode>(to_underlying(KeyCode::Key_A) + (to_ascii_uppercase(code_point) - 'A'));
    return KeyCode::Key_Invalid;
}

void Tab::key(JsonObject const& command)
{
    auto name = command.get_string("key"sv).map([](auto const& key) { return key.bytes_as_string_view(); }).value_or({});
    Web::KeyEvent event {};
    event.type = command.get_bool("isDown"sv).value_or(true) ? Web::KeyEvent::Type::KeyDown : Web::KeyEvent::Type::KeyUp;
    event.code_point = command.get_u32("codePoint"sv).value_or(0);
    event.key = key_code_from_name(name, event.code_point);
    event.repeat = command.get_bool("isRepeat"sv).value_or(false);

    u32 modifiers = Web::UIEvents::KeyModifier::Mod_None;
    if (command.get_bool("shift"sv).value_or(false))
        modifiers |= Web::UIEvents::KeyModifier::Mod_Shift;
    if (command.get_bool("control"sv).value_or(false))
        modifiers |= Web::UIEvents::KeyModifier::Mod_Ctrl;
    if (command.get_bool("alt"sv).value_or(false))
        modifiers |= Web::UIEvents::KeyModifier::Mod_Alt;
    event.modifiers = static_cast<Web::UIEvents::KeyModifier>(modifiers);

    // A key types its character unless it is held along with a key that makes it a shortcut.
    bool is_shortcut = (modifiers & (Web::UIEvents::KeyModifier::Mod_Ctrl | Web::UIEvents::KeyModifier::Mod_Alt)) != 0;
    event.should_insert_text = event.code_point >= 0x20 && !is_shortcut;
    event.id = m_next_input_id;
    m_hub.async_view_enqueue_key_event(m_view_id, m_next_input_id++, event);
}

}
