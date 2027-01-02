// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * What the key systems call the sites. A key system shows each name another certificate of the device, so that sites cannot
 * tell that they see the same one. The names of private tabs are only good until the application ends.
 */
internal class SiteNames(private val file: File) {
    private val random = SecureRandom()
    private val secret: ByteArray by lazy { read() ?: newSecret().also(::write) }
    private val secretOfPrivateTabs: ByteArray by lazy(::newSecret)

    fun nameOf(origin: String, isPrivate: Boolean): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(if (isPrivate) secretOfPrivateTabs else secret)
        return digest.digest(origin.encodeToByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun newSecret() = ByteArray(SECRET_SIZE).also(random::nextBytes)

    private fun read(): ByteArray? = try {
        file.readBytes().takeIf { it.size == SECRET_SIZE }
    } catch (_: IOException) {
        null
    }

    private fun write(secret: ByteArray) {
        try {
            file.writeBytes(secret)
        } catch (_: IOException) {
            // The names are others the next time, for which the device gets another certificate.
        }
    }

    private companion object {
        const val SECRET_SIZE = 32
    }
}
