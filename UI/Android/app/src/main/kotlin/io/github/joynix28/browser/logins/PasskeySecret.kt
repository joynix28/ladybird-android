// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import android.app.Activity
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * What opens the passkeys of the browser, which the engine keeps in [directory].
 *
 * The secure hardware of the device holds the key that it is encrypted with, and uses the key once each time that the system
 * verified the user. So neither another application nor the browser itself can sign in without the user.
 *
 * See `Libraries/LibWebView/PlatformAuthenticatorBackendAndroid.cpp`.
 */
class PasskeySecret(private val directory: File) {
    private val file = File(directory, "secret")

    /** Tells the engine whether the user can be verified on this device, which takes a screen lock. */
    fun setUsable(isUsable: Boolean) {
        val marker = File(directory, "device-is-secure")
        try {
            if (!isUsable) marker.delete() else if (directory.isDirectory || directory.mkdirs()) marker.createNewFile()
        } catch (error: IOException) {
            Log.w(TAG, "Passkeys cannot be used", error)
        }
    }

    /**
     * Returns the secret once the system verified the user, or null if it did not.
     *
     * @param isNew whether the engine has no passkeys yet, so that the secret is made.
     */
    suspend fun get(activity: Activity, title: String, subtitle: String, isNew: Boolean): String? = try {
        if (isNew) make(activity, title, subtitle) else read(activity, title, subtitle)
    } catch (error: GeneralSecurityException) {
        Log.w(TAG, "The passkeys cannot be opened", error)
        // The key goes along with the screen lock, and the passkeys with it: those that are left open nothing any more.
        withContext(Dispatchers.IO) { removePasskeys() }
        null
    } catch (error: ProviderException) {
        Log.w(TAG, "The device has no key for passkeys", error)
        null
    } catch (error: IOException) {
        Log.w(TAG, "The secret of the passkeys cannot be read", error)
        null
    }

    private suspend fun make(activity: Activity, title: String, subtitle: String): String? {
        val cipher = withContext(Dispatchers.IO) { Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, makeKey()) } }
        val unlocked = UserVerifier.unlock(activity, title, subtitle, cipher) ?: return null
        val secret = Base64.encodeToString(ByteArray(SECRET_SIZE).also(SecureRandom()::nextBytes), BASE64_FLAGS)
        val sealed = unlocked.doFinal(secret.encodeToByteArray())
        withContext(Dispatchers.IO) {
            file.writeText("${Base64.encodeToString(unlocked.iv, BASE64_FLAGS)}.${Base64.encodeToString(sealed, BASE64_FLAGS)}")
        }
        return secret
    }

    private suspend fun read(activity: Activity, title: String, subtitle: String): String? {
        val (cipher, sealed) = withContext(Dispatchers.IO) {
            val (iv, sealed) = file.readText().split('.').map { Base64.decode(it, BASE64_FLAGS) }
            val store = KeyStore.getInstance(STORE).apply { load(null) }
            val key = store.getKey(ALIAS, null) as? SecretKey ?: throw GeneralSecurityException("The key is gone")
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv)) } to sealed
        }
        return UserVerifier.unlock(activity, title, subtitle, cipher)?.doFinal(sealed)?.decodeToString()
    }

    private fun makeKey(): SecretKey {
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val parameters = KeyGenParameterSpec.Builder(ALIAS, purposes)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(parameters) }.generateKey()
    }

    private fun removePasskeys() {
        directory.listFiles().orEmpty().filter { it.extension == "passkey" || it.name == "vault" || it == file }.forEach(File::delete)
    }

    private companion object {
        const val TAG = "PasskeySecret"
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "passkeys"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val KEY_BITS = 256
        const val SECRET_SIZE = 32
        const val BASE64_FLAGS = Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE
    }
}
