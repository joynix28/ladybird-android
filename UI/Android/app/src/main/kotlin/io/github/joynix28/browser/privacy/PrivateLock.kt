// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.privacy

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps private tabs out of sight until the user proves to be the user.
 *
 * @param settings what the user chose.
 * @param pin what is kept of the code, see [PinVault].
 */
class PrivateLock(
    private val settings: () -> PrivateLockSettings,
    private val pin: () -> String?,
    private val vault: PinVault = PinVault(),
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _wrongPins = MutableStateFlow(0)
    val wrongPins: StateFlow<Int> = _wrongPins.asStateFlow()

    private var leftAt: Long? = null
    private var nextTry = 0L

    /** How long the user has to wait for the next try, in milliseconds. */
    val timeToNextTry: Long get() = (nextTry - now()).coerceAtLeast(0)

    /** The browser went out of sight. */
    fun leave() {
        leftAt = now()
        if (settings().kind != LockKind.None && settings().delay == LockDelay.AtOnce) lock()
    }

    /** The browser is back. */
    fun comeBack() {
        val left = leftAt ?: return
        leftAt = null
        val delay = settings().delay.milliseconds ?: return
        if (now() - left >= delay) lock()
    }

    fun screenWentOff() = lock()

    fun lock() {
        if (settings().kind != LockKind.None) _isLocked.value = true
    }

    fun unlock() {
        // NB: The system can ask for the code of the phone in a window of its own, from which the browser comes back only now.
        leftAt = null
        _isLocked.value = false
        _wrongPins.value = 0
        nextTry = 0
    }

    sealed interface Outcome {
        data object Open : Outcome

        data object Wrong : Outcome

        /** There were as many wrong codes as the user wants to allow. */
        data object GiveUp : Outcome
    }

    /** Opens the private tabs if the code is right. After a few wrong ones, each next try takes longer. */
    fun tryPin(text: String): Outcome {
        if (timeToNextTry > 0) return Outcome.Wrong
        if (pin()?.let { vault.matches(text, it) } == true) {
            unlock()
            return Outcome.Open
        }
        _wrongPins.value += 1
        val wrong = _wrongPins.value
        if (wrong >= TRIES_WITHOUT_WAITING) {
            nextTry = now() + (FIRST_WAIT shl (wrong - TRIES_WITHOUT_WAITING).coerceAtMost(MAXIMUM_DOUBLINGS))
        }
        return if (wrong >= MAXIMUM_WRONG_PINS && settings().closesAfterWrongPins) Outcome.GiveUp else Outcome.Wrong
    }

    companion object {
        const val MAXIMUM_WRONG_PINS = 5
        private const val TRIES_WITHOUT_WAITING = 3
        private const val FIRST_WAIT = 5_000L
        private const val MAXIMUM_DOUBLINGS = 6
    }
}
