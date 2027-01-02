// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.crypto.Cipher
import kotlin.coroutines.resume

/** Has the system make sure that it is the user who holds the device, with a fingerprint, a face or the code of the device. */
object UserVerifier {
    /** How long the browser takes the word of the system for it, when it is about passwords. */
    private const val GRACE_PERIOD_IN_MILLISECONDS = 2 * 60 * 1000L

    private var lastVerified: Long? = null

    /** Whether the device has a screen lock, without which nobody can be told from the user. */
    fun canVerify(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    /** Whether the user can show a finger or a face. */
    fun hasBiometrics(context: Context): Boolean =
        context.getSystemService(BiometricManager::class.java).canAuthenticate(Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    /** Returns whether it is the user, whoever was asked a moment ago. */
    suspend fun confirm(activity: Activity, title: String): Boolean = ask(activity, title, null, null) != null

    /** Returns whether the finger or the face is that of the user, who can also choose [otherwise]. */
    suspend fun confirmWithBiometrics(activity: Activity, title: String, otherwise: String): Boolean =
        ask(activity, title, null, null, otherwise) != null

    /** Returns whether it is the user, who may have been asked a moment ago. A device without a screen lock is open to all. */
    suspend fun verify(activity: Activity, title: String): Boolean {
        val isRecent = lastVerified?.let { SystemClock.elapsedRealtime() - it < GRACE_PERIOD_IN_MILLISECONDS } == true
        if (isRecent || !canVerify(activity)) return true
        val isVerified = ask(activity, title, null, null) != null
        if (isVerified) lastVerified = SystemClock.elapsedRealtime()
        return isVerified
    }

    /** Returns the cipher once the system lets it be used, which it does for this one time, or null if it is not the user. */
    suspend fun unlock(activity: Activity, title: String, subtitle: String, cipher: Cipher): Cipher? =
        ask(activity, title, subtitle, BiometricPrompt.CryptoObject(cipher))?.cryptoObject?.cipher

    private suspend fun ask(
        activity: Activity,
        title: String,
        subtitle: String?,
        cryptoObject: BiometricPrompt.CryptoObject?,
        /** What the user can do instead, in the place of the code of the device. */
        otherwise: String? = null,
    ): BiometricPrompt.AuthenticationResult? = suspendCancellableCoroutine { continuation ->
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .apply {
                if (otherwise == null) {
                    setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
                } else {
                    setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG)
                    setNegativeButton(otherwise, activity.mainExecutor) { _, _ -> if (continuation.isActive) continuation.resume(null) }
                }
            }
            .build()
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (continuation.isActive) continuation.resume(result)
            }

            override fun onAuthenticationError(errorCode: Int, errorText: CharSequence) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
        val cancellation = CancellationSignal()
        continuation.invokeOnCancellation { cancellation.cancel() }
        if (cryptoObject != null) {
            prompt.authenticate(cryptoObject, cancellation, activity.mainExecutor, callback)
        } else {
            prompt.authenticate(cancellation, activity.mainExecutor, callback)
        }
    }
}
