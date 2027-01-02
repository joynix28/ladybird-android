/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Function.h>
#include <AK/HashMap.h>
#include <AK/JsonObject.h>
#include <AK/NonnullOwnPtr.h>
#include <Hub/HubClientEndpoint.h>
#include <Hub/HubServerEndpoint.h>
#include <LibIPC/ConnectionToServer.h>
#include <LibIPC/Reply.h>
#include <UI/Android/native/PageSurface.h>
#include <UI/Android/native/Tab.h>

namespace AndroidUI {

// The application's end of its connection to the Hub.
class HubConnection final
    : public IPC::ConnectionToServer<HubClientEndpoint, HubServerEndpoint>
    , public HubClientEndpoint {
    C_OBJECT_ABSTRACT(HubConnection)

public:
    explicit HubConnection(NonnullOwnPtr<IPC::Transport>);
    virtual ~HubConnection() override;

    // The Hub has answered initialize(), so from now on the application cannot go on without it.
    void did_initialize() { m_did_initialize = true; }

    // What extensions know the windows by: that of the private tabs, and that of the others.
    static constexpr u64 window_key = 1;
    static constexpr u64 private_window_key = 2;

    Tab* find_tab(u64 view_id);
    Tab& add_tab(u64 view_id, Hub::ViewState, u32 window = PageSurface::browser_window);
    // The view with the video that goes on in a small window of its own, if there is one.
    Tab* picture_in_picture();
    void remove_tab(u64 view_id);

    // The application answers a question that it was asked. Not every question is still waiting: the page that asked it
    // can be gone.
    void answer(u64 question_id, JsonObject const& answer);

    void did_receive_watched_position(u64 watch_id, JsonObject const& position);

    // Fills in the fields around the one that the user last went into, if its document still is of the origin.
    void fill_in_fields(u64 view_id, URL::Origin const&, Vector<Utf16String> names, Vector<Utf16String> values);

private:
    virtual void die() override;

    // Sends the question to the application. What the application answers goes to the callback along with the reply.
    template<typename Reply, typename OnAnswer>
    void ask(StringView question, Optional<u64> view_id, JsonObject details, Reply, OnAnswer);
    void withdraw(u64 question_id);

    void send_view_event(StringView event, u64 view_id, JsonObject details = {});

    HashMap<u64, NonnullOwnPtr<Tab>> m_tabs;
    Optional<u64> m_picture_in_picture_view_id;
    Optional<Web::HTML::CrossProcessId> m_document_to_fill_in;
    HashMap<u64, Function<void(JsonObject const&)>> m_questions;
    u64 m_next_question_id { 1 };
    bool m_did_initialize { false };

    // ^HubClientEndpoint
    virtual void crash_reports_changed() override;
    virtual void app_open_new_tab(Vector<URL::URL> urls) override;
    virtual void app_open_new_window(Vector<URL::URL> urls, WebView::IsPrivate is_private) override;
    virtual void pip_open(u64 view_id, u64 owner_view_id, Gfx::IntSize video_size) override;
    virtual void pip_hide(u64 view_id) override;
    virtual void pip_set_video_size(u64 view_id, Gfx::IntSize video_size) override;
    virtual void pip_close(u64 view_id) override;
    virtual void new_tab_page_override_changed(Optional<URL::URL>) override;
    virtual void extension_suggestions_changed(u64 view_id, u64 load_serial, u64 query_id, Vector<WebView::ExtensionOmnibox::Suggestion>) override;
    virtual void extension_default_suggestion_changed(u64 load_serial, String description) override;
    virtual void extension_theme_changed(u64 window_key, String colors_json) override;
    virtual void extension_shortcuts_changed(Vector<String>, Vector<String>, Vector<Hub::ExtensionKeyword>) override;
    virtual void extension_actions_changed(Vector<Hub::ExtensionAction> actions, bool has_loaded_extensions) override;
    virtual void installed_extensions_changed(String extensions_json) override;
    virtual void extension_sidebar_open(u64 view_id, u64 window_key, String extension_id) override;
    virtual void extension_sidebar_visibility(u64 view_id, bool visible) override;
    virtual void extension_sidebar_close(u64 view_id) override;
    virtual void extension_popup_open(u64 view_id, u64 owner_view_id, String extension_id, WebView::ExtensionButton button, Gfx::IntSize size) override;
    virtual void extension_popup_resize(u64 view_id, Gfx::IntSize size) override;
    virtual void extension_popup_show(u64 view_id) override;
    virtual void extension_popup_close(u64 view_id) override;
    virtual void extension_install_prompt(Hub::ExtensionInstallPrompt prompt, IPC::Reply<bool> reply) override;
    virtual void extension_permission_prompt(Hub::ExtensionPermissionPrompt prompt, IPC::Reply<bool> reply) override;
    virtual void extension_notice(String title, String text) override;
    virtual void choose_extension_to_install() override;
    virtual void notification_show(u64 id, u64 page_id, Optional<u64> replaces, Web::NotificationsAPI::NotificationData data, String attribution, Optional<Gfx::ShareableBitmap> icon) override;
    virtual void notification_close(u64 id) override;
    virtual void media_session_update(Optional<Web::MediaSession::MediaSessionState>) override;
    virtual void geolocation_start() override;
    virtual void geolocation_request_position(IPC::Reply<Hub::GeolocationResult> reply) override;
    virtual void geolocation_start_watching(u64 id) override;
    virtual void geolocation_stop_watching(u64 id) override;
    virtual void translator_detect_language(Web::TranslationLanguageSample sample, IPC::Reply<Optional<String>> reply) override;
    virtual void translator_target_languages(String source_language, Vector<String> candidates, IPC::Reply<Vector<WebView::Translator::TargetLanguage>> reply) override;
    virtual void translator_create_session(u64 session_id, String source_language, String target_language, bool prefer_higher_quality) override;
    virtual void translator_choose_session_model_again(u64 session_id, bool prefer_higher_quality) override;
    virtual void translator_close_session(u64 session_id) override;
    virtual void translator_translate(u64 session_id, Web::TranslationUnit unit, IPC::Reply<Optional<Vector<Web::TranslationRun>>> reply) override;
    virtual void translator_open_language_download_settings() override;
    virtual void system_prompt_did_open() override;
    virtual void system_prompt_did_close() override;
    virtual void capture_request_authorization(WebView::CaptureDevice device, IPC::Reply<WebView::CaptureAuthorization> reply) override;
    virtual void default_browser_make_default(IPC::Reply<WebView::MakeDefaultBrowserResult> reply) override;
    virtual void gamepad_start(bool ignore_system_gamepads) override;
    virtual void gamepad_set_polling(bool polling) override;
    virtual void gamepad_rumble(u32 handle, u16 low_frequency_magnitude, u16 high_frequency_magnitude, u32 duration_ms) override;
    virtual void gamepad_rumble_triggers(u32 handle, u16 left_magnitude, u16 right_magnitude, u32 duration_ms) override;
    virtual void spell_checker_close_document(i64 document_tag) override;
    virtual void spell_checker_check(i64 document_tag, Utf16String text, IPC::Reply<Vector<Web::SpellingError>> reply) override;
    virtual void spell_checker_guesses(i64 document_tag, Utf16String word, IPC::Reply<Vector<Utf16String>> reply) override;
    virtual void spell_checker_ignore(i64 document_tag, Utf16String word) override;
    virtual void spell_checker_learn(i64 document_tag, Utf16String word) override;
    virtual void spell_checker_suggest(i64 document_tag, Utf16String text, u32 caret_offset, IPC::Reply<Optional<Web::WritingSuggestion>> reply) override;
    virtual void spell_checker_find_text_replacement(i64 document_tag, Utf16String text, IPC::Reply<Optional<Web::TextReplacement>> reply) override;
    virtual void app_focus_view_from_notification(u64 view_id) override;
    virtual void app_open_url_in_new_tab_from_notification(URL::URL url, Optional<u64> view_id, WebView::IsPrivate is_private) override;
    virtual void external_url_resolve_handler(URL::URL url, IPC::Reply<Optional<u64>, String, bool> reply) override;
    virtual void external_url_launch(u64 handler_id, URL::URL url, IPC::Reply<bool> reply) override;
    virtual void external_url_release_handler(u64 handler_id) override;
    virtual void download_added(Hub::DownloadState download) override;
    virtual void download_updated(Hub::DownloadState download) override;
    virtual void detached_downloads_changed(bool) override;
    virtual void download_removed(u64 id, WebView::IsPrivate is_private) override;
    virtual void app_open_url_in_new_tab(URL::URL url, Web::HTML::ActivateTab activate_tab, Optional<u64> source_view_id, WebView::IsPrivate is_private) override;
    virtual void app_open_url_in_new_window(URL::URL url, WebView::IsPrivate is_private) override;
    virtual void app_open_navigation_in_new_tab(Web::HTML::PreparedNavigationDescriptor navigation, Web::HTML::ActivateTab activate_tab, Optional<u64> source_view_id, WebView::IsPrivate is_private) override;
    virtual void app_open_navigation_in_new_window(Web::HTML::PreparedNavigationDescriptor navigation, WebView::IsPrivate is_private) override;
    virtual void app_set_clipboard_text(String text, WebView::Application::ClipboardType type) override;
    virtual void app_insert_clipboard_item(Web::Clipboard::SystemClipboardItem item) override;
    virtual void app_update_tabs_display() override;
    virtual void app_clear_history_since(UnixDateTime since, IPC::Reply<bool>) override;
    virtual void app_quit_for_signal() override;
    virtual void app_did_enable_devtools(u16 port) override;
    virtual void app_did_disable_devtools() override;
    virtual void app_gpu_painting_changed(bool gpu_painting_enabled) override;
    virtual void app_open_urls_in_new_tabs(Vector<URL::URL> urls) override;
    virtual void app_open_view_in_new_tab(u64 view_id, Optional<u64> source_view_id, WebView::IsPrivate is_private, Web::HTML::ActivateTab activate_tab) override;
    virtual void window_request(WebView::WindowRequest request, IPC::Reply<Optional<String>, Optional<u64>> reply) override;
    virtual void extension_idle_time(IPC::Reply<u64> reply) override;
    virtual void extension_history_search(WebView::ExtensionHistorySearch search, IPC::Reply<Optional<Vector<WebView::ExtensionHistoryPage>>> reply) override;
    virtual void extension_add_history_visit(WebView::ExtensionHistoryVisit visit, IPC::Reply<bool> reply) override;
    virtual void extension_remove_history_entry(URL::URL url, IPC::Reply<bool> reply) override;
    virtual void extension_clear_history(IPC::Reply<bool> reply) override;
    virtual void extension_bookmarks_read(IPC::Reply<String> reply) override;
    virtual void extension_bookmarks_edit(String edit_json, IPC::Reply<String> reply) override;
    virtual void extension_read_closed_sessions(u64 max_results, IPC::Reply<String> reply) override;
    virtual void extension_forget_closed_session(Optional<u64> source_window_key, u64 closed_session_id, bool is_window, IPC::Reply<bool> reply) override;
    virtual void extension_restore_closed_session(Optional<u64> closed_session_id, IPC::Reply<Optional<String>, u64, Optional<u64>> reply) override;
    virtual void app_display_error_dialog(String message) override;
    virtual void app_display_openssl_mismatch(String curl_openssl_version, String linked_openssl_version) override;
    virtual void app_display_update_check_result(WebView::UpdateCheckResult::Kind, Optional<String> version, Optional<URL::URL> release_notes, WebView::InstallMethod, bool has_artifact, WebView::UpdateCheckTrigger) override;
    virtual void app_finish_update_download(String version, WebView::UpdateDownloadResult, ByteString path) override;
    virtual void app_display_download_confirmation_dialog(String download_name, ByteString path) override;
    virtual void app_read_clipboard_text(WebView::Application::ClipboardType type, IPC::Reply<Utf16String> reply) override;
    virtual void app_read_clipboard_item(IPC::Reply<Web::Clipboard::SystemClipboardItem> reply) override;
    virtual void app_ask_user_for_download_path(ByteString file, IPC::Reply<Optional<ByteString>> reply) override;
    virtual void app_did_handle_download_path() override;
    virtual void settings_changed(ByteString settings_json, u64 last_applied_change_id) override;
    virtual void private_host_settings_forgotten() override;
    virtual void web_ui_opened(u64 web_ui_id, String host, WebView::IsPrivate is_private) override;
    virtual void web_ui_message(u64 web_ui_id, String name, JsonValue data) override;
    virtual void web_ui_closed(u64 web_ui_id) override;
    virtual void view_refresh_extension_menu(u64 view_id, u64 request_id, WebView::ExtensionMenu menu) override;
    virtual void view_request_context_menu(u64 view_id, WebView::ContextMenuRequest request) override;
    virtual void view_did_make_link_to_highlight(u64 view_id, Optional<URL::URL> url) override;
    virtual void view_session_history_changed(u64 view_id, WebView::SessionHistorySnapshot history, URL::URL url) override;
    virtual void view_visited_page(u64 view_id, URL::URL url, Optional<String> title, WebView::HistoryVisitTransition transition) override;
    virtual void view_visited_page_title_change(u64 view_id, URL::URL url, String title) override;
    virtual void view_favicon_change(u64 view_id, Optional<Gfx::ShareableBitmap> favicon, Optional<URL::URL> icon_url, Vector<URL::URL> redirect_sources) override;
    virtual void view_request_before_unload(u64 view_id, String source, IPC::Reply<bool> reply) override;
    virtual void view_request_external_url_confirmation(u64 view_id, URL::URL url, URL::Origin initiator_origin, String application_name, IPC::Reply<bool> reply) override;
    virtual void view_request_permission(u64 view_id, WebView::PermissionPromptRequest request, IPC::Reply<Web::Permissions::PromptOutcome> reply) override;
    virtual void view_request_passkey_choice(u64 view_id, WebView::PasskeyChoiceKind kind, String rp_id, Vector<Utf16String> options, IPC::Reply<Optional<u32>> reply) override;
    virtual void view_request_security_key_prompt(u64 view_id, WebView::SecurityKeyPromptKind kind, String rp_id, ByteBuffer qr_code, IPC::Reply<> reply) override;
    virtual void view_update_phone_prompt(u64 view_id, WebView::PhonePromptState state) override;
    virtual void view_dismiss_passkey_prompt(u64 view_id) override;
    virtual void view_request_media_keys(u64 view_id, URL::Origin origin, String request, IPC::Reply<String> reply) override;
    virtual void view_request_pin(u64 view_id, WebView::PinPromptReason reason, String rp_id, IPC::Reply<Optional<String>> reply) override;
    virtual void view_show_passkey_message(u64 view_id, WebView::PasskeyMessage message, String rp_id) override;
    virtual void view_request_date_picker(u64 view_id, Utf16String input_type, Utf16String value, Utf16String minimum, Utf16String maximum, IPC::Reply<Optional<Utf16String>> reply) override;
    virtual void view_request_dictionary_lookup(u64 view_id, WebView::DictionaryLookup lookup, Gfx::IntPoint position) override;
    virtual void view_open_new_view(u64 view_id, u64 new_view_id, Hub::ViewState new_view_state, Web::HTML::ActivateTab activate_tab, Web::HTML::WebViewHints hints) override;
    virtual void view_update_zoom(u64 view_id) override;
    virtual void view_navigation_load_start(u64 view_id, URL::URL url) override;
    virtual void view_navigation_load_finish(u64 view_id, URL::URL url) override;
    virtual void view_install_backing_stores(u64 view_id, u64 page_id, Vector<i32> bitmap_ids, Vector<Gfx::SharedImage> backing_stores) override;
    virtual void view_add_backing_stores(u64 view_id, Vector<i32> bitmap_ids, Vector<Gfx::SharedImage> backing_stores) override;
    virtual void view_retire_backing_stores(u64 view_id, Vector<i32> bitmap_ids) override;
    virtual void view_present_backing_store(u64 view_id, u64 page_id, i32 bitmap_id, Gfx::IntSize size, double device_pixel_ratio) override;
    virtual void view_accept_presented_backing_store(u64 view_id, i32 bitmap_id, Gfx::IntRect damage_rect) override;
    virtual void view_keep_front_backing_store_as_backup(u64 view_id) override;
    virtual void view_clear_backup_backing_store(u64 view_id) override;
    virtual void view_clear_backing_stores(u64 view_id) override;
    virtual void page_host_set_remote_layer(u64 page_host_id, Compositing::RemoteLayerHostHandle host_handle) override;
    virtual void view_did_present_frame_in_remote_layer(u64 view_id, Gfx::IntSize size, double device_pixel_ratio) override;
    virtual void view_finish_handling_key_event(u64 view_id, u64 input_id, Web::KeyEvent event) override;
    virtual void view_finish_handling_mouse_event(u64 view_id, u64 input_id, Web::MouseEvent event, Web::EventResult result) override;
    virtual void view_finish_handling_drag_event(u64 view_id, u64 input_id, Web::DragEvent event) override;
    virtual void view_release_input(u64 view_id, u64 input_id) override;
    virtual void view_state_changed(u64 view_id, Hub::ViewState state) override;
    virtual void view_load_finish(u64 view_id, URL::URL url) override;
    virtual void view_activate_tab(u64 view_id) override;
    virtual void view_activate_tab_and_window(u64 view_id) override;
    virtual void view_close(u64 view_id) override;
    virtual void view_set_tab_successor(u64 view_id, Optional<u64> successor_id) override;
    virtual void view_discard(u64 view_id, u64 generation) override;
    virtual void view_link_hover(u64 view_id, URL::URL url) override;
    virtual void view_link_unhover(u64 view_id) override;
    virtual void view_title_change(u64 view_id, Utf16String title) override;
    virtual void view_url_change(u64 view_id, URL::URL url) override;
    virtual void view_loading_state_change(u64 view_id, bool is_loading) override;
    virtual void view_top_level_navigation_commit(u64 view_id, bool commits_load) override;
    virtual void view_browser_history_traversal_complete(u64 view_id) override;
    virtual void view_cursor_change(u64 view_id, Gfx::Cursor cursor) override;
    virtual void view_input_method_state_change(u64 view_id) override;
    virtual void view_enter_tooltip_area(u64 view_id, ByteString tooltip) override;
    virtual void view_leave_tooltip_area(u64 view_id) override;
    virtual void view_content_blocking_change(u64 view_id, WebView::ContentBlockingSnapshot snapshot) override;
    virtual void view_request_alert(u64 view_id, URL::Origin origin, Utf16String message, IPC::Reply<> reply) override;
    virtual void view_request_confirm(u64 view_id, URL::Origin origin, Utf16String message, IPC::Reply<bool> reply) override;
    virtual void view_request_prompt(u64 view_id, URL::Origin origin, Utf16String message, Utf16String default_value, IPC::Reply<Optional<Utf16String>> reply) override;
    virtual void view_request_authentication(u64 view_id, URL::URL url, bool navigates_top_level_traversable, IPC::Reply<Optional<Utf16String>, Utf16String> reply) override;
    virtual void view_page_cover_change(u64 view_id, bool is_covered) override;
    virtual void view_request_set_prompt_text(u64 view_id, Utf16String message) override;
    virtual void view_before_browser_initiated_navigation(u64 view_id) override;
    virtual void view_history_traversal_from_input(u64 view_id, u64 input_id) override;
    virtual void view_request_accept_dialog(u64 view_id) override;
    virtual void view_request_dismiss_dialog(u64 view_id) override;
    virtual void view_request_website_issue_report(u64 view_id) override;
    virtual void view_request_screenshot(u64 view_id) override;
    virtual void view_accessibility_tree_received(u64 view_id, u64 sequence, WebView::EncodedAccessibilityTree tree) override;
    virtual void view_accessibility_tree_changed(u64 view_id, u64 base_sequence, u64 sequence, WebView::EncodedAccessibilityTreeDelta delta) override;
    virtual void view_accessibility_focus_changed(u64 view_id, i64 node_id) override;
    virtual void view_restore_window(u64 view_id) override;
    virtual void view_reposition_window(u64 view_id, Gfx::IntPoint position) override;
    virtual void view_resize_window(u64 view_id, Gfx::IntSize size) override;
    virtual void view_maximize_window(u64 view_id) override;
    virtual void view_minimize_window(u64 view_id) override;
    virtual void view_fullscreen_window(u64 view_id) override;
    virtual void view_exit_fullscreen_window(u64 view_id) override;
    virtual void view_pointer_lock_change(u64 view_id, bool locked, String host) override;
    virtual void view_request_color_picker(u64 view_id, u64 picker_id, Color current_color) override;
    virtual void view_withdraw_color_picker(u64 view_id) override;
    virtual void view_request_paste_confirmation(u64 view_id, IPC::Reply<bool> reply) override;
    virtual void view_request_display_capture_choice(u64 view_id, ScreenCapture::SelectionOptions options, URL::Origin origin_of_asking_document, IPC::Reply<Optional<WebView::DisplayCaptureChoice>> reply) override;
    virtual void view_tab_indicator_change(u64 view_id, WebView::TabIndicator indicator, bool visible) override;
    virtual void view_request_file_picker(u64 view_id, Web::HTML::FileFilter accepted_file_types, Web::HTML::AllowMultipleFiles allow_multiple_files, IPC::Reply<Vector<Web::HTML::SelectedFile>> reply) override;
    virtual void view_show_validation_message(u64 view_id, Gfx::IntPoint position, Utf16String message) override;
    virtual void view_update_select_dropdown(u64 view_id, Gfx::IntRect select_rect, float item_font_size, Vector<Web::HTML::SelectItem> items) override;
    virtual void view_request_select_dropdown(u64 view_id, Gfx::IntRect select_rect, float item_font_size, Vector<Web::HTML::SelectItem> items, IPC::Reply<Optional<u32>> reply) override;
    virtual void view_picture_in_picture_control_activated(u64 view_id, Compositing::PictureInPictureControl control) override;
    virtual void view_find_in_page(u64 view_id, size_t current_match_index, Optional<size_t> total_match_count) override;
    virtual void view_page_background_color_change(u64 view_id, Gfx::Color color) override;
    virtual void view_enter_autofill_field(u64 view_id, Web::HTML::CrossProcessId document_id, URL::Origin origin, Utf16String name) override;
    virtual void view_submit_autofill_fields(u64 view_id, URL::Origin origin, Vector<Utf16String> names, Vector<Utf16String> values) override;
    virtual void view_screen_wake_lock_state_changed(u64 view_id, Web::ScreenWakeLockState state) override;
    virtual void view_web_content_crashed(u64 view_id, WebView::ViewImplementation::WebContentCrashReason reason) override;
    virtual void view_crash_overlay_state_change(u64 view_id, bool active) override;
    virtual void view_crash_report_saved(u64 view_id) override;
    virtual void view_performance_stats(u64 view_id, WebView::TabPerformanceStats stats) override;
    virtual void view_compositor_layers_change(u64 view_id, Compositing::CompositorLayersDescription layers) override;
};

}
