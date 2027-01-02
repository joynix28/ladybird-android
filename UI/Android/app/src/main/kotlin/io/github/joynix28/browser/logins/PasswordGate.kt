// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Keeps the passwords out of sight until the system verified the user, and again as soon as the user is done with them. */
class PasswordGate(private val scope: CoroutineScope, private val now: () -> Long = SystemClock::elapsedRealtime) {
    private val mutableIsOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = mutableIsOpen.asStateFlow()

    /** How many screens with passwords there are, which is more than one while one takes the place of another. */
    private var screens = 0
    private var shutting: Job? = null

    /** Until when the gate waits for the user, who picks a file in another application, or 0. */
    private var expectedUntil = 0L

    fun open() {
        mutableIsOpen.value = true
    }

    fun enter() {
        ++screens
        shutting?.cancel()
    }

    fun leave() {
        if (--screens > 0) return
        shutting = scope.launch {
            delay(TIME_BETWEEN_SCREENS)
            mutableIsOpen.value = false
        }
    }

    /** The browser sends the user to another application, from which the user comes back with a file. */
    fun expectReturn() {
        expectedUntil = now() + TIME_TO_PICK.inWholeMilliseconds
    }

    fun handleBackground() {
        if (now() >= expectedUntil) mutableIsOpen.value = false
    }

    fun handleForeground() {
        if (expectedUntil != 0L && now() >= expectedUntil) mutableIsOpen.value = false
        expectedUntil = 0
    }

    private companion object {
        val TIME_BETWEEN_SCREENS = 1.seconds
        val TIME_TO_PICK = 3.minutes
    }
}
