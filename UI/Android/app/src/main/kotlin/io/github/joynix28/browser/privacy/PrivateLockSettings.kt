// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.privacy

import kotlinx.serialization.Serializable

/** What opens private tabs again once they are locked. */
enum class LockKind {
    None,

    /** A fingerprint, a face, or the code of the phone. */
    Phone,

    /** A code that is only for the browser. */
    Pin,
}

/** How long private tabs stay open after the user leaves the browser. */
enum class LockDelay(val milliseconds: Long?) {
    AtOnce(0),
    OneMinute(60_000),
    FiveMinutes(5 * 60_000),

    /** Until the screen of the phone goes off. */
    ScreenOff(null),
}

@Serializable
data class PrivateLockSettings(
    val kind: LockKind = LockKind.None,
    val delay: LockDelay = LockDelay.AtOnce,
    /** Whether a fingerprint or a face does instead of the code of the browser. */
    val takesFingerprint: Boolean = true,
    /** Whether the private tabs close after too many wrong codes. */
    val closesAfterWrongPins: Boolean = false,
    /** Whether the digits are in another order each time, so that nobody can tell them from where the finger goes. */
    val shufflesKeys: Boolean = false,
)
