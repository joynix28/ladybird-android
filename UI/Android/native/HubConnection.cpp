/*
 * Copyright (c) 2027-present, joynix28.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/Base64.h>
#include <AK/JsonArray.h>
#include <AK/LexicalPath.h>
#include <LibCore/System.h>
#include <LibGfx/ImageFormats/PNGWriter.h>
#include <LibURL/Parser.h>
#include <LibWebView/CaptureAuthorizer.h>
#include <UI/Android/native/Engine.h>
#include <UI/Android/native/HubConnection.h>
#include <UI/Android/native/JavaApplication.h>
#include <UI/Android/native/PageSurface.h>
#include <stdlib.h>

namespace AndroidUI {

HubConnection::HubConnection(NonnullOwnPtr<IPC::Transport> transport)
    : IPC::ConnectionToServer<HubClientEndpoint, HubServerEndpoint>(*this, move(transport))
{
}

HubConnection::~HubConnection() = default;

void HubConnection::die()
{
    // NB: A Hub that ends before answering initialize() is one that did not start, which whoever started it hears of.
    if (!m_did_initialize)
        return;
    JsonObject event;
    event.set("event"sv, "engineStopped"sv);
    JavaApplication::send(event);
}

Tab* HubConnection::find_tab(u64 view_id)
{
    return m_tabs.get(view_id).value_or(nullptr);
}

Tab& HubConnection::add_tab(u64 view_id, Hub::ViewState state, u32 window)
{
    auto tab = make<Tab>(*this, view_id, move(state), PageSurface::of_window(window));
    auto& result = *tab;
    m_tabs.set(view_id, move(tab));
    return result;
}

void HubConnection::remove_tab(u64 view_id)
{
    m_tabs.remove(view_id);
}

Tab* HubConnection::picture_in_picture()
{
    return m_picture_in_picture_view_id.has_value() ? find_tab(*m_picture_in_picture_view_id) : nullptr;
}

template<typename Reply, typename OnAnswer>
void HubConnection::ask(StringView question, Optional<u64> view_id, JsonObject details, Reply reply, OnAnswer on_answer)
{
    auto id = m_next_question_id++;
    reply.on_cancelled([this, id] { withdraw(id); });
    m_questions.set(id, [reply = move(reply), on_answer = move(on_answer)](JsonObject const& answer) { on_answer(reply, answer); });

    details.set("event"sv, "question"sv);
    details.set("question"sv, question);
    details.set("id"sv, id);
    if (view_id.has_value())
        details.set("view"sv, *view_id);
    JavaApplication::send(details);
}

void HubConnection::answer(u64 question_id, JsonObject const& answer)
{
    if (auto on_answer = m_questions.take(question_id); on_answer.has_value())
        (*on_answer)(answer);
}

void HubConnection::withdraw(u64 question_id)
{
    if (!m_questions.take(question_id).has_value())
        return;
    JsonObject event;
    event.set("event"sv, "questionWithdrawn"sv);
    event.set("id"sv, question_id);
    JavaApplication::send(event);
}

void HubConnection::send_view_event(StringView event, u64 view_id, JsonObject details)
{
    details.set("event"sv, event);
    details.set("view"sv, view_id);
    JavaApplication::send(details);
}

static StringView text_or_empty(JsonObject const& object, StringView key)
{
    auto text = object.get_string(key);
    return text.has_value() ? text->bytes_as_string_view() : StringView {};
}

static Optional<Utf16String> optional_utf16_text(JsonObject const& object, StringView key)
{
    auto text = object.get_string(key);
    if (!text.has_value())
        return {};
    return Utf16String::from_utf8(*text);
}

static Optional<String> encode_as_png(Gfx::Bitmap const& bitmap)
{
    auto png = Gfx::PNGWriter::encode(bitmap);
    if (png.is_error())
        return {};
    auto text = encode_base64(png.value());
    if (text.is_error())
        return {};
    return text.release_value();
}

static void set_image(JsonObject& object, StringView key, Optional<Gfx::ShareableBitmap> const& image)
{
    if (!image.has_value() || !image->is_valid())
        return;
    if (auto png = encode_as_png(*image->bitmap()); png.has_value())
        object.set(key, png.release_value());
}

static JsonArray serialize_urls(Vector<URL::URL> const& urls)
{
    JsonArray array;
    for (auto const& url : urls)
        array.must_append(url.serialize());
    return array;
}

// --- Tabs that the Hub opens

void HubConnection::app_open_new_tab(Vector<URL::URL> urls)
{
    app_open_urls_in_new_tabs(move(urls));
}

void HubConnection::app_open_new_window(Vector<URL::URL> urls, WebView::IsPrivate is_private)
{
    JsonObject event;
    event.set("event"sv, "openUrls"sv);
    event.set("urls"sv, serialize_urls(urls));
    event.set("isPrivate"sv, is_private == WebView::IsPrivate::Yes);
    event.set("activate"sv, true);
    JavaApplication::send(event);
}

void HubConnection::app_open_urls_in_new_tabs(Vector<URL::URL> urls)
{
    app_open_new_window(move(urls), WebView::IsPrivate::No);
}

void HubConnection::app_open_url_in_new_tab(URL::URL url, Web::HTML::ActivateTab activate_tab, Optional<u64> source_view_id, WebView::IsPrivate is_private)
{
    JsonObject event;
    event.set("event"sv, "openUrls"sv);
    event.set("urls"sv, serialize_urls({ move(url) }));
    event.set("isPrivate"sv, is_private == WebView::IsPrivate::Yes);
    event.set("activate"sv, activate_tab == Web::HTML::ActivateTab::Yes);
    if (source_view_id.has_value())
        event.set("sourceView"sv, *source_view_id);
    JavaApplication::send(event);
}

void HubConnection::app_open_url_in_new_window(URL::URL url, WebView::IsPrivate is_private)
{
    app_open_url_in_new_tab(move(url), Web::HTML::ActivateTab::Yes, {}, is_private);
}

// The Hub holds the navigation until a view loads it, as it has more to it than its URL, such as the form it submits.
void HubConnection::app_open_navigation_in_new_tab(Web::HTML::PreparedNavigationDescriptor navigation, Web::HTML::ActivateTab activate_tab, Optional<u64> source_view_id, WebView::IsPrivate is_private)
{
    JsonObject event;
    event.set("event"sv, "openNavigation"sv);
    event.set("url"sv, navigation.url.serialize());
    event.set("navigation"sv, navigation.navigation_id.to_well_formed_utf8());
    event.set("isPrivate"sv, is_private == WebView::IsPrivate::Yes);
    event.set("activate"sv, activate_tab == Web::HTML::ActivateTab::Yes);
    if (source_view_id.has_value())
        event.set("sourceView"sv, *source_view_id);
    JavaApplication::send(event);
}

void HubConnection::app_open_navigation_in_new_window(Web::HTML::PreparedNavigationDescriptor navigation, WebView::IsPrivate is_private)
{
    app_open_navigation_in_new_tab(move(navigation), Web::HTML::ActivateTab::Yes, {}, is_private);
}

void HubConnection::app_open_view_in_new_tab(u64 view_id, Optional<u64> source_view_id, WebView::IsPrivate is_private, Web::HTML::ActivateTab activate_tab)
{
    auto description = view_description(view_id);
    auto& tab = add_tab(view_id, move(description));
    JsonObject details;
    details.set("isPrivate"sv, is_private == WebView::IsPrivate::Yes);
    details.set("activate"sv, activate_tab == Web::HTML::ActivateTab::Yes);
    if (source_view_id.has_value())
        details.set("sourceView"sv, *source_view_id);
    details.set("state"sv, tab.describe());
    send_view_event("tabOpened"sv, view_id, move(details));
}

void HubConnection::view_open_new_view(u64 view_id, u64 new_view_id, Hub::ViewState new_view_state, Web::HTML::ActivateTab activate_tab, Web::HTML::WebViewHints hints)
{
    auto& tab = add_tab(new_view_id, move(new_view_state));
    JsonObject details;
    details.set("sourceView"sv, view_id);
    details.set("activate"sv, activate_tab == Web::HTML::ActivateTab::Yes);
    details.set("isPopup"sv, hints.popup);
    details.set("state"sv, tab.describe());
    send_view_event("tabOpened"sv, new_view_id, move(details));
}

void HubConnection::app_focus_view_from_notification(u64 view_id)
{
    send_view_event("tabActivated"sv, view_id);
}

void HubConnection::app_open_url_in_new_tab_from_notification(URL::URL url, Optional<u64> view_id, WebView::IsPrivate is_private)
{
    app_open_url_in_new_tab(move(url), Web::HTML::ActivateTab::Yes, view_id, is_private);
}

void HubConnection::view_activate_tab(u64 view_id)
{
    send_view_event("tabActivated"sv, view_id);
}

void HubConnection::view_activate_tab_and_window(u64 view_id)
{
    send_view_event("tabActivated"sv, view_id);
}

void HubConnection::view_close(u64 view_id)
{
    send_view_event("tabClosed"sv, view_id);
}

// --- What a tab shows

void HubConnection::view_state_changed(u64 view_id, Hub::ViewState state)
{
    auto* tab = find_tab(view_id);
    if (!tab)
        return;
    tab->set_state(move(state));
    JsonObject details;
    details.set("state"sv, tab->describe());
    send_view_event("tabChanged"sv, view_id, move(details));
}

void HubConnection::view_favicon_change(u64 view_id, Optional<Gfx::ShareableBitmap> favicon, Optional<URL::URL>, Vector<URL::URL>)
{
    JsonObject details;
    set_image(details, "icon"sv, favicon);
    send_view_event("iconChanged"sv, view_id, move(details));
}

void HubConnection::view_visited_page(u64 view_id, URL::URL url, Optional<String> title, WebView::HistoryVisitTransition transition)
{
    JsonObject details;
    details.set("url"sv, url.serialize());
    if (title.has_value())
        details.set("title"sv, title.release_value());
    details.set("isReload"sv, transition == WebView::HistoryVisitTransition::Reload);
    send_view_event("pageVisited"sv, view_id, move(details));
}

void HubConnection::view_visited_page_title_change(u64 view_id, URL::URL url, String title)
{
    JsonObject details;
    details.set("url"sv, url.serialize());
    details.set("title"sv, move(title));
    send_view_event("pageTitleChanged"sv, view_id, move(details));
}

void HubConnection::view_navigation_load_start(u64 view_id, URL::URL url)
{
    JsonObject details;
    details.set("url"sv, url.serialize());
    send_view_event("navigationStarted"sv, view_id, move(details));
}

void HubConnection::view_load_finish(u64 view_id, URL::URL url)
{
    JsonObject details;
    details.set("url"sv, url.serialize());
    send_view_event("loadFinished"sv, view_id, move(details));
}

void HubConnection::view_web_content_crashed(u64 view_id, WebView::ViewImplementation::WebContentCrashReason reason)
{
    JsonObject details;
    details.set("ranOutOfMemory"sv, reason == WebView::ViewImplementation::WebContentCrashReason::ExceededMemoryLimit);
    send_view_event("pageCrashed"sv, view_id, move(details));
}

void HubConnection::view_install_backing_stores(u64 view_id, u64 page_id, Vector<i32> bitmap_ids, Vector<Gfx::SharedImage> backing_stores)
{
    if (auto* tab = find_tab(view_id))
        tab->did_install_backing_stores(page_id, move(bitmap_ids), move(backing_stores));
}

void HubConnection::view_add_backing_stores(u64 view_id, Vector<i32> bitmap_ids, Vector<Gfx::SharedImage> backing_stores)
{
    if (auto* tab = find_tab(view_id))
        tab->did_add_backing_stores(move(bitmap_ids), move(backing_stores));
}

void HubConnection::view_retire_backing_stores(u64 view_id, Vector<i32> bitmap_ids)
{
    if (auto* tab = find_tab(view_id))
        tab->backing_stores().retire(bitmap_ids);
}

void HubConnection::view_present_backing_store(u64 view_id, u64 page_id, i32 bitmap_id, Gfx::IntSize size, double device_pixel_ratio)
{
    // NB: A page can outlive the view that it presents to, and waits for its backing stores all the same.
    if (auto* tab = find_tab(view_id))
        tab->did_present_backing_store(page_id, bitmap_id, size, device_pixel_ratio);
    else
        async_release_backing_store(page_id, bitmap_id);
}

void HubConnection::view_keep_front_backing_store_as_backup(u64 view_id)
{
    if (auto* tab = find_tab(view_id))
        tab->backing_stores().keep_front_as_backup();
}

void HubConnection::view_clear_backup_backing_store(u64 view_id)
{
    if (auto* tab = find_tab(view_id))
        tab->backing_stores().clear_backup();
}

void HubConnection::view_clear_backing_stores(u64 view_id)
{
    if (auto* tab = find_tab(view_id))
        tab->backing_stores().clear();
}

void HubConnection::view_finish_handling_mouse_event(u64 view_id, u64 input_id, Web::MouseEvent event, Web::EventResult result)
{
    if (auto* tab = find_tab(view_id))
        tab->did_finish_handling_mouse_event(input_id, event, result);
}

void HubConnection::view_input_method_state_change(u64 view_id)
{
    if (auto* tab = find_tab(view_id))
        send_view_event("inputMethodChanged"sv, view_id, tab->describe_input_method_state());
}

void HubConnection::view_find_in_page(u64 view_id, size_t current_match_index, Optional<size_t> total_match_count)
{
    JsonObject details;
    details.set("current"sv, static_cast<u64>(current_match_index));
    if (total_match_count.has_value())
        details.set("total"sv, static_cast<u64>(*total_match_count));
    send_view_event("findResult"sv, view_id, move(details));
}

void HubConnection::view_screen_wake_lock_state_changed(u64 view_id, Web::ScreenWakeLockState state)
{
    JsonObject details;
    details.set("isHeld"sv, state == Web::ScreenWakeLockState::Acquired);
    send_view_event("wakeLockChanged"sv, view_id, move(details));
}

void HubConnection::view_fullscreen_window(u64 view_id)
{
    JsonObject details;
    details.set("isFullscreen"sv, true);
    send_view_event("fullscreenChanged"sv, view_id, move(details));
}

void HubConnection::view_exit_fullscreen_window(u64 view_id)
{
    JsonObject details;
    details.set("isFullscreen"sv, false);
    send_view_event("fullscreenChanged"sv, view_id, move(details));
}

void HubConnection::view_show_validation_message(u64 view_id, Gfx::IntPoint position, Utf16String message)
{
    JsonObject details;
    details.set("x"sv, position.x());
    details.set("y"sv, position.y());
    details.set("message"sv, message.to_well_formed_utf8());
    send_view_event("validationMessage"sv, view_id, move(details));
}

static StringView name_of(WebView::ContextMenuKind kind)
{
    switch (kind) {
    case WebView::ContextMenuKind::Page:
        return "page"sv;
    case WebView::ContextMenuKind::Link:
        return "link"sv;
    case WebView::ContextMenuKind::Image:
        return "image"sv;
    case WebView::ContextMenuKind::Media:
        return "media"sv;
    }
    VERIFY_NOT_REACHED();
}

void HubConnection::view_request_context_menu(u64 view_id, WebView::ContextMenuRequest request)
{
    JsonObject details;
    details.set("menu"sv, request.id);
    details.set("kind"sv, name_of(request.kind));
    details.set("x"sv, request.widget_position.x());
    details.set("y"sv, request.widget_position.y());
    details.set("isEditable"sv, request.is_editable);
    details.set("hasSelection"sv, request.has_selection);
    if (request.selected_text.has_value())
        details.set("selectedText"sv, *request.selected_text);
    if (request.link_url.has_value())
        details.set("linkUrl"sv, request.link_url->serialize());
    if (request.resource_url.has_value())
        details.set("resourceUrl"sv, request.resource_url->serialize());
    details.set("canCopyImage"sv, request.image_can_be_copied);
    if (request.media.has_value()) {
        JsonObject media;
        media.set("isVideo"sv, request.media->is_video);
        media.set("isPlaying"sv, request.media->is_playing);
        media.set("isMuted"sv, request.media->is_muted);
        media.set("isLooping"sv, request.media->is_looping);
        media.set("hasControls"sv, request.media->has_user_agent_controls);
        if (request.media->media_url.has_value())
            media.set("url"sv, request.media->media_url->serialize());
        details.set("media"sv, move(media));
    }
    send_view_event("contextMenu"sv, view_id, move(details));
}

// The accessibility tree also has the text of the page in reading order, which the reader mode is made from.
static JsonArray serialize_accessibility_nodes(Vector<WebView::AccessibilityNodeData> const& nodes)
{
    JsonArray array;
    for (auto const& node : nodes) {
        JsonObject object;
        object.set("id"sv, node.id);
        object.set("parent"sv, node.parent_id);
        JsonArray children;
        for (auto child_id : node.child_ids)
            children.must_append(child_id);
        object.set("children"sv, move(children));
        object.set("role"sv, node.role.to_utf16_string().to_well_formed_utf8());
        if (!node.name.is_empty())
            object.set("name"sv, node.name);
        if (!node.display.is_empty())
            object.set("display"sv, node.display.to_utf16_string().to_well_formed_utf8());
        object.set("x"sv, node.bounds.x());
        object.set("y"sv, node.bounds.y());
        object.set("width"sv, node.bounds.width());
        object.set("height"sv, node.bounds.height());
        if (node.is_focused)
            object.set("isFocused"sv, true);
        if (node.is_disabled)
            object.set("isDisabled"sv, true);
        if (node.has_click_listener)
            object.set("isClickable"sv, true);
        if (node.is_selected)
            object.set("isSelected"sv, true);
        if (node.heading_level != 0)
            object.set("headingLevel"sv, node.heading_level);
        if (node.checked_state != WebView::AccessibilityNodeData::CheckedState::NotApplicable)
            object.set("checked"sv, static_cast<u64>(to_underlying(node.checked_state)));
        if (node.expanded_state != WebView::AccessibilityNodeData::ExpandedState::NotApplicable)
            object.set("expanded"sv, static_cast<u64>(to_underlying(node.expanded_state)));
        if (!node.details.is_default()) {
            if (!node.details->description.is_empty())
                object.set("description"sv, node.details->description);
            if (!node.details->value.is_empty())
                object.set("value"sv, node.details->value);
            if (!node.details->url.is_empty())
                object.set("url"sv, node.details->url);
            if (!node.details->language.is_empty())
                object.set("language"sv, node.details->language);
        }
        array.must_append(move(object));
    }
    return array;
}

void HubConnection::view_accessibility_tree_received(u64 view_id, u64 sequence, WebView::EncodedAccessibilityTree tree)
{
    auto nodes = tree.decode();
    if (nodes.is_error()) {
        warnln("Unable to decode the accessibility tree: {}", nodes.error());
        return;
    }
    JsonObject details;
    details.set("sequence"sv, sequence);
    details.set("nodes"sv, serialize_accessibility_nodes(nodes.value()));
    send_view_event("accessibilityTree"sv, view_id, move(details));
}

// FIXME: Apply the changes to the tree that the application has, rather than have it ask for the whole tree again.
void HubConnection::view_accessibility_tree_changed(u64 view_id, u64, u64, WebView::EncodedAccessibilityTreeDelta)
{
    send_view_event("accessibilityTreeChanged"sv, view_id);
}

void HubConnection::view_accessibility_focus_changed(u64 view_id, i64 node_id)
{
    JsonObject details;
    details.set("node"sv, node_id);
    send_view_event("accessibilityFocusChanged"sv, view_id, move(details));
}

// --- What a page asks the user

void HubConnection::view_request_alert(u64 view_id, URL::Origin origin, Utf16String message, IPC::Reply<> reply)
{
    JsonObject details;
    details.set("origin"sv, origin.serialize());
    details.set("message"sv, message.to_well_formed_utf8());
    ask("alert"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const&) { reply(); });
}

void HubConnection::view_request_confirm(u64 view_id, URL::Origin origin, Utf16String message, IPC::Reply<bool> reply)
{
    JsonObject details;
    details.set("origin"sv, origin.serialize());
    details.set("message"sv, message.to_well_formed_utf8());
    ask("confirm"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("accepted"sv).value_or(false));
    });
}

void HubConnection::view_request_prompt(u64 view_id, URL::Origin origin, Utf16String message, Utf16String default_value, IPC::Reply<Optional<Utf16String>> reply)
{
    JsonObject details;
    details.set("origin"sv, origin.serialize());
    details.set("message"sv, message.to_well_formed_utf8());
    details.set("defaultValue"sv, default_value.to_well_formed_utf8());
    ask("prompt"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(optional_utf16_text(answer, "text"sv));
    });
}

void HubConnection::view_request_before_unload(u64 view_id, String source, IPC::Reply<bool> reply)
{
    JsonObject details;
    details.set("source"sv, move(source));
    ask("leavePage"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("accepted"sv).value_or(true));
    });
}

void HubConnection::view_request_external_url_confirmation(u64 view_id, URL::URL url, URL::Origin initiator_origin, String application_name, IPC::Reply<bool> reply)
{
    JsonObject details;
    details.set("url"sv, url.serialize());
    details.set("origin"sv, initiator_origin.serialize());
    details.set("application"sv, move(application_name));
    ask("openExternalApplication"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("accepted"sv).value_or(false));
    });
}

void HubConnection::view_request_authentication(u64 view_id, URL::URL url, bool, IPC::Reply<Optional<Utf16String>, Utf16String> reply)
{
    JsonObject details;
    details.set("url"sv, url.serialize());
    ask("signIn"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        auto user_name = optional_utf16_text(answer, "userName"sv);
        reply(user_name, optional_utf16_text(answer, "password"sv).value_or({}));
    });
}

void HubConnection::view_request_paste_confirmation(u64 view_id, IPC::Reply<bool> reply)
{
    ask("paste"sv, view_id, {}, move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("accepted"sv).value_or(false));
    });
}

static StringView name_of(Web::Permissions::PromptOutcome outcome)
{
    switch (outcome) {
    case Web::Permissions::PromptOutcome::AllowAlways:
        return "allowAlways"sv;
    case Web::Permissions::PromptOutcome::AllowOnce:
        return "allowOnce"sv;
    case Web::Permissions::PromptOutcome::Block:
        return "block"sv;
    case Web::Permissions::PromptOutcome::Dismissed:
        return "dismissed"sv;
    case Web::Permissions::PromptOutcome::Ignored:
        return "ignored"sv;
    case Web::Permissions::PromptOutcome::Cancelled:
        return "cancelled"sv;
    }
    VERIFY_NOT_REACHED();
}

void HubConnection::view_request_permission(u64 view_id, WebView::PermissionPromptRequest request, IPC::Reply<Web::Permissions::PromptOutcome> reply)
{
    JsonObject details;
    details.set("permission"sv, Web::Permissions::to_string(request.name));
    details.set("origin"sv, request.top_level_origin.serialize());
    details.set("isFile"sv, request.is_file);
    details.set("isDeniedBySystem"sv, request.kind == WebView::PermissionPromptKind::SystemDeniedNotice);
    async_view_did_show_permission_prompt(view_id, request);
    ask("permission"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        auto name = text_or_empty(answer, "outcome"sv);
        for (auto outcome : { Web::Permissions::PromptOutcome::AllowAlways, Web::Permissions::PromptOutcome::AllowOnce, Web::Permissions::PromptOutcome::Block, Web::Permissions::PromptOutcome::Ignored }) {
            if (name == name_of(outcome))
                return reply(outcome);
        }
        reply(Web::Permissions::PromptOutcome::Dismissed);
    });
}

void HubConnection::capture_request_authorization(WebView::CaptureDevice device, IPC::Reply<WebView::CaptureAuthorization> reply)
{
    JsonObject details;
    details.set("device"sv, device == WebView::CaptureDevice::Microphone ? "microphone"sv : "camera"sv);
    ask("captureAuthorization"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("granted"sv).value_or(false) ? WebView::CaptureAuthorization::Authorized : WebView::CaptureAuthorization::Denied);
    });
}

void HubConnection::view_request_date_picker(u64 view_id, Utf16String input_type, Utf16String value, Utf16String minimum, Utf16String maximum, IPC::Reply<Optional<Utf16String>> reply)
{
    JsonObject details;
    details.set("type"sv, input_type.to_well_formed_utf8());
    details.set("value"sv, value.to_well_formed_utf8());
    details.set("minimum"sv, minimum.to_well_formed_utf8());
    details.set("maximum"sv, maximum.to_well_formed_utf8());
    ask("date"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(optional_utf16_text(answer, "value"sv));
    });
}

static JsonArray serialize_select_items(Vector<Web::HTML::SelectItem> const& items)
{
    JsonArray array;
    auto append_option = [&](Web::HTML::SelectItemOption const& option, Optional<String> group) {
        JsonObject object;
        object.set("id"sv, option.id);
        object.set("label"sv, option.label.to_well_formed_utf8());
        object.set("isSelected"sv, option.selected);
        object.set("isDisabled"sv, option.disabled);
        if (group.has_value())
            object.set("group"sv, group.release_value());
        array.must_append(move(object));
    };
    for (auto const& item : items) {
        item.visit(
            [&](Web::HTML::SelectItemOption const& option) { append_option(option, {}); },
            [&](Web::HTML::SelectItemOptionGroup const& group) {
                for (auto const& option : group.items)
                    append_option(option, group.label.to_well_formed_utf8());
            },
            [&](Web::HTML::SelectItemSeparator const&) {
                JsonObject object;
                object.set("isSeparator"sv, true);
                array.must_append(move(object));
            },
            [&](Web::HTML::DataListSuggestion const& suggestion) {
                JsonObject object;
                object.set("id"sv, suggestion.id);
                object.set("label"sv, (suggestion.label.is_empty() ? suggestion.value : suggestion.label).to_well_formed_utf8());
                object.set("isSelected"sv, suggestion.highlighted);
                object.set("isSuggestion"sv, true);
                array.must_append(move(object));
            });
    }
    return array;
}

void HubConnection::view_request_select_dropdown(u64 view_id, Gfx::IntRect select_rect, float, Vector<Web::HTML::SelectItem> items, IPC::Reply<Optional<u32>> reply)
{
    JsonObject details;
    details.set("x"sv, select_rect.x());
    details.set("y"sv, select_rect.y());
    details.set("width"sv, select_rect.width());
    details.set("height"sv, select_rect.height());
    details.set("items"sv, serialize_select_items(items));
    ask("select"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_u32("item"sv));
    });
}

void HubConnection::view_update_select_dropdown(u64 view_id, Gfx::IntRect, float, Vector<Web::HTML::SelectItem> items)
{
    JsonObject details;
    details.set("items"sv, serialize_select_items(items));
    send_view_event("selectItemsChanged"sv, view_id, move(details));
}

void HubConnection::view_request_color_picker(u64 view_id, u64 picker_id, Color current_color)
{
    JsonObject details;
    details.set("picker"sv, picker_id);
    details.set("color"sv, static_cast<i64>(static_cast<i32>(current_color.value())));
    send_view_event("colorPicker"sv, view_id, move(details));
}

void HubConnection::view_withdraw_color_picker(u64 view_id)
{
    send_view_event("colorPickerWithdrawn"sv, view_id);
}

// The application opens the files that the user picked, which are not in the reach of the engine otherwise, and hands
// over their descriptors.
void HubConnection::view_request_file_picker(u64 view_id, Web::HTML::FileFilter accepted_file_types, Web::HTML::AllowMultipleFiles allow_multiple_files, IPC::Reply<Vector<Web::HTML::SelectedFile>> reply)
{
    JsonArray types;
    for (auto const& filter : accepted_file_types.filters) {
        filter.visit(
            [&](Web::HTML::FileFilter::FileType type) {
                switch (type) {
                case Web::HTML::FileFilter::FileType::Audio:
                    types.must_append("audio/*"sv);
                    break;
                case Web::HTML::FileFilter::FileType::Image:
                    types.must_append("image/*"sv);
                    break;
                case Web::HTML::FileFilter::FileType::Video:
                    types.must_append("video/*"sv);
                    break;
                }
            },
            [&](Web::HTML::FileFilter::MimeType const& type) { types.must_append(type.value.to_well_formed_utf8()); },
            [&](Web::HTML::FileFilter::Extension const& extension) { types.must_append(MUST(String::formatted(".{}", extension.value))); });
    }
    JsonObject details;
    details.set("types"sv, move(types));
    details.set("allowsMultiple"sv, allow_multiple_files == Web::HTML::AllowMultipleFiles::Yes);
    ask("files"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        Vector<Web::HTML::SelectedFile> selected_files;
        if (auto files = answer.get_array("files"sv); files.has_value()) {
            files->for_each([&](JsonValue const& value) {
                if (!value.is_object())
                    return;
                auto const& file = value.as_object();
                auto descriptor = file.get_i32("descriptor"sv);
                if (!descriptor.has_value() || *descriptor < 0)
                    return;
                selected_files.empend(optional_utf16_text(file, "name"sv).value_or({}), IPC::File::adopt_fd(*descriptor), file.get_i64("lastModified"sv));
            });
        }
        reply(selected_files);
    });
}

static StringView name_of(WebView::PasskeyChoiceKind kind)
{
    switch (kind) {
    case WebView::PasskeyChoiceKind::Account:
    case WebView::PasskeyChoiceKind::AccountOrSecurityKey:
        return "account"sv;
    case WebView::PasskeyChoiceKind::AccountForFormControl:
        return "accountForField"sv;
    case WebView::PasskeyChoiceKind::Authenticator:
        return "authenticator"sv;
    case WebView::PasskeyChoiceKind::OtherWaysToSignIn:
    case WebView::PasskeyChoiceKind::OtherWaysToCreate:
    case WebView::PasskeyChoiceKind::PasskeysNotRead:
        return "tryAgain"sv;
    }
    VERIFY_NOT_REACHED();
}

void HubConnection::view_request_passkey_choice(u64 view_id, WebView::PasskeyChoiceKind kind, String rp_id, Vector<Utf16String> options, IPC::Reply<Optional<u32>> reply)
{
    JsonArray labels;
    for (auto const& option : options)
        labels.must_append(option.to_well_formed_utf8());
    JsonObject details;
    details.set("kind"sv, name_of(kind));
    details.set("site"sv, rp_id);
    details.set("options"sv, move(labels));
    ask("passkeyChoice"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_u32("index"sv));
    });
}

// FIXME: Reach security keys over USB and NFC, and phones over Bluetooth. Until then, a site that asks for one hears that
//        the user has none, and offers another way to sign in.
void HubConnection::view_request_security_key_prompt(u64, WebView::SecurityKeyPromptKind, String, ByteBuffer, IPC::Reply<> reply)
{
    reply();
}

// NB: This is not a PIN, but the secret that the application gives once the system verified the user. See
//     Libraries/LibWebView/PlatformAuthenticatorBackendAndroid.cpp.
void HubConnection::view_request_pin(u64 view_id, WebView::PinPromptReason reason, String rp_id, IPC::Reply<Optional<String>> reply)
{
    if (!first_is_one_of(reason, WebView::PinPromptReason::NewBrowserPin, WebView::PinPromptReason::BrowserPinRequired)) {
        reply({});
        return;
    }
    JsonObject details;
    details.set("site"sv, rp_id);
    details.set("isNew"sv, reason == WebView::PinPromptReason::NewBrowserPin);
    ask("passkeySecret"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_string("secret"sv).copy());
    });
}

// The application writes the answer itself, which goes to the page as it is.
void HubConnection::view_request_media_keys(u64 view_id, URL::Origin origin, String request, IPC::Reply<String> reply)
{
    JsonObject details;
    details.set("origin"sv, origin.serialize());
    details.set("request"sv, move(request));
    ask("mediaKeys"sv, view_id, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_string("answer"sv).copy().value_or({}));
    });
}

// FIXME: Capture the screen through MediaProjection, which asks the user itself.
void HubConnection::view_request_display_capture_choice(u64, ScreenCapture::SelectionOptions, URL::Origin, IPC::Reply<Optional<WebView::DisplayCaptureChoice>> reply)
{
    reply({});
}

// --- The system

void HubConnection::app_set_clipboard_text(String text, WebView::Application::ClipboardType type)
{
    if (type != WebView::Application::ClipboardType::Text)
        return;
    JsonObject event;
    event.set("event"sv, "clipboardSet"sv);
    event.set("text"sv, move(text));
    JavaApplication::send(event);
}

void HubConnection::app_insert_clipboard_item(Web::Clipboard::SystemClipboardItem item)
{
    JsonObject event;
    event.set("event"sv, "clipboardSet"sv);
    for (auto const& representation : item.system_clipboard_representations) {
        auto const* data = representation.data.get_pointer<ByteString>();
        if (!data)
            continue;
        if (representation.name == "text/plain"sv)
            event.set("text"sv, String::from_utf8_with_replacement_character(*data));
        else if (representation.name == "text/html"sv)
            event.set("html"sv, String::from_utf8_with_replacement_character(*data));
        else if (representation.name == "image/png"sv)
            event.set("image"sv, MUST(encode_base64(data->bytes())));
    }
    JavaApplication::send(event);
}

void HubConnection::app_read_clipboard_text(WebView::Application::ClipboardType type, IPC::Reply<Utf16String> reply)
{
    if (type != WebView::Application::ClipboardType::Text)
        return reply({});
    ask("clipboard"sv, {}, {}, move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(optional_utf16_text(answer, "text"sv).value_or({}));
    });
}

void HubConnection::app_read_clipboard_item(IPC::Reply<Web::Clipboard::SystemClipboardItem> reply)
{
    ask("clipboard"sv, {}, {}, move(reply), [](auto const& reply, JsonObject const& answer) {
        Web::Clipboard::SystemClipboardItem item;
        if (auto text = answer.get_string("text"sv); text.has_value())
            item.system_clipboard_representations.append({ "text/plain"_string, text->to_byte_string() });
        if (auto html = answer.get_string("html"sv); html.has_value())
            item.system_clipboard_representations.append({ "text/html"_string, html->to_byte_string() });
        reply(item);
    });
}

static StringView name_of(WebView::FileDownloader::DownloadStatus status)
{
    switch (status) {
    case WebView::FileDownloader::DownloadStatus::InProgress:
        return "inProgress"sv;
    case WebView::FileDownloader::DownloadStatus::Paused:
        return "paused"sv;
    case WebView::FileDownloader::DownloadStatus::Completed:
        return "completed"sv;
    case WebView::FileDownloader::DownloadStatus::Canceled:
        return "canceled"sv;
    case WebView::FileDownloader::DownloadStatus::Failed:
        return "failed"sv;
    }
    VERIFY_NOT_REACHED();
}

static void send_download(Hub::DownloadState const& download)
{
    JsonObject event;
    event.set("event"sv, "downloadChanged"sv);
    event.set("id"sv, download.id);
    event.set("isPrivate"sv, download.is_private == WebView::IsPrivate::Yes);
    event.set("url"sv, download.url.serialize());
    event.set("destination"sv, String::from_utf8_with_replacement_character(download.destination));
    event.set("status"sv, name_of(download.status));
    event.set("downloadedSize"sv, download.downloaded_size);
    if (download.total_size.has_value())
        event.set("totalSize"sv, *download.total_size);
    if (download.error.has_value())
        event.set("error"sv, *download.error);
    if (download.bytes_per_second.has_value())
        event.set("bytesPerSecond"sv, *download.bytes_per_second);
    event.set("canResume"sv, download.can_resume);
    event.set("canRetry"sv, download.can_retry);
    event.set("createdAt"sv, download.created_time.milliseconds_since_epoch());
    JavaApplication::send(event);
}

void HubConnection::download_added(Hub::DownloadState download)
{
    send_download(download);
}

void HubConnection::download_updated(Hub::DownloadState download)
{
    send_download(download);
}

void HubConnection::download_removed(u64 id, WebView::IsPrivate)
{
    JsonObject event;
    event.set("event"sv, "downloadRemoved"sv);
    event.set("id"sv, id);
    JavaApplication::send(event);
}

void HubConnection::app_ask_user_for_download_path(ByteString file, IPC::Reply<Optional<ByteString>> reply)
{
    JsonObject details;
    details.set("file"sv, String::from_utf8_with_replacement_character(file));
    ask("downloadPath"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        auto path = answer.get_string("path"sv);
        reply(path.has_value() ? Optional<ByteString> { path->to_byte_string() } : Optional<ByteString> {});
    });
}

void HubConnection::notification_show(u64 id, u64, Optional<u64> replaces, Web::NotificationsAPI::NotificationData data, String attribution, Optional<Gfx::ShareableBitmap> icon)
{
    JsonObject event;
    event.set("event"sv, "notificationShown"sv);
    event.set("id"sv, id);
    if (replaces.has_value())
        event.set("replaces"sv, *replaces);
    event.set("title"sv, data.title.to_well_formed_utf8());
    event.set("body"sv, data.body.to_well_formed_utf8());
    event.set("tag"sv, data.tag.to_well_formed_utf8());
    event.set("isSilent"sv, data.silent.value_or(false));
    event.set("site"sv, move(attribution));
    set_image(event, "icon"sv, icon);
    JavaApplication::send(event);
}

void HubConnection::notification_close(u64 id)
{
    JsonObject event;
    event.set("event"sv, "notificationClosed"sv);
    event.set("id"sv, id);
    JavaApplication::send(event);
}

void HubConnection::media_session_update(Optional<Web::MediaSession::MediaSessionState> state)
{
    JsonObject event;
    event.set("event"sv, "mediaSessionChanged"sv);
    if (state.has_value()) {
        JsonObject session;
        session.set("title"sv, state->title);
        session.set("artist"sv, state->artist);
        session.set("album"sv, state->album);
        session.set("playbackState"sv, static_cast<u64>(to_underlying(state->playback_state)));
        if (state->position.has_value()) {
            session.set("duration"sv, state->position->duration);
            session.set("position"sv, state->position->position);
            session.set("playbackRate"sv, state->position->playback_rate);
        }
        JsonArray actions;
        for (auto action : state->supported_actions)
            actions.must_append(static_cast<u64>(to_underlying(action)));
        session.set("actions"sv, move(actions));
        if (state->artwork) {
            if (auto png = encode_as_png(*state->artwork); png.has_value())
                session.set("artwork"sv, png.release_value());
        }
        event.set("session"sv, move(session));
    }
    JavaApplication::send(event);
}

static Core::GeolocationCoordinates coordinates_from(JsonObject const& position)
{
    return {
        .latitude = position.get_double_with_precision_loss("latitude"sv).value_or(0),
        .longitude = position.get_double_with_precision_loss("longitude"sv).value_or(0),
        .accuracy = position.get_double_with_precision_loss("accuracy"sv).value_or(0),
        .altitude = position.get_double_with_precision_loss("altitude"sv),
        .altitude_accuracy = position.get_double_with_precision_loss("altitudeAccuracy"sv),
        .heading = position.get_double_with_precision_loss("heading"sv),
        .speed = position.get_double_with_precision_loss("speed"sv),
    };
}

static Core::GeolocationError geolocation_error_from(JsonObject const& answer)
{
    auto is_denied = answer.get_bool("isDenied"sv).value_or(false);
    if (is_denied)
        return { Core::GeolocationError::Type::PermissionDenied, "The system denies the browser the location"_string };
    return { Core::GeolocationError::Type::PositionUnavailable, "The location is not available"_string };
}

void HubConnection::geolocation_start()
{
}

void HubConnection::geolocation_request_position(IPC::Reply<Hub::GeolocationResult> reply)
{
    ask("position"sv, {}, {}, move(reply), [](auto const& reply, JsonObject const& answer) {
        if (answer.has("latitude"sv))
            reply(Hub::GeolocationResult { coordinates_from(answer) });
        else
            reply(Hub::GeolocationResult { geolocation_error_from(answer) });
    });
}

void HubConnection::geolocation_start_watching(u64 id)
{
    JsonObject event;
    event.set("event"sv, "positionWatchStarted"sv);
    event.set("watch"sv, id);
    JavaApplication::send(event);
}

void HubConnection::geolocation_stop_watching(u64 id)
{
    JsonObject event;
    event.set("event"sv, "positionWatchStopped"sv);
    event.set("watch"sv, id);
    JavaApplication::send(event);
}

void HubConnection::did_receive_watched_position(u64 watch_id, JsonObject const& position)
{
    if (position.has("latitude"sv))
        async_geolocation_position(watch_id, coordinates_from(position));
    else
        async_geolocation_error(watch_id, geolocation_error_from(position));
}

void HubConnection::external_url_resolve_handler(URL::URL url, IPC::Reply<Optional<u64>, String, bool> reply)
{
    JsonObject details;
    details.set("url"sv, url.serialize());
    ask("externalHandler"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        auto name = answer.get_string("name"sv);
        reply(answer.get_u64("handler"sv), name.has_value() ? *name : String {}, false);
    });
}

void HubConnection::external_url_launch(u64 handler_id, URL::URL url, IPC::Reply<bool> reply)
{
    JsonObject details;
    details.set("handler"sv, handler_id);
    details.set("url"sv, url.serialize());
    ask("externalLaunch"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("launched"sv).value_or(false));
    });
}

void HubConnection::default_browser_make_default(IPC::Reply<WebView::MakeDefaultBrowserResult> reply)
{
    JsonObject event;
    event.set("event"sv, "defaultBrowserRequested"sv);
    JavaApplication::send(event);
    reply({});
}

void HubConnection::settings_changed(ByteString settings_json, u64)
{
    JsonObject event;
    event.set("event"sv, "settingsChanged"sv);
    event.set("settings"sv, String::from_utf8_with_replacement_character(settings_json));
    JavaApplication::send(event);
}

void HubConnection::app_display_error_dialog(String message)
{
    JsonObject event;
    event.set("event"sv, "error"sv);
    event.set("message"sv, move(message));
    JavaApplication::send(event);
}

// The application keeps the history itself, and clears it when the user asks the settings page of the engine to.
void HubConnection::app_clear_history_since(UnixDateTime since, IPC::Reply<bool> reply)
{
    JsonObject details;
    details.set("since"sv, since.milliseconds_since_epoch());
    ask("clearHistory"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("success"sv).value_or(false));
    });
}

void HubConnection::app_quit_for_signal()
{
    die();
}

void HubConnection::web_ui_opened(u64 web_ui_id, String host, WebView::IsPrivate)
{
    JsonObject event;
    event.set("event"sv, "browserPageOpened"sv);
    event.set("page"sv, web_ui_id);
    event.set("host"sv, move(host));
    JavaApplication::send(event);
}

void HubConnection::web_ui_message(u64 web_ui_id, String name, JsonValue data)
{
    JsonObject event;
    event.set("event"sv, "browserPageMessage"sv);
    event.set("page"sv, web_ui_id);
    event.set("name"sv, move(name));
    event.set("data"sv, move(data));
    JavaApplication::send(event);
}

void HubConnection::web_ui_closed(u64 web_ui_id)
{
    JsonObject event;
    event.set("event"sv, "browserPageClosed"sv);
    event.set("page"sv, web_ui_id);
    JavaApplication::send(event);
}

// --- Extensions

static JsonObject describe(Hub::ExtensionActionState const& state)
{
    JsonObject object;
    object.set("title"sv, state.title);
    object.set("badge"sv, state.badge_text);
    object.set("isEnabled"sv, state.enabled);
    set_image(object, "icon"sv, state.icon);
    set_image(object, "darkIcon"sv, state.dark_icon);
    if (state.badge_background_color.has_value())
        object.set("badgeColor"sv, static_cast<i32>(state.badge_background_color->value()));
    if (state.badge_text_color.has_value())
        object.set("badgeTextColor"sv, static_cast<i32>(state.badge_text_color->value()));
    return object;
}

static JsonArray describe(Vector<Hub::ExtensionPermissionGroup> const& groups)
{
    JsonArray array;
    for (auto const& group : groups) {
        JsonObject object;
        object.set("heading"sv, group.heading);
        JsonArray lines;
        for (auto const& line : group.lines)
            lines.must_append(line);
        object.set("lines"sv, move(lines));
        array.must_append(move(object));
    }
    return array;
}

void HubConnection::installed_extensions_changed(String extensions_json)
{
    auto extensions = JsonValue::from_string(extensions_json);
    if (extensions.is_error())
        return;
    JsonObject event;
    event.set("event"sv, "installedExtensions"sv);
    event.set("extensions"sv, extensions.release_value());
    JavaApplication::send(event);
}

void HubConnection::extension_actions_changed(Vector<Hub::ExtensionAction> actions, bool)
{
    JsonArray buttons;
    for (auto const& action : actions) {
        // NB: There is no place for a sidebar, and a second button of an extension would look like another extension.
        if (action.secondary || action.button == WebView::ExtensionButton::Sidebar)
            continue;
        JsonObject button;
        button.set("id"sv, action.extension_id);
        button.set("name"sv, action.display_name);
        button.set("kind"sv, to_underlying(action.button));
        button.set("hasOptions"sv, action.has_options_page);
        button.set("runsInPrivateTabs"sv, action.runs_in_private_windows);
        button.set("state"sv, describe(action.state));
        JsonArray tabs;
        for (auto const& tab : action.tabs) {
            JsonObject object;
            object.set("view"sv, tab.tab_id);
            object.set("state"sv, describe(tab.state));
            tabs.must_append(move(object));
        }
        button.set("tabs"sv, move(tabs));
        buttons.must_append(move(button));
    }
    JsonObject event;
    event.set("event"sv, "extensionButtons"sv);
    event.set("buttons"sv, move(buttons));
    JavaApplication::send(event);
}

void HubConnection::extension_install_prompt(Hub::ExtensionInstallPrompt prompt, IPC::Reply<bool> reply)
{
    JsonObject details;
    details.set("title"sv, prompt.title);
    details.set("version"sv, prompt.version_line);
    details.set("intro"sv, prompt.intro);
    details.set("groups"sv, describe(prompt.groups));
    details.set("notice"sv, prompt.notice);
    details.set("isSigned"sv, prompt.is_signed);
    details.set("isUpdate"sv, prompt.is_update);
    ask("extensionInstall"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("accepted"sv).value_or(false));
    });
}

void HubConnection::extension_permission_prompt(Hub::ExtensionPermissionPrompt prompt, IPC::Reply<bool> reply)
{
    JsonObject details;
    details.set("title"sv, prompt.title);
    details.set("intro"sv, prompt.intro);
    details.set("groups"sv, describe(prompt.groups));
    ask("extensionPermissions"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_bool("accepted"sv).value_or(false));
    });
}

void HubConnection::extension_notice(String title, String text)
{
    JsonObject event;
    event.set("event"sv, "extensionNotice"sv);
    event.set("title"sv, move(title));
    event.set("text"sv, move(text));
    JavaApplication::send(event);
}

void HubConnection::choose_extension_to_install()
{
    JsonObject event;
    event.set("event"sv, "chooseExtension"sv);
    JavaApplication::send(event);
}

// The application opens a sheet for the page, and tells us of its size once it is there.
void HubConnection::extension_popup_open(u64 view_id, u64 owner_view_id, String extension_id, WebView::ExtensionButton, Gfx::IntSize size)
{
    // NB: The Hub must still hear that the popup closed, or it would keep the view.
    if (!find_tab(owner_view_id)) {
        async_extension_popup_dismissed(view_id);
        return;
    }
    // NB: The page paints its first frame before its sheet is there. The surface of the sheet then asks for it.
    auto& tab = add_tab(view_id, Hub::ViewState {}, PageSurface::extension_popup);
    Engine::the().show_in_window(PageSurface::extension_popup, tab);
    JsonObject details;
    details.set("owner"sv, owner_view_id);
    details.set("extension"sv, move(extension_id));
    details.set("height"sv, size.height());
    send_view_event("extensionPopupOpened"sv, view_id, move(details));
}

void HubConnection::extension_popup_resize(u64 view_id, Gfx::IntSize size)
{
    JsonObject details;
    details.set("height"sv, size.height());
    send_view_event("extensionPopupResized"sv, view_id, move(details));
}

void HubConnection::extension_popup_show(u64 view_id)
{
    send_view_event("extensionPopupReady"sv, view_id, {});
    async_extension_popup_did_show(view_id);
}

void HubConnection::extension_popup_close(u64 view_id)
{
    Engine::the().forget_shown_view(view_id);
    remove_tab(view_id);
    send_view_event("extensionPopupClosed"sv, view_id, {});
}

// What extensions ask for of the windows and tabs. There are two windows as far as they know: that of the private tabs, and
// that of the others.
void HubConnection::window_request(WebView::WindowRequest request, IPC::Reply<Optional<String>, Optional<u64>> reply)
{
    switch (request.kind) {
    case WebView::WindowRequest::Kind::ActivateTab:
        if (request.view_id.has_value())
            send_view_event("tabActivated"sv, *request.view_id);
        reply({}, {});
        return;
    case WebView::WindowRequest::Kind::RemoveTab:
        if (request.view_id.has_value())
            send_view_event("tabClosed"sv, *request.view_id);
        reply({}, {});
        return;
    case WebView::WindowRequest::Kind::ChangeWindow:
        // All that there is to change is which window is in front, which the user decides.
        reply({}, {});
        return;
    case WebView::WindowRequest::Kind::OpenWindow: {
        if (request.view_id.has_value())
            break;
        JsonObject event;
        event.set("event"sv, "openUrls"sv);
        event.set("urls"sv, serialize_urls(request.urls));
        event.set("isPrivate"sv, request.is_private);
        event.set("activate"sv, request.focused.value_or(true));
        JavaApplication::send(event);
        reply({}, request.is_private ? private_window_key : window_key);
        return;
    }
    case WebView::WindowRequest::Kind::MoveTabs:
    case WebView::WindowRequest::Kind::SetTabPinned:
    case WebView::WindowRequest::Kind::RemoveWindow:
        break;
    }
    reply("This browser cannot do that with its tabs"_string, {});
}

// --- Translation, which the application does. The Hub gives it the texts of a page, piece by piece.

void HubConnection::translator_detect_language(Web::TranslationLanguageSample sample, IPC::Reply<Optional<String>> reply)
{
    JsonObject details;
    if (sample.declared_language.has_value())
        details.set("declared"sv, *sample.declared_language);
    details.set("text"sv, sample.text.to_well_formed_utf8());
    ask("detectLanguage"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        reply(answer.get_string("language"sv).copy());
    });
}

void HubConnection::translator_target_languages(String source_language, Vector<String> candidates, IPC::Reply<Vector<WebView::Translator::TargetLanguage>> reply)
{
    JsonObject details;
    details.set("source"sv, move(source_language));
    JsonArray languages;
    for (auto const& candidate : candidates)
        languages.must_append(candidate);
    details.set("candidates"sv, move(languages));
    ask("translationLanguages"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        Vector<WebView::Translator::TargetLanguage> result;
        if (auto languages = answer.get_array("languages"sv); languages.has_value()) {
            languages->for_each([&](JsonValue const& language) {
                if (language.is_string())
                    result.append({ .language = language.as_string() });
            });
        }
        reply(move(result));
    });
}

void HubConnection::translator_create_session(u64 session_id, String source_language, String target_language, bool)
{
    JsonObject event;
    event.set("event"sv, "translationStarted"sv);
    event.set("session"sv, session_id);
    event.set("source"sv, move(source_language));
    event.set("target"sv, move(target_language));
    JavaApplication::send(event);
}

void HubConnection::translator_close_session(u64 session_id)
{
    JsonObject event;
    event.set("event"sv, "translationEnded"sv);
    event.set("session"sv, session_id);
    JavaApplication::send(event);
}

void HubConnection::translator_translate(u64 session_id, Web::TranslationUnit unit, IPC::Reply<Optional<Vector<Web::TranslationRun>>> reply)
{
    JsonObject details;
    details.set("session"sv, session_id);
    JsonArray runs;
    for (auto const& run : unit.runs) {
        JsonObject object;
        object.set("text"sv, run.text.to_well_formed_utf8());
        object.set("token"sv, run.token);
        object.set("isKept"sv, run.keep_as_is);
        runs.must_append(move(object));
    }
    details.set("runs"sv, move(runs));
    ask("translate"sv, {}, move(details), move(reply), [](auto const& reply, JsonObject const& answer) {
        auto runs = answer.get_array("runs"sv);
        if (!runs.has_value()) {
            reply({});
            return;
        }
        Vector<Web::TranslationRun> result;
        runs->for_each([&](JsonValue const& value) {
            if (!value.is_object())
                return;
            auto const& run = value.as_object();
            result.append({
                .text = Utf16String::from_utf8(text_or_empty(run, "text"sv)),
                .token = run.get_u32("token"sv).value_or(0),
                .keep_as_is = run.get_bool("isKept"sv).value_or(false),
            });
        });
        reply(move(result));
    });
}

// There is one model for each language.
void HubConnection::translator_choose_session_model_again(u64, bool) { }
// The application gets the languages that it lacks once the user has a page translated.
void HubConnection::translator_open_language_download_settings() { }

// --- What the application does not have: sidebars, spelling and gamepads. The Hub knows of this from what it was started
// with, so most of these are never called.

void HubConnection::extension_idle_time(IPC::Reply<u64> reply) { reply(0); }
void HubConnection::extension_history_search(WebView::ExtensionHistorySearch, IPC::Reply<Optional<Vector<WebView::ExtensionHistoryPage>>> reply) { reply({}); }
void HubConnection::extension_add_history_visit(WebView::ExtensionHistoryVisit, IPC::Reply<bool> reply) { reply(false); }
void HubConnection::extension_remove_history_entry(URL::URL, IPC::Reply<bool> reply) { reply(false); }
void HubConnection::extension_clear_history(IPC::Reply<bool> reply) { reply(false); }
void HubConnection::extension_bookmarks_read(IPC::Reply<String> reply) { reply("[]"_string); }
void HubConnection::extension_bookmarks_edit(String, IPC::Reply<String> reply) { reply("{}"_string); }
void HubConnection::extension_read_closed_sessions(u64, IPC::Reply<String> reply) { reply("[]"_string); }
void HubConnection::extension_forget_closed_session(Optional<u64>, u64, bool, IPC::Reply<bool> reply) { reply(false); }
void HubConnection::extension_restore_closed_session(Optional<u64>, IPC::Reply<Optional<String>, u64, Optional<u64>> reply) { reply("Closed tabs are not available"_string, 0, {}); }
void HubConnection::extension_sidebar_open(u64 view_id, u64, String) { async_destroy_view(view_id); }
// The application opens a window for the view, and tells us of its size once it is there.
void HubConnection::pip_open(u64 view_id, u64 owner_view_id, Gfx::IntSize video_size)
{
    // NB: The Hub must still hear that the window closed, or it would keep the view.
    if (!find_tab(owner_view_id)) {
        async_pip_did_close(view_id, false);
        return;
    }
    m_tabs.set(view_id, make<Tab>(*this, view_id, Hub::ViewState {}, PageSurface::of_picture_in_picture()));
    m_picture_in_picture_view_id = view_id;

    JsonObject details;
    details.set("owner"sv, owner_view_id);
    details.set("width"sv, video_size.width());
    details.set("height"sv, video_size.height());
    send_view_event("pictureInPictureOpened"sv, view_id, move(details));
}
void HubConnection::spell_checker_check(i64, Utf16String, IPC::Reply<Vector<Web::SpellingError>> reply) { reply({}); }
void HubConnection::spell_checker_guesses(i64, Utf16String, IPC::Reply<Vector<Utf16String>> reply) { reply({}); }
void HubConnection::spell_checker_suggest(i64, Utf16String, u32, IPC::Reply<Optional<Web::WritingSuggestion>> reply) { reply({}); }
void HubConnection::spell_checker_find_text_replacement(i64, Utf16String, IPC::Reply<Optional<Web::TextReplacement>> reply) { reply({}); }
void HubConnection::crash_reports_changed() { }
void HubConnection::pip_hide(u64 view_id)
{
    if (m_picture_in_picture_view_id == view_id)
        send_view_event("pictureInPictureClosed"sv, view_id, {});
}

void HubConnection::pip_set_video_size(u64 view_id, Gfx::IntSize video_size)
{
    JsonObject details;
    details.set("width"sv, video_size.width());
    details.set("height"sv, video_size.height());
    send_view_event("pictureInPictureVideoChanged"sv, view_id, move(details));
}

void HubConnection::pip_close(u64 view_id)
{
    async_destroy_view(view_id);
    remove_tab(view_id);
    if (m_picture_in_picture_view_id != view_id)
        return;
    m_picture_in_picture_view_id.clear();
    send_view_event("pictureInPictureClosed"sv, view_id, {});
}
void HubConnection::new_tab_page_override_changed(Optional<URL::URL>) { }
void HubConnection::extension_suggestions_changed(u64, u64, u64, Vector<WebView::ExtensionOmnibox::Suggestion>) { }
void HubConnection::extension_default_suggestion_changed(u64, String) { }
void HubConnection::extension_theme_changed(u64, String) { }
void HubConnection::extension_shortcuts_changed(Vector<String>, Vector<String>, Vector<Hub::ExtensionKeyword>) { }
void HubConnection::extension_sidebar_visibility(u64, bool) { }
void HubConnection::extension_sidebar_close(u64) { }
void HubConnection::system_prompt_did_open() { }
void HubConnection::system_prompt_did_close() { }
void HubConnection::gamepad_start(bool) { }
void HubConnection::gamepad_set_polling(bool) { }
void HubConnection::gamepad_rumble(u32, u16, u16, u32) { }
void HubConnection::gamepad_rumble_triggers(u32, u16, u16, u32) { }
void HubConnection::spell_checker_close_document(i64) { }
void HubConnection::spell_checker_ignore(i64, Utf16String) { }
void HubConnection::spell_checker_learn(i64, Utf16String) { }
void HubConnection::external_url_release_handler(u64) { }
void HubConnection::detached_downloads_changed(bool) { }
void HubConnection::app_update_tabs_display() { }
void HubConnection::app_did_enable_devtools(u16) { }
void HubConnection::app_did_disable_devtools() { }
void HubConnection::app_gpu_painting_changed(bool) { }
void HubConnection::app_display_openssl_mismatch(String, String) { }
void HubConnection::app_display_update_check_result(WebView::UpdateCheckResult::Kind, Optional<String>, Optional<URL::URL>, WebView::InstallMethod, bool, WebView::UpdateCheckTrigger) { }
void HubConnection::app_finish_update_download(String, WebView::UpdateDownloadResult, ByteString) { }
void HubConnection::app_display_download_confirmation_dialog(String, ByteString) { }
void HubConnection::app_did_handle_download_path() { }
void HubConnection::private_host_settings_forgotten() { }
void HubConnection::view_refresh_extension_menu(u64, u64, WebView::ExtensionMenu) { }
void HubConnection::view_did_make_link_to_highlight(u64, Optional<URL::URL>) { }
void HubConnection::view_session_history_changed(u64, WebView::SessionHistorySnapshot, URL::URL) { }
void HubConnection::view_update_phone_prompt(u64, WebView::PhonePromptState) { }
void HubConnection::view_dismiss_passkey_prompt(u64 view_id)
{
    send_view_event("passkeyPromptDismissed"sv, view_id, {});
}

void HubConnection::view_show_passkey_message(u64, WebView::PasskeyMessage, String) { }
void HubConnection::view_request_dictionary_lookup(u64, WebView::DictionaryLookup, Gfx::IntPoint) { }
void HubConnection::view_update_zoom(u64) { }
void HubConnection::view_navigation_load_finish(u64, URL::URL) { }
void HubConnection::view_accept_presented_backing_store(u64, i32, Gfx::IntRect) { }
void HubConnection::page_host_set_remote_layer(u64, Compositing::RemoteLayerHostHandle) { }
void HubConnection::view_did_present_frame_in_remote_layer(u64, Gfx::IntSize, double) { }
void HubConnection::view_finish_handling_key_event(u64, u64, Web::KeyEvent) { }
void HubConnection::view_finish_handling_drag_event(u64, u64, Web::DragEvent) { }
void HubConnection::view_release_input(u64, u64) { }
void HubConnection::view_set_tab_successor(u64, Optional<u64>) { }
// FIXME: Discard tabs in the background, which the application can load again, when the system is short of memory.
void HubConnection::view_discard(u64 view_id, u64 generation) { async_view_decline_discard(view_id, generation); }
void HubConnection::view_link_hover(u64, URL::URL) { }
void HubConnection::view_link_unhover(u64) { }
void HubConnection::view_title_change(u64, Utf16String) { }
void HubConnection::view_url_change(u64, URL::URL) { }
void HubConnection::view_loading_state_change(u64, bool) { }
void HubConnection::view_top_level_navigation_commit(u64, bool) { }
void HubConnection::view_browser_history_traversal_complete(u64) { }
void HubConnection::view_cursor_change(u64, Gfx::Cursor) { }
void HubConnection::view_enter_tooltip_area(u64, ByteString) { }
void HubConnection::view_leave_tooltip_area(u64) { }
void HubConnection::view_content_blocking_change(u64, WebView::ContentBlockingSnapshot) { }
void HubConnection::view_page_cover_change(u64, bool) { }
void HubConnection::view_request_set_prompt_text(u64, Utf16String) { }
void HubConnection::view_before_browser_initiated_navigation(u64) { }
void HubConnection::view_history_traversal_from_input(u64, u64) { }
void HubConnection::view_request_accept_dialog(u64) { }
void HubConnection::view_request_dismiss_dialog(u64) { }
void HubConnection::view_request_website_issue_report(u64) { }
void HubConnection::view_request_screenshot(u64) { }
void HubConnection::view_restore_window(u64) { }
void HubConnection::view_reposition_window(u64, Gfx::IntPoint) { }
void HubConnection::view_resize_window(u64, Gfx::IntSize) { }
void HubConnection::view_maximize_window(u64) { }
void HubConnection::view_minimize_window(u64) { }
void HubConnection::view_pointer_lock_change(u64, bool, String) { }
void HubConnection::view_tab_indicator_change(u64, WebView::TabIndicator, bool) { }
void HubConnection::view_picture_in_picture_control_activated(u64, Compositing::PictureInPictureControl) { }
void HubConnection::view_page_background_color_change(u64, Gfx::Color) { }

static JsonArray serialize(Vector<Utf16String> const& strings)
{
    JsonArray array;
    for (auto const& string : strings)
        array.must_append(string.to_well_formed_utf8());
    return array;
}

void HubConnection::view_enter_autofill_field(u64 view_id, Web::HTML::CrossProcessId document_id, URL::Origin origin, Utf16String name)
{
    // NB: The application gives the document back as it is, along with what the user chose for it.
    m_document_to_fill_in = document_id;
    JsonObject details;
    details.set("origin"sv, origin.serialize());
    details.set("field"sv, name.to_well_formed_utf8());
    send_view_event("autofillFieldEntered"sv, view_id, move(details));
}

void HubConnection::view_submit_autofill_fields(u64 view_id, URL::Origin origin, Vector<Utf16String> names, Vector<Utf16String> values)
{
    JsonObject details;
    details.set("origin"sv, origin.serialize());
    details.set("fields"sv, serialize(names));
    details.set("values"sv, serialize(values));
    send_view_event("autofillFieldsSubmitted"sv, view_id, move(details));
}

void HubConnection::fill_in_fields(u64 view_id, URL::Origin const& origin, Vector<Utf16String> names, Vector<Utf16String> values)
{
    if (m_document_to_fill_in.has_value())
        async_view_fill_in_fields(view_id, *m_document_to_fill_in, origin, move(names), move(values));
}
void HubConnection::view_crash_overlay_state_change(u64, bool) { }
void HubConnection::view_crash_report_saved(u64) { }
void HubConnection::view_performance_stats(u64, WebView::TabPerformanceStats) { }
void HubConnection::view_compositor_layers_change(u64, Compositing::CompositorLayersDescription) { }

}
