// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.privacy

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Tells whether a code is the one that the user chose.
 *
 * A code of a few digits is guessed at once by whoever has something to check it against. So the browser keeps only what the secure
 * hardware of the device makes of it, with a key that never leaves there. Without the device, there is nothing to guess with.
 */
class PinVault(private val key: () -> SecretKey = ::keyOfDevice, private val random: SecureRandom = SecureRandom()) {
    /** What to keep of a code. */
    fun seal(pin: String): String {
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        return encode(salt) + SEPARATOR + encode(mark(pin, salt))
    }

    fun matches(pin: String, sealed: String): Boolean = try {
        val (salt, mark) = sealed.split(SEPARATOR).map { Base64.decode(it, Base64.NO_WRAP) }
        // This takes the same time for every code, so that nothing can be learned from it.
        MessageDigest.isEqual(mark(pin, salt), mark)
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: IndexOutOfBoundsException) {
        false
    }

    private fun mark(pin: String, salt: ByteArray): ByteArray = Mac.getInstance(ALGORITHM).run {
        init(key())
        update(salt)
        doFinal(pin.encodeToByteArray())
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    companion object {
        private const val STORE = "AndroidKeyStore"
        private const val ALIAS = "private-lock"
        private const val ALGORITHM = "HmacSHA256"
        private const val SALT_SIZE = 16
        private const val SEPARATOR = '.'

        val LENGTHS = 4..8

        private fun keyOfDevice(): SecretKey {
            val store = KeyStore.getInstance(STORE).apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            val parameters = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build()
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, STORE).apply { init(parameters) }.generateKey()
        }
    }
}
