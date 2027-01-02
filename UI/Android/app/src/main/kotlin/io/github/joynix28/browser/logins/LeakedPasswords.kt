// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import io.github.joynix28.browser.web.readSecurely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Finds out which passwords were in a leak, from the collection of Have I Been Pwned.
 *
 * The service gets the first 5 of the 40 digits of the SHA-1 of a password, and answers with all that begin like that, which are
 * hundreds. So it does not learn which password it was asked about, nor whether that one is there.
 *
 * https://haveibeenpwned.com/API/v3#SearchingPwnedPasswordsByRange
 */
class LeakedPasswords(private val read: (url: String, maximumSize: Int) -> ByteArray = ::readPadded) {
    /** @throws IOException if the service does not answer. */
    suspend fun among(passwords: Set<String>): Set<String> = withContext(Dispatchers.IO) {
        val turns = Semaphore(REQUESTS_AT_ONCE)
        coroutineScope {
            passwords.groupBy { digestOf(it).take(PREFIX_LENGTH) }.map { (prefix, group) ->
                async {
                    turns.withPermit {
                        val leaked = suffixesIn(read("https://api.pwnedpasswords.com/range/$prefix", MAXIMUM_ANSWER_SIZE).decodeToString())
                        group.filter { digestOf(it).drop(PREFIX_LENGTH) in leaked }
                    }
                }
            }.awaitAll().flatten().toSet()
        }
    }

    internal companion object {
        private const val PREFIX_LENGTH = 5
        private const val REQUESTS_AT_ONCE = 4
        private const val MAXIMUM_ANSWER_SIZE = 1024 * 1024

        /** NB: With padding, all answers are about as long, so that who listens on the network learns nothing from their size. */
        private fun readPadded(url: String, maximumSize: Int) = readSecurely(url, maximumSize, mapOf("Add-Padding" to "true"))

        private fun digestOf(password: String): String =
            MessageDigest.getInstance("SHA-1").digest(password.encodeToByteArray()).joinToString("") { "%02X".format(it) }

        /** The lines of an answer are the rest of a digest and how often it was found. Those that are padding were never found. */
        private fun suffixesIn(answer: String): Set<String> = answer.lineSequence().mapNotNull { line ->
            val (suffix, count) = line.trim().split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            suffix.uppercase().takeIf { (count.toLongOrNull() ?: 0) > 0 }
        }.toSet()
    }
}
