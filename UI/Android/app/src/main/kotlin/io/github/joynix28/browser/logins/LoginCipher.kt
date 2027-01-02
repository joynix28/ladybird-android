// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts what the browser keeps for the user, with a key that never leaves the secure hardware of the device.
 *
 * NB: The key does not ask for the user: it would be gone along with the screen lock, and all passwords with it. The browser
 *     itself asks before it shows or fills in a password. The key of the passkeys is another one, see PasskeySecret.
 */
class LoginCipher(private val key: () -> SecretKey = ::keyOfDevice) {
    /** Encrypts a text. It can only be read again for the same [owner], so that none can take the place of another. */
    fun seal(text: String, owner: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(owner.encodeToByteArray())
        val sealed = cipher.doFinal(text.encodeToByteArray())
        return Base64.encodeToString(byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + sealed, Base64.NO_WRAP)
    }

    /** The text again, or null if this is not what was encrypted for the owner on this device. */
    fun open(sealed: String, owner: String): String? = try {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val start = 1 + bytes[0]
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 1, start - 1))
        cipher.updateAAD(owner.encodeToByteArray())
        cipher.doFinal(bytes, start, bytes.size - start).decodeToString()
    } catch (error: GeneralSecurityException) {
        Log.w(TAG, "A password could not be read", error)
        null
    } catch (error: IllegalArgumentException) {
        Log.w(TAG, "A password is not one", error)
        null
    } catch (error: IndexOutOfBoundsException) {
        Log.w(TAG, "A password is cut off", error)
        null
    }

    private companion object {
        const val TAG = "LoginCipher"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "logins"
        const val KEY_BITS = 256

        fun keyOfDevice(): SecretKey {
            val store = KeyStore.getInstance(STORE).apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            val parameters = KeyGenParameterSpec.Builder(ALIAS, purposes)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build()
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(parameters) }.generateKey()
        }
    }
}
