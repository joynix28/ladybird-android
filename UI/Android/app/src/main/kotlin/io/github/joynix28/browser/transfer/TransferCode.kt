// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.transfer

import java.security.SecureRandom

/**
 * What opens a file that goes to another device. It is read from the screen or typed there, and never goes along with the file.
 *
 * NB: 80 random bits are out of reach for whoever has the file, more so as each try takes [SealedFile.ROUNDS] rounds.
 */
@JvmInline
value class TransferCode private constructor(val characters: String) {
    /** As it is easy to read and to type. */
    override fun toString(): String = characters.chunked(GROUP).joinToString("-")

    companion object {
        /** NB: None of them looks like another one. */
        private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        private const val LENGTH = 16
        private const val GROUP = 4
        private val lookalikes = mapOf('O' to '0', 'I' to '1', 'L' to '1', 'U' to 'V')

        fun make(random: SecureRandom = SecureRandom()): TransferCode =
            TransferCode(String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] }))

        /** The code in what the user typed or read, or null if it is none yet. */
        fun of(text: String): TransferCode? {
            val characters = text.uppercase().map { lookalikes[it] ?: it }.filter { it in ALPHABET }.joinToString("")
            return if (characters.length == LENGTH) TransferCode(characters) else null
        }
    }
}
