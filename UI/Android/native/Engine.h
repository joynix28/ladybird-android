/*
 * Copyright (c) 2027-present, joynix28.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/ByteString.h>
#include <AK/Error.h>
#include <AK/Function.h>
#include <AK/HashMap.h>
#include <AK/JsonObject.h>
#include <AK/NeverDestroyed.h>
#include <AK/Noncopyable.h>
#include <AK/RefPtr.h>
#include <LibCore/AnonymousBuffer.h>
#include <LibCore/EventLoop.h>
#include <LibWebView/SessionHistory.h>
#include <UI/Android/native/HubConnection.h>

namespace AndroidUI {

// Runs the Hub and carries out what the application asks of it, on a thread of its own. The application's own threads
// only ever add to what that thread has to do.
class Engine {
    AK_MAKE_NONCOPYABLE(Engine);
    AK_MAKE_NONMOVABLE(Engine);

public:
    static Engine& the();

    // Starts the engine, once in the life of the process. The application hears of how it went in an event.
    void start(ByteString configuration_json);

    // Runs the function on the thread of the engine, or drops it if the engine has not started.
    void post(Function<void()>);

    // --- Only for the thread of the engine

    void execute(StringView command_json);
    Tab* find_tab(u64 view_id);
    Tab* picture_in_picture() { return m_hub ? m_hub->picture_in_picture() : nullptr; }
    Tab* tab_shown_in(u32 window);
    void show_in_window(u32 window, Tab&);
    void forget_shown_view(u64 view_id);
    void release_backing_store(u64 page_id, i32 bitmap_id);

private:
    friend class AK::NeverDestroyed<Engine>;

    Engine() = default;

    ErrorOr<void> run();
    ErrorOr<Hub::InitialState> start_hub();
    ErrorOr<void> launch();
    void end_hub();
    void restart(JsonObject const&);

    void execute(StringView name, JsonObject const& command);
    bool execute_for_tab(StringView name, Tab&, JsonObject const& command);
    bool execute_for_download(StringView name, JsonObject const& command);
    void open_tab(JsonObject const& command);
    void update_ui_info(JsonObject const& configuration);
    void fetch_search_suggestions(JsonObject const& command);
    void report_tabs(JsonObject const& command);

    RefPtr<Core::WeakEventLoopReference> m_event_loop;
    Mutex m_event_loop_mutex;

    JsonObject m_configuration;
    Optional<pid_t> m_hub_pid;
    RefPtr<HubConnection> m_hub;
    // The pages that tabs without a view had, by the IDs that the application knows the tabs by.
    HashMap<u64, WebView::SessionHistorySnapshot> m_histories_of_sleeping_tabs;
    Hub::UIInfo m_ui_info;
    Core::AnonymousBuffer m_light_theme;
    Core::AnonymousBuffer m_dark_theme;
    // The view that each window shows, by the number of the window.
    HashMap<u32, u64> m_shown_view_ids;
    u64 m_last_settings_change_id { 0 };
};

}
