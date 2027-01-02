/*
 * Copyright (c) 2027-present, joynix28.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/Hex.h>
#include <AK/JsonArray.h>
#include <AK/LexicalPath.h>
#include <AK/Time.h>
#include <LibCore/File.h>
#include <LibCore/Process.h>
#include <LibCore/Resource.h>
#include <LibCore/System.h>
#include <LibGfx/SystemTheme.h>
#include <LibIPC/EncodedBytes.h>
#include <LibIPC/Transport.h>
#include <LibThreading/Thread.h>
#include <LibURL/Parser.h>
#include <LibWebCommon/WebView/Utilities.h>
#include <LibWebView/PasskeyTransferAndroid.h>
#include <UI/Android/native/Engine.h>
#include <UI/Android/native/JavaApplication.h>
#include <UI/Android/native/PageSurface.h>

#include <android/log.h>
#include <fcntl.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/wait.h>
#include <unistd.h>

namespace AndroidUI {

Engine& Engine::the()
{
    static NeverDestroyed<Engine> engine;
    return *engine;
}

static StringView text(JsonObject const& object, StringView key)
{
    auto value = object.get_string(key);
    return value.has_value() ? value->bytes_as_string_view() : StringView {};
}

static Vector<String> texts(JsonObject const& object, StringView key)
{
    Vector<String> strings;
    if (auto values = object.get_array(key); values.has_value()) {
        values->for_each([&](JsonValue const& value) {
            if (value.is_string())
                strings.append(value.as_string());
        });
    }
    return strings;
}

static Vector<ByteString> byte_strings(JsonObject const& object, StringView key)
{
    Vector<ByteString> strings;
    if (auto array = object.get_array(key); array.has_value()) {
        array->for_each([&](JsonValue const& value) {
            if (value.is_string())
                strings.append(value.as_string().to_byte_string());
        });
    }
    return strings;
}

static Vector<Utf16String> utf16_strings(JsonObject const& object, StringView key)
{
    Vector<Utf16String> strings;
    if (auto array = object.get_array(key); array.has_value()) {
        array->for_each([&](JsonValue const& value) {
            if (value.is_string())
                strings.append(Utf16String::from_utf8(value.as_string()));
        });
    }
    return strings;
}

static URL::URL parse_url(StringView input)
{
    if (auto url = URL::Parser::basic_parse(input); url.has_value())
        return url.release_value();
    return URL::Parser::basic_parse("about:blank"sv).release_value();
}

static Web::DevicePixelSize viewport_size(JsonObject const& object)
{
    return { Web::DevicePixels(max(1, object.get_i32("width"sv).value_or(1))), Web::DevicePixels(max(1, object.get_i32("height"sv).value_or(1))) };
}

static double device_pixel_ratio(JsonObject const& object)
{
    return object.get_double_with_precision_loss("devicePixelRatio"sv).value_or(1);
}

// What the processes of the browser write to their standard error output goes nowhere in an application, so this process
// reads it, and adds it to the log of the system. The processes that this one starts inherit the output.
static ErrorOr<void> forward_output_to_log()
{
    int descriptors[2] { -1, -1 };
    if (pipe2(descriptors, O_CLOEXEC) < 0)
        return Error::from_syscall("pipe2"sv, errno);
    for (auto output : { STDOUT_FILENO, STDERR_FILENO }) {
        if (dup2(descriptors[1], output) < 0)
            return Error::from_syscall("dup2"sv, errno);
    }
    close(descriptors[1]);

    auto thread = Threading::Thread::construct("EngineLog"sv, [descriptor = descriptors[0]]() -> intptr_t {
        auto* input = fdopen(descriptor, "r");
        if (!input)
            return 1;
        char* line = nullptr;
        size_t capacity = 0;
        while (getline(&line, &capacity, input) >= 0) {
            line[strcspn(line, "\n")] = '\0';
            __android_log_write(ANDROID_LOG_INFO, "Engine", line);
        }
        free(line);
        fclose(input);
        return 0;
    });
    thread->start();
    thread->detach();
    return {};
}

static void report_failure_to_start(StringView reason)
{
    JsonObject event;
    event.set("event"sv, "engineFailed"sv);
    event.set("reason"sv, reason);
    JavaApplication::send(event);
}

void Engine::start(ByteString configuration_json)
{
    auto thread = Threading::Thread::construct("Engine"sv, [this, configuration_json = move(configuration_json)]() -> intptr_t {
        JavaApplication::attach_current_thread("Engine");

        auto configuration = JsonValue::from_string(configuration_json);
        if (configuration.is_error() || !configuration.value().is_object()) {
            report_failure_to_start("The configuration is not valid"sv);
            return 1;
        }
        m_configuration = configuration.release_value().as_object();
        if (auto result = run(); result.is_error()) {
            report_failure_to_start(MUST(String::formatted("{}", result.error())));
            return 1;
        }
        return 0;
    });
    thread->start();
    thread->detach();
}

void Engine::post(Function<void()> function)
{
    RefPtr<Core::WeakEventLoopReference> event_loop;
    {
        MutexLocker locker(m_event_loop_mutex);
        event_loop = m_event_loop;
    }
    if (event_loop)
        event_loop->deferred_invoke(move(function));
}

void Engine::update_ui_info(JsonObject const& configuration)
{
    m_ui_info.interface_color_scheme = configuration.get_bool("prefersDark"sv).value_or(false) ? Web::CSS::PreferredColorScheme::Dark : Web::CSS::PreferredColorScheme::Light;
    m_ui_info.prefers_reduced_motion = configuration.get_bool("prefersReducedMotion"sv).value_or(false);
    m_ui_info.prefers_more_contrast = configuration.get_bool("prefersMoreContrast"sv).value_or(false);
    m_ui_info.preferred_languages.clear();
    for (auto const& language : byte_strings(configuration, "languages"sv))
        m_ui_info.preferred_languages.append(MUST(String::from_byte_string(language)));

    auto authorization = [&](StringView key) {
        if (configuration.get_bool(key).value_or(false))
            return WebView::CaptureAuthorization::Authorized;
        return WebView::CaptureAuthorization::NotDetermined;
    };
    m_ui_info.microphone_authorization = authorization("hasMicrophonePermission"sv);
    m_ui_info.camera_authorization = authorization("hasCameraPermission"sv);
    m_ui_info.supports_picture_in_picture = true;
    m_ui_info.has_translator = true;
    m_ui_info.has_location_source = true;
    m_ui_info.location_authorization = Core::GeolocationAuthorization::Unknown;
    m_ui_info.supports_private_browsing_windows = true;
    // The Compositor keeps a page moving after the finger leaves it, as the application does not.
    m_ui_info.reports_scroll_momentum = false;
}

ErrorOr<Hub::InitialState> Engine::start_hub()
{
    auto library_directory = text(m_configuration, "libraryDirectory"sv).to_byte_string();
    auto encoded_ui_info = TRY(IPC::encode_to_bytes(m_ui_info));

    auto arguments = byte_strings(m_configuration, "arguments"sv);
    arguments.append(ByteString::formatted("--ui-info={}", encode_hex(encoded_ui_info)));
    arguments.append(ByteString::formatted("--ui-pid={}", Core::System::getpid()));

    auto sockets = TRY(Core::System::socketpair(AF_LOCAL, SOCK_STREAM | SOCK_CLOEXEC, 0));
    Core::ProcessSpawnOptions spawn_options {
        .name = "ladybird-hub"sv,
        .executable = LexicalPath::join(library_directory, "libladybird-hub.so"sv).string(),
        .arguments = arguments,
    };
    spawn_options.inherited_handles.append({ "ipc"sv, sockets[1] });
    auto process = TRY(Core::Process::spawn(spawn_options));
    sockets[1].close();
    m_hub_pid = process.pid();

    m_hub = adopt_ref(*new HubConnection(TRY(IPC::Transport::adopt_socket(move(sockets[0])))));
    auto state = m_hub->try_initialize();
    if (state.is_error()) {
        m_hub = nullptr;
        auto exit_status = TRY(process.wait_for_termination());
        warnln("The Hub ended with status {} before it answered", exit_status);
        return Error::from_string_literal("The engine ended as it started");
    }
    m_hub->did_initialize();
    return state.release_value();
}

// Starts the Hub, and tells the application of it.
ErrorOr<void> Engine::launch()
{
    auto state = TRY(start_hub());

    JsonObject event;
    event.set("event"sv, "engineStarted"sv);
    event.set("settings"sv, String::from_utf8_with_replacement_character(state.settings_json));
    event.set("userAgent"sv, state.user_agent);
    event.set("compatibleUserAgent"sv, Web::compatible_user_agent);
    event.set("isSandboxDisabled"sv, state.sandbox_is_disabled);
    event.set("paintsWithGpu"sv, state.gpu_painting_enabled);
    JavaApplication::send(event);
    return {};
}

// The Hub ends by itself once nothing holds on to its connection. The next one uses the same files, so it has to wait for that.
void Engine::end_hub()
{
    static constexpr auto time_to_end = AK::Duration::from_seconds(4);
    static constexpr u32 microseconds_between_looks = 20'000;
    m_shown_view_ids.clear();
    m_hub = nullptr;
    if (!m_hub_pid.has_value())
        return;
    auto pid = m_hub_pid.release_value();
    auto deadline = MonotonicTime::now() + time_to_end;
    while (waitpid(pid, nullptr, WNOHANG) == 0) {
        if (MonotonicTime::now() > deadline) {
            (void)kill(pid, SIGKILL);
            (void)waitpid(pid, nullptr, 0);
            return;
        }
        usleep(microseconds_between_looks);
    }
}

// Starts the Hub again after it stopped, or at once if the application has other arguments for it.
void Engine::restart(JsonObject const& command)
{
    auto arguments = command.get_array("arguments"sv);
    if (m_hub && m_hub->is_open()) {
        if (!arguments.has_value())
            return;
        JsonObject event;
        event.set("event"sv, "engineStopped"sv);
        JavaApplication::send(event);
    }
    if (arguments.has_value())
        m_configuration.set("arguments"sv, *arguments);
    end_hub();
    if (auto result = launch(); result.is_error())
        report_failure_to_start(MUST(String::formatted("{}", result.error())));
}

ErrorOr<void> Engine::run()
{
    if (auto result = forward_output_to_log(); result.is_error())
        dbgln("Unable to add the output of the engine to the log: {}", result.error());

    auto& event_loop = Core::EventLoop::initialize_for_current_thread();
    WebView::platform_init(text(m_configuration, "libraryDirectory"sv).to_byte_string());
    update_ui_info(m_configuration);

    m_light_theme = TRY(Gfx::load_system_theme(LexicalPath::join(WebView::s_ladybird_resource_root, "themes/Default.ini"sv).string()));
    m_dark_theme = TRY(Gfx::load_system_theme(LexicalPath::join(WebView::s_ladybird_resource_root, "themes/Dark.ini"sv).string()));

    {
        MutexLocker locker(m_event_loop_mutex);
        m_event_loop = Core::EventLoop::current_weak();
    }
    TRY(launch());

    event_loop.exec();
    return {};
}

Tab* Engine::tab_shown_in(u32 window)
{
    auto view_id = m_shown_view_ids.get(window);
    return view_id.has_value() ? find_tab(*view_id) : nullptr;
}

// Shows a view in a window, in place of the one that it showed.
void Engine::show_in_window(u32 window, Tab& tab)
{
    if (auto* previous = tab_shown_in(window); previous && previous != &tab) {
        previous->set_shown(false);
        m_hub->async_view_set_has_system_focus(previous->view_id(), false);
        m_hub->async_view_set_system_visibility_state(previous->view_id(), Web::HTML::VisibilityState::Hidden);
    }
    m_shown_view_ids.set(window, tab.view_id());
    // NB: A page that is hidden as far as it knows paints nothing new.
    m_hub->async_view_set_system_visibility_state(tab.view_id(), Web::HTML::VisibilityState::Visible);
    m_hub->async_view_set_has_system_focus(tab.view_id(), true);
    tab.set_shown(true);
}

void Engine::forget_shown_view(u64 view_id)
{
    m_shown_view_ids.remove_all_matching([&](auto, auto shown_view_id) { return shown_view_id == view_id; });
}

Tab* Engine::find_tab(u64 view_id)
{
    return m_hub ? m_hub->find_tab(view_id) : nullptr;
}

// NB: The Hub has no part in these. It reads the passkeys from their files whenever a site asks for one.
static void export_passkeys(StringView secret)
{
    WebView::export_passkeys(MUST(String::from_utf8(secret)), [](Optional<JsonArray> passkeys) {
        JsonObject event;
        event.set("event"sv, "passkeysExported"sv);
        if (passkeys.has_value())
            event.set("passkeys"sv, passkeys.release_value());
        JavaApplication::send(event);
    });
}

static void import_passkeys(StringView secret, JsonArray passkeys)
{
    WebView::import_passkeys(MUST(String::from_utf8(secret)), move(passkeys), [](Optional<size_t> count) {
        JsonObject event;
        event.set("event"sv, "passkeysImported"sv);
        if (count.has_value())
            event.set("count"sv, *count);
        JavaApplication::send(event);
    });
}

void Engine::execute(StringView command_json)
{
    auto command = JsonValue::from_string(command_json);
    if (command.is_error() || !command.value().is_object()) {
        warnln("The application sent a command that is not valid");
        return;
    }
    auto const& object = command.value().as_object();
    auto name = text(object, "command"sv);
    if (name == "restart"sv)
        return restart(object);
    if (name == "exportPasskeys"sv)
        return export_passkeys(text(object, "secret"sv));
    if (name == "importPasskeys"sv)
        return import_passkeys(text(object, "secret"sv), object.get_array("passkeys"sv).copy().value_or({}));
    if (m_hub && m_hub->is_open())
        execute(name, object);
}

void Engine::open_tab(JsonObject const& command)
{
    auto prefers_dark = command.get_bool("prefersDark"sv).value_or(false);
    auto pixel_ratio = device_pixel_ratio(command);
    auto size = viewport_size(command);

    WebView::ViewImplementation::ScreenRects screen;
    screen.rects.append({ { 0, 0 }, size });
    screen.available_rects.append({ { 0, 0 }, size });
    screen.main_screen_index = 0;

    Hub::NewViewRequest request {};
    request.is_private = command.get_bool("isPrivate"sv).value_or(false) ? WebView::IsPrivate::Yes : WebView::IsPrivate::No;
    request.device_pixel_ratio = pixel_ratio;
    request.maximum_frames_per_second = command.get_double_with_precision_loss("framesPerSecond"sv).value_or(60);
    request.system_theme = prefers_dark ? m_dark_theme : m_light_theme;
    request.screen_rects = move(screen);
    request.websites_prefer_dark = prefers_dark;
    request.is_tab = true;
    auto response = m_hub->create_view(move(request));

    auto view_id = response.view_id();
    JsonObject event;
    event.set("event"sv, "tabCreated"sv);
    event.set("request"sv, command.get_u64("request"sv).value_or(0));
    if (view_id != 0) {
        auto& tab = m_hub->add_tab(view_id, response.take_state(), command.get_u32("window"sv).value_or(PageSurface::browser_window));
        m_hub->async_view_set_viewport(view_id, size, pixel_ratio);
        event.set("view"sv, view_id);
        event.set("state"sv, tab.describe());
    }
    JavaApplication::send(event);
    if (view_id == 0)
        return;

    auto history = m_histories_of_sleeping_tabs.take(command.get_u64("request"sv).value_or(0));
    auto was_restored = history.has_value() && m_hub->view_restore_session_history_from_snapshot(view_id, history.release_value());
    if (was_restored && !command.get_bool("isNewAddress"sv).value_or(false))
        return;
    if (auto navigation = command.get_string("navigation"sv); navigation.has_value())
        m_hub->async_view_load_held_navigation(view_id, Utf16String::from_utf8(*navigation));
    else if (auto url = command.get_string("url"sv); url.has_value())
        m_hub->async_view_load(view_id, parse_url(*url), Web::Bindings::NavigationHistoryBehavior::Auto);
}

void Engine::fetch_search_suggestions(JsonObject const& command)
{
    auto request_id = command.get_u64("request"sv).value_or(0);
    auto is_private = command.get_bool("isPrivate"sv).value_or(false) ? WebView::IsPrivate::Yes : WebView::IsPrivate::No;
    m_hub->async_fetch_search_suggestions(
        MUST(String::from_utf8(text(command, "engine"sv))), MUST(String::from_utf8(text(command, "query"sv))), is_private,
        [request_id](auto reply) {
            JsonObject event;
            event.set("event"sv, "searchSuggestions"sv);
            event.set("request"sv, request_id);
            if (!reply.is_error() && !reply.value().had_network_error)
                event.set("body"sv, String::from_utf8_with_replacement_character(reply.value().body));
            JavaApplication::send(event);
        });
}

void Engine::execute(StringView name, JsonObject const& command)
{
    if (name == "openTab"sv)
        return open_tab(command);
    if (name == "answer"sv)
        return m_hub->answer(command.get_u64("id"sv).value_or(0), command);
    if (name == "position"sv)
        return m_hub->did_receive_watched_position(command.get_u64("watch"sv).value_or(0), command);
    if (name == "fetchSearchSuggestions"sv)
        return fetch_search_suggestions(command);
    if (name == "updateSettings"sv) {
        m_hub->async_update_settings(++m_last_settings_change_id, text(command, "changes"sv).to_byte_string());
        return;
    }
    if (name == "updateEnvironment"sv) {
        update_ui_info(command);
        m_hub->async_ui_info_changed(m_ui_info);
        return;
    }
    if (name == "forgetTab"sv) {
        m_histories_of_sleeping_tabs.remove(command.get_u64("tab"sv).value_or(0));
        return;
    }
    if (name == "setUserAgent"sv) {
        m_hub->async_set_user_agent_string(MUST(String::from_utf8(text(command, "userAgent"sv))));
        return;
    }
    if (name == "setScriptingEnabled"sv) {
        m_hub->async_set_scripting_enabled(command.get_bool("isEnabled"sv).value_or(true));
        return;
    }
    if (name == "setBlocksPopUps"sv) {
        m_hub->async_set_blocks_pop_ups(command.get_bool("blocks"sv).value_or(true));
        return;
    }
    if (name == "clearBrowsingData"sv) {
        m_hub->async_clear_browsing_data(
            command.get_bool("cachedFiles"sv).value_or(false),
            command.get_bool("siteData"sv).value_or(false),
            command.get_bool("downloadHistory"sv).value_or(false),
            command.get_i64("since"sv).value_or(0),
            texts(command, "keptSites"sv));
        return;
    }
    if (name == "clearDataOfHosts"sv) {
        m_hub->async_clear_data_of_hosts(texts(command, "hosts"sv));
        return;
    }
    if (name == "captureAuthorizationChanged"sv) {
        auto device = text(command, "device"sv) == "camera"sv ? WebView::CaptureDevice::Camera : WebView::CaptureDevice::Microphone;
        auto authorization = command.get_bool("granted"sv).value_or(false) ? WebView::CaptureAuthorization::Authorized : WebView::CaptureAuthorization::Denied;
        m_hub->async_capture_authorization_changed(device, authorization);
        return;
    }
    if (name == "endPrivateSession"sv) {
        m_hub->async_reset_private_browsing_session();
        return;
    }
    if (name == "timeZoneChanged"sv) {
        m_hub->async_system_time_zone_changed();
        return;
    }
    if (name == "mediaAction"sv) {
        auto action = static_cast<Web::Bindings::MediaSessionAction>(command.get_u32("action"sv).value_or(0));
        m_hub->async_media_session_action(action, command.get_double_with_precision_loss("seekOffset"sv), command.get_double_with_precision_loss("seekTime"sv), {});
        return;
    }
    if (name == "notificationShown"sv || name == "notificationFailed"sv || name == "notificationClicked"sv || name == "notificationClosed"sv) {
        auto id = command.get_u64("id"sv).value_or(0);
        if (name == "notificationShown"sv)
            m_hub->async_notification_shown(id);
        else if (name == "notificationFailed"sv)
            m_hub->async_notification_failed(id);
        else if (name == "notificationClicked"sv)
            m_hub->async_notification_clicked(id);
        else
            m_hub->async_notification_closed(id, command.get_bool("byUser"sv).value_or(false));
        return;
    }
    // The application told the Hub of its tabs by now, which the extensions ask for as soon as they run.
    if (name == "startExtensions"sv) {
        m_hub->async_ui_did_start();
        return;
    }
    if (name == "installExtension"sv) {
        m_hub->async_install_extension_from_file(text(command, "path"sv).to_byte_string());
        return;
    }
    if (name == "setExtensionEnabled"sv) {
        m_hub->async_set_installed_extension_enabled(MUST(String::from_utf8(text(command, "extension"sv))), command.get_bool("isEnabled"sv).value_or(false));
        return;
    }
    if (name == "setExtensionAllowedInPrivateTabs"sv) {
        m_hub->async_set_installed_extension_private_browsing_allowed(MUST(String::from_utf8(text(command, "extension"sv))), command.get_bool("isAllowed"sv).value_or(false));
        return;
    }
    if (name == "removeExtension"sv) {
        m_hub->async_remove_installed_extension(MUST(String::from_utf8(text(command, "extension"sv))));
        return;
    }
    if (name == "translationLanguagesChanged"sv) {
        m_hub->async_translator_languages_changed();
        return;
    }
    if (name == "reportTabs"sv)
        return report_tabs(command);
    if (name == "browserPageMessage"sv) {
        auto data = command.get("data"sv);
        m_hub->async_send_web_ui_message(command.get_u64("page"sv).value_or(0), MUST(String::from_utf8(text(command, "name"sv))), data.has_value() ? JsonValue { *data } : JsonValue {});
        return;
    }
    if (execute_for_download(name, command))
        return;

    auto view_id = command.get_u64("view"sv).value_or(0);
    auto* tab = find_tab(view_id);
    if (!tab)
        return;
    if (!execute_for_tab(name, *tab, command))
        warnln("The application sent an unknown command: {}", name);
}

// Tells extensions of the tabs, in their order.
void Engine::report_tabs(JsonObject const& command)
{
    WebView::WindowReport report;
    report.is_private = command.get_bool("isPrivate"sv).value_or(false);
    report.window_key = report.is_private ? HubConnection::private_window_key : HubConnection::window_key;
    report.is_focused = command.get_bool("isFocused"sv).value_or(false);
    report.is_closing = command.get_bool("isClosing"sv).value_or(false);
    report.state = WebView::WindowState::Maximized;
    report.current_index = command.get_u32("current"sv);
    if (auto views = command.get_array("views"sv); views.has_value()) {
        views->for_each([&](JsonValue const& view) {
            // NB: The Hub takes no report of a view that it does not have any more.
            auto view_id = view.get_u64();
            report.view_ids.append(view_id.has_value() && find_tab(*view_id) ? view_id : Optional<u64> {});
        });
    }
    m_hub->async_window_did_report(move(report));
}

bool Engine::execute_for_download(StringView name, JsonObject const& command)
{
    auto id = command.get_u64("id"sv).value_or(0);
    if (name == "cancelDownload"sv)
        m_hub->async_cancel_download(id);
    else if (name == "pauseDownload"sv)
        m_hub->async_pause_download(id);
    else if (name == "resumeDownload"sv)
        m_hub->async_resume_download(id);
    else if (name == "retryDownload"sv)
        m_hub->async_retry_download(id);
    else if (name == "removeDownload"sv)
        m_hub->async_remove_inactive_download(id);
    else
        return false;
    return true;
}

void Engine::release_backing_store(u64 page_id, i32 bitmap_id)
{
    if (m_hub)
        m_hub->async_release_backing_store(page_id, bitmap_id);
}

bool Engine::execute_for_tab(StringView name, Tab& tab, JsonObject const& command)
{
    auto view_id = tab.view_id();
    auto& hub = *m_hub;

    if (name == "load"sv) {
        hub.async_view_load(view_id, parse_url(text(command, "url"sv)), Web::Bindings::NavigationHistoryBehavior::Auto);
    } else if (name == "showTab"sv) {
        show_in_window(command.get_u32("window"sv).value_or(PageSurface::browser_window), tab);
        hub.async_active_view_changed(view_id);
    } else if (name == "hideTab"sv) {
        tab.set_shown(false);
        hub.async_view_set_has_system_focus(view_id, false);
        hub.async_view_set_system_visibility_state(view_id, Web::HTML::VisibilityState::Hidden);
        forget_shown_view(view_id);
    } else if (name == "pictureInPictureResized"sv) {
        auto size = viewport_size(command);
        auto pixel_ratio = device_pixel_ratio(command);
        hub.async_view_set_viewport(view_id, size, pixel_ratio);
        hub.async_view_set_display_metadata(view_id, {}, command.get_double_with_precision_loss("framesPerSecond"sv).value_or(60), {});
        hub.async_view_set_system_visibility_state(view_id, Web::HTML::VisibilityState::Visible);
        hub.async_pip_did_resize(view_id, { static_cast<int>(size.width().value() / pixel_ratio), static_cast<int>(size.height().value() / pixel_ratio) });
        tab.set_shown(true);
    } else if (name == "pictureInPictureClosed"sv) {
        // The user closed the window, or went back to the page, where the video goes on.
        tab.set_shown(false);
        hub.async_pip_did_close(view_id, command.get_bool("keepsPlaying"sv).value_or(false));
    } else if (name == "clickExtension"sv) {
        auto kind = command.get_u32("kind"sv).value_or(0) == to_underlying(WebView::ExtensionButton::PageAction) ? WebView::ExtensionButton::PageAction : WebView::ExtensionButton::Action;
        hub.async_extension_action_clicked(view_id, MUST(String::from_utf8(text(command, "extension"sv))), kind, 0, 0);
    } else if (name == "openExtensionOptions"sv) {
        hub.async_open_extension_options_page(view_id, MUST(String::from_utf8(text(command, "extension"sv))));
    } else if (name == "closeExtensionPopup"sv) {
        hub.async_extension_popup_dismissed(view_id);
    } else if (name == "putTabToSleep"sv) {
        // Its history, with how far its pages were scrolled, waits here until the user comes back to it.
        if (auto history = hub.view_session_history_snapshot(view_id); history.has_value())
            m_histories_of_sleeping_tabs.set(command.get_u64("tab"sv).value_or(0), history.release_value());
        forget_shown_view(view_id);
        hub.async_destroy_view(view_id);
        m_hub->remove_tab(view_id);
    } else if (name == "closeTab"sv) {
        forget_shown_view(view_id);
        hub.async_destroy_view(view_id);
        m_hub->remove_tab(view_id);
    } else if (name == "setViewport"sv) {
        hub.async_view_set_viewport(view_id, viewport_size(command), device_pixel_ratio(command));
    } else if (name == "setTheme"sv) {
        auto is_dark = command.get_bool("prefersDark"sv).value_or(false);
        hub.async_view_set_system_theme(view_id, is_dark ? m_dark_theme : m_light_theme);
        hub.async_view_set_page_background_color_to_system_canvas(view_id, is_dark);
        hub.async_view_update_interface_color_scheme(view_id);
    } else if (name == "setFrameRate"sv) {
        hub.async_view_set_display_metadata(view_id, {}, command.get_double_with_precision_loss("framesPerSecond"sv).value_or(60), {});
    } else if (name == "moveSelectionHandle"sv) {
        auto which = text(command, "handle"sv);
        auto handle = which == "start"sv ? Web::SelectionHandle::Start : (which == "end"sv ? Web::SelectionHandle::End : Web::SelectionHandle::Moving);
        hub.async_view_move_selection_handle(view_id, handle, { command.get_i32("x"sv).value_or(0), command.get_i32("y"sv).value_or(0) });
    } else if (name == "requestSelection"sv) {
        hub.async_view_report_input_method_state(view_id);
    } else if (name == "goBack"sv) {
        hub.async_view_traverse_the_history_by_delta(view_id, -1);
    } else if (name == "goForward"sv) {
        hub.async_view_traverse_the_history_by_delta(view_id, 1);
    } else if (name == "reload"sv) {
        hub.async_view_reload(view_id, command.get_bool("bypassCache"sv).value_or(false) ? WebView::BypassCache::Yes : WebView::BypassCache::No);
    } else if (name == "stop"sv) {
        hub.async_view_stop_loading(view_id);
    } else if (name == "zoomIn"sv) {
        hub.async_view_zoom_in(view_id);
    } else if (name == "zoomOut"sv) {
        hub.async_view_zoom_out(view_id);
    } else if (name == "resetZoom"sv) {
        hub.async_view_reset_zoom(view_id);
    } else if (name == "find"sv) {
        hub.async_view_find_in_page(view_id, Utf16String::from_utf8(text(command, "query"sv)), command.get_bool("matchesCase"sv).value_or(false) ? CaseSensitivity::CaseSensitive : CaseSensitivity::CaseInsensitive);
    } else if (name == "findNext"sv) {
        hub.async_view_find_in_page_next_match(view_id);
    } else if (name == "findPrevious"sv) {
        hub.async_view_find_in_page_previous_match(view_id);
    } else if (name == "findEnd"sv) {
        hub.async_view_find_in_page_end(view_id);
    } else if (name == "copy"sv) {
        hub.async_view_copy_selection(view_id);
    } else if (name == "cut"sv) {
        hub.async_view_cut_selection(view_id);
    } else if (name == "paste"sv) {
        hub.async_view_paste(view_id, Web::Clipboard::PasteMode::AllMimeTypes);
    } else if (name == "selectAll"sv) {
        hub.async_view_select_all(view_id);
    } else if (name == "undo"sv) {
        hub.async_view_undo(view_id);
    } else if (name == "redo"sv) {
        hub.async_view_redo(view_id);
    } else if (name == "viewSource"sv) {
        hub.async_view_get_source(view_id);
    } else if (name == "toggleMute"sv) {
        hub.async_view_toggle_page_mute_state(view_id);
    } else if (name == "key"sv) {
        tab.key(command);
    } else if (name == "compose"sv) {
        hub.async_view_set_marked_text_from_input_method(view_id, Utf16String::from_utf8(text(command, "text"sv)));
    } else if (name == "commit"sv) {
        hub.async_view_commit_text_from_input_method(view_id, Utf16String::from_utf8(text(command, "text"sv)), command.get_i32("replacementStart"sv).value_or(0), command.get_i32("replacementLength"sv).value_or(0));
    } else if (name == "secondaryClick"sv) {
        tab.secondary_click({ static_cast<float>(command.get_double_with_precision_loss("x"sv).value_or(0)), static_cast<float>(command.get_double_with_precision_loss("y"sv).value_or(0)) });
    } else if (name == "selectText"sv) {
        auto action = command.get_i32("action"sv).value_or(0);
        if (action >= to_underlying(Tab::TouchAction::Down) && action <= to_underlying(Tab::TouchAction::Cancel))
            tab.select_text(static_cast<Tab::TouchAction>(action), { static_cast<float>(command.get_double_with_precision_loss("x"sv).value_or(0)), static_cast<float>(command.get_double_with_precision_loss("y"sv).value_or(0)) });
    } else if (name == "menuNavigation"sv) {
        auto target = text(command, "target"sv) == "resource"sv ? WebView::ContextMenuNavigationTarget::Resource : WebView::ContextMenuNavigationTarget::Link;
        auto action_name = text(command, "action"sv);
        auto action = WebView::ContextMenuNavigationAction::Open;
        if (action_name == "openInNewTab"sv)
            action = WebView::ContextMenuNavigationAction::OpenInNewTab;
        else if (action_name == "openInPrivateTab"sv)
            action = WebView::ContextMenuNavigationAction::OpenInPrivateWindow;
        else if (action_name == "download"sv)
            action = WebView::ContextMenuNavigationAction::Download;
        hub.async_view_do_context_menu_navigation_action(view_id, command.get_u64("menu"sv).value_or(0), target, action);
    } else if (name == "menuMedia"sv) {
        hub.async_view_do_context_menu_media_action(view_id, static_cast<Web::MediaContextMenuAction>(command.get_u32("action"sv).value_or(0)));
    } else if (name == "copyImage"sv) {
        hub.async_view_copy_context_menu_image(view_id);
    } else if (name == "setPermission"sv) {
        auto permission = Web::Permissions::permission_name_from_string(text(command, "permission"sv));
        auto origin_url = URL::Parser::basic_parse(text(command, "origin"sv));
        if (!permission.has_value() || !origin_url.has_value())
            return true;
        Optional<WebView::PermissionDecision> decision;
        if (auto value = command.get_u32("decision"sv); value.has_value() && *value <= to_underlying(WebView::PermissionDecision::Block))
            decision = static_cast<WebView::PermissionDecision>(*value);
        hub.async_view_set_site_permission(view_id, origin_url->origin(), *permission, decision);
    } else if (name == "resetPermissions"sv) {
        if (auto origin_url = URL::Parser::basic_parse(text(command, "origin"sv)); origin_url.has_value())
            hub.async_view_reset_site_permissions(view_id, origin_url->origin());
    } else if (name == "setFullscreen"sv) {
        auto is_fullscreen = command.get_bool("isFullscreen"sv).value_or(false);
        hub.async_view_set_is_fullscreen(view_id, is_fullscreen ? Web::ViewportIsFullscreen::Yes : Web::ViewportIsFullscreen::No);
    } else if (name == "exitFullscreen"sv) {
        hub.async_view_exit_fullscreen(view_id);
    } else if (name == "updateColorPicker"sv) {
        Optional<Color> color;
        if (auto value = command.get_i32("color"sv); value.has_value())
            color = Color::from_bgra(static_cast<u32>(*value));
        auto state = command.get_bool("isClosed"sv).value_or(false) ? Web::HTML::ColorPickerUpdateState::Closed : Web::HTML::ColorPickerUpdateState::Update;
        hub.async_view_color_picker_update(view_id, command.get_u64("picker"sv).value_or(0), color, state);
    } else if (name == "requestAccessibilityTree"sv) {
        hub.async_view_request_accessibility_tree(view_id);
    } else if (name == "performAccessibilityAction"sv) {
        hub.async_view_perform_accessibility_action(view_id, command.get_i64("node"sv).value_or(0), MUST(String::from_utf8(text(command, "action"sv))), {});
    } else if (name == "takeSnapshot"sv) {
        auto path = text(command, "path"sv);
        JsonObject event;
        event.set("event"sv, "snapshotTaken"sv);
        event.set("view"sv, view_id);
        tab.write_snapshot(path.to_byte_string(), [event = move(event), path](ErrorOr<void> result) mutable {
            if (result.is_error())
                warnln("Could not take a picture of a tab: {}", result.error());
            else
                event.set("path"sv, MUST(String::from_utf8(path)));
            JavaApplication::send(event);
        });
    } else if (name == "writePicture"sv || name == "writeSource"sv) {
        auto path = text(command, "path"sv).to_byte_string();
        auto did_write = [view_id, path, is_picture = name == "writePicture"sv](auto reply) {
            JsonObject event;
            event.set("event"sv, is_picture ? "pictureWritten"sv : "sourceWritten"sv);
            event.set("view"sv, view_id);
            event.set("path"sv, MUST(String::from_utf8(path.view())));
            event.set("isComplete"sv, !reply.is_error() && reply.value());
            JavaApplication::send(event);
        };
        if (name == "writePicture"sv)
            hub.async_view_write_picture_of_page(view_id, path, move(did_write));
        else
            hub.async_view_write_source_of_page(view_id, path, move(did_write));
    } else if (name == "translate"sv) {
        hub.async_view_translate_to(view_id, MUST(String::from_utf8(text(command, "language"sv))));
    } else if (name == "showOriginal"sv) {
        hub.async_view_show_original(view_id);
    } else if (name == "fillInFields"sv) {
        auto origin_url = URL::Parser::basic_parse(text(command, "origin"sv));
        if (!origin_url.has_value())
            return true;
        auto names = utf16_strings(command, "fields"sv);
        auto values = utf16_strings(command, "values"sv);
        if (names.size() == values.size())
            hub.fill_in_fields(view_id, origin_url->origin(), move(names), move(values));
    } else if (name == "findManifest"sv) {
        hub.async_view_request_address_of_manifest(view_id, [view_id](auto reply) {
            JsonObject event;
            event.set("event"sv, "manifestFound"sv);
            event.set("view"sv, view_id);
            if (!reply.is_error() && reply.value().has_value())
                event.set("url"sv, reply.value()->serialize());
            JavaApplication::send(event);
        });
    } else {
        return false;
    }
    return true;
}

}
