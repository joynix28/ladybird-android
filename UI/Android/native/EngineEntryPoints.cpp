/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

// What io.github.joynix28.browser.engine.NativeEngine calls. Each of these hands over to the thread of the engine at
// once, as the thread that shows the application must not wait.

#include <UI/Android/native/Engine.h>
#include <UI/Android/native/JavaApplication.h>
#include <UI/Android/native/PageSurface.h>

#include <android/native_window_jni.h>
#include <jni.h>

using AndroidUI::Engine;
using AndroidUI::PageSurface;
using AndroidUI::Tab;

// NativeEngine.kt declares these, so there is no header that does.
#pragma clang diagnostic ignored "-Wmissing-prototypes"
#define ENTRY_POINT(name) extern "C" JNIEXPORT void JNICALL Java_io_github_joynix28_browser_engine_NativeEngine_##name

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* java, void*)
{
    return AndroidUI::JavaApplication::load(java);
}

ENTRY_POINT(start)(JNIEnv* environment, jclass, jstring configuration)
{
    Engine::the().start(AndroidUI::byte_string_from_java(environment, configuration));
}

ENTRY_POINT(send)(JNIEnv* environment, jclass, jstring command)
{
    Engine::the().post([command = AndroidUI::byte_string_from_java(environment, command)] {
        Engine::the().execute(command);
    });
}

// NB: The system destroys a surface once this returns for it, so this does not leave it to the thread of the engine.
ENTRY_POINT(setSurface)(JNIEnv* environment, jclass, jint window, jobject surface)
{
    PageSurface::of_window(static_cast<u32>(window)).set_window(surface ? ANativeWindow_fromSurface(environment, surface) : nullptr);
    if (!surface)
        return;
    Engine::the().post([window = static_cast<u32>(window)] {
        if (auto* tab = Engine::the().tab_shown_in(window))
            tab->show_current_frame();
    });
}

ENTRY_POINT(setPictureInPictureSurface)(JNIEnv* environment, jclass, jobject surface)
{
    PageSurface::of_picture_in_picture().set_window(surface ? ANativeWindow_fromSurface(environment, surface) : nullptr);
    if (!surface)
        return;
    Engine::the().post([] {
        if (auto* view = Engine::the().picture_in_picture())
            view->show_current_frame();
    });
}

ENTRY_POINT(touch)(JNIEnv*, jclass, jlong view_id, jint action, jint pointer_id, jfloat x, jfloat y, jfloat pressure, jfloat width, jfloat height)
{
    if (action < 0 || action > to_underlying(Tab::TouchAction::Cancel))
        return;
    Engine::the().post([=] {
        if (auto* tab = Engine::the().find_tab(static_cast<u64>(view_id)))
            tab->touch(static_cast<Tab::TouchAction>(action), pointer_id, { x, y }, pressure, { width, height });
    });
}

// The phases are those of Web::ScrollGesturePhase.
ENTRY_POINT(scroll)(JNIEnv*, jclass, jlong view_id, jfloat x, jfloat y, jfloat delta_x, jfloat delta_y, jint phase)
{
    if (phase < 0 || phase > 3)
        return;
    Engine::the().post([=] {
        if (auto* tab = Engine::the().find_tab(static_cast<u64>(view_id)))
            tab->scroll({ x, y }, { delta_x, delta_y }, static_cast<Web::ScrollGesturePhase>(phase));
    });
}

ENTRY_POINT(pinch)(JNIEnv*, jclass, jlong view_id, jfloat x, jfloat y, jdouble scale_delta, jboolean continues_gesture)
{
    Engine::the().post([=] {
        if (auto* tab = Engine::the().find_tab(static_cast<u64>(view_id)))
            tab->pinch({ x, y }, scale_delta, continues_gesture);
    });
}
