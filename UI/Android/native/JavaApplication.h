/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/JsonObject.h>
#include <AK/StringView.h>
#include <AK/Types.h>

#include <jni.h>

namespace AndroidUI {

// The application on the other side of JNI. What the engine has to say goes to one method of it as a JSON object, apart
// from what happens many times a second.
//
// NB: Everything here runs on the thread of the engine. The application hands over to its own threads what it needs to.
class JavaApplication {
public:
    static jint load(JavaVM*);

    // Lets the current thread call Java for as long as the thread lives.
    static void attach_current_thread(char const* name);

    static void send(JsonObject const& event);
    // What the page answers to a touch.
    enum class TouchAnswer {
        // The page took note of it, and has a say in those that follow.
        Handled = 0,
        // The page keeps what the finger does for itself.
        Canceled = 1,
        // Nothing on the page has a say in what the finger does from then on.
        LeftToApplication = 2,
    };
    static void did_finish_handling_touch(u64 view_id, int action, TouchAnswer);
    static void did_show_frame(u64 view_id);
};

ByteString byte_string_from_java(JNIEnv*, jstring);

}
