/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/Assertions.h>
#include <AK/ByteString.h>
#include <AK/Utf16String.h>
#include <UI/Android/native/JavaApplication.h>

namespace AndroidUI {

static JavaVM* s_java;
static jclass s_engine_class;
static jmethodID s_on_event;
static jmethodID s_on_touch_handled;
static jmethodID s_on_frame_shown;

// The environment of the current thread, which has to be attached.
static JNIEnv* environment()
{
    JNIEnv* environment = nullptr;
    auto status = s_java->GetEnv(reinterpret_cast<void**>(&environment), JNI_VERSION_1_6);
    VERIFY(status == JNI_OK);
    return environment;
}

// An exception that the application lets out of a callback would end the process at some later, unrelated call.
static void report_exception(JNIEnv* environment)
{
    if (!environment->ExceptionCheck())
        return;
    environment->ExceptionDescribe();
    environment->ExceptionClear();
}

jint JavaApplication::load(JavaVM* java)
{
    s_java = java;
    auto* environment = AndroidUI::environment();

    // NB: Only the thread that loads the library finds the classes of the application, so this keeps the class.
    auto* engine_class = environment->FindClass("io/github/joynix28/browser/engine/NativeEngine");
    if (!engine_class)
        return JNI_ERR;
    s_engine_class = static_cast<jclass>(environment->NewGlobalRef(engine_class));
    environment->DeleteLocalRef(engine_class);

    s_on_event = environment->GetStaticMethodID(s_engine_class, "onEvent", "(Ljava/lang/String;)V");
    s_on_touch_handled = environment->GetStaticMethodID(s_engine_class, "onTouchHandled", "(JIZ)V");
    s_on_frame_shown = environment->GetStaticMethodID(s_engine_class, "onFrameShown", "(J)V");
    if (!s_on_event || !s_on_touch_handled || !s_on_frame_shown)
        return JNI_ERR;
    return JNI_VERSION_1_6;
}

void JavaApplication::attach_current_thread(char const* name)
{
    JNIEnv* environment = nullptr;
    JavaVMAttachArgs arguments { .version = JNI_VERSION_1_6, .name = name, .group = nullptr };
    // NB: A daemon thread does not keep the process from ending.
    auto status = s_java->AttachCurrentThreadAsDaemon(&environment, &arguments);
    VERIFY(status == JNI_OK);
}

void JavaApplication::send(JsonObject const& event)
{
    auto* environment = AndroidUI::environment();
    // NB: NewStringUTF() takes another encoding than UTF-8, which differs for emoji and for null characters.
    auto text = Utf16String::from_utf8(event.serialized());
    Utf16View view { text };
    Vector<jchar> code_units;
    code_units.ensure_capacity(view.length_in_code_units());
    for (size_t i = 0; i < view.length_in_code_units(); ++i)
        code_units.unchecked_append(view.code_unit_at(i));
    auto* java_text = environment->NewString(code_units.data(), static_cast<jsize>(code_units.size()));
    if (java_text) {
        environment->CallStaticVoidMethod(s_engine_class, s_on_event, java_text);
        environment->DeleteLocalRef(java_text);
    }
    report_exception(environment);
}

void JavaApplication::did_finish_handling_touch(u64 view_id, int action, bool canceled_by_page)
{
    auto* environment = AndroidUI::environment();
    environment->CallStaticVoidMethod(s_engine_class, s_on_touch_handled, static_cast<jlong>(view_id), static_cast<jint>(action), static_cast<jboolean>(canceled_by_page));
    report_exception(environment);
}

void JavaApplication::did_show_frame(u64 view_id)
{
    auto* environment = AndroidUI::environment();
    environment->CallStaticVoidMethod(s_engine_class, s_on_frame_shown, static_cast<jlong>(view_id));
    report_exception(environment);
}

ByteString byte_string_from_java(JNIEnv* environment, jstring text)
{
    if (!text)
        return {};
    auto length = environment->GetStringLength(text);
    Vector<char16_t> code_units;
    code_units.resize(length);
    environment->GetStringRegion(text, 0, length, reinterpret_cast<jchar*>(code_units.data()));
    return MUST(Utf16View { code_units.data(), code_units.size() }.to_byte_string());
}

}
