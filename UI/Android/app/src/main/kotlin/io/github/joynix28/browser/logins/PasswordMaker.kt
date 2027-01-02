// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import java.security.SecureRandom
import java.util.Random

/** Makes passwords that nobody can guess. */
object PasswordMaker {
    /** NB: Characters that look like others are left out, as some passwords have to be typed on another device. */
    private val groups = listOf("abcdefghijkmnpqrstuvwxyz", "ABCDEFGHJKLMNPQRSTUVWXYZ", "23456789", "-_.!*+")
    private val all = groups.joinToString("")

    const val USUAL_LENGTH = 20

    fun make(length: Int = USUAL_LENGTH, random: Random = SecureRandom()): String {
        require(length >= groups.size)
        fun pick(characters: String) = characters[random.nextInt(characters.length)]
        // Most sites ask for one of each.
        val characters = groups.map(::pick) + List(length - groups.size) { pick(all) }
        return characters.shuffled(random).joinToString("")
    }
}
