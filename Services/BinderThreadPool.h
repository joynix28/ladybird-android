/*
 * Copyright (c) 2026-present, the Ladybird developers and kleops9.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Format.h>

#include <dlfcn.h>

// The camera and the audio of Android answer over Binder, on threads that serve it. Applications have such threads, but
// our helper processes are not started like one, so nothing would ever hear the answers.
inline void start_binder_thread_pool()
{
    static bool const did_start = [] {
        auto* library = dlopen("libbinder_ndk.so", RTLD_NOW | RTLD_LOCAL);
        if (!library) {
            warnln("Could not load libbinder_ndk.so: {}", dlerror());
            return false;
        }
        // NB: The NDK does not declare this one, as applications have no use for it.
        auto start = reinterpret_cast<void (*)()>(dlsym(library, "ABinderProcess_startThreadPool"));
        if (start)
            start();
        return start != nullptr;
    }();
    (void)did_start;
}
