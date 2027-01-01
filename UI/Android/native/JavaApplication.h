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
    static void did_finish_handling_touch(u64 view_id, int action, bool canceled_by_page);
    static void did_show_frame(u64 view_id);
};

ByteString byte_string_from_java(JNIEnv*, jstring);

}
