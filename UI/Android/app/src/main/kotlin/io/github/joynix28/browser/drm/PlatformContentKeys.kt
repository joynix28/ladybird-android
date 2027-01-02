// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

import android.media.DeniedByServerException
import android.media.MediaDrm
import android.media.MediaDrmException
import android.media.NotProvisionedException
import android.media.ResourceBusyException
import android.util.Log
import io.github.joynix28.browser.engine.jsonObjectOf
import io.github.joynix28.browser.engine.objects
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.readAtMost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executor

private const val TAG = "Keys"

/**
 * A key system of the device.
 *
 * @param site a name for the site that tells nobody which one it is. The device is known to each site by another name.
 */
internal class PlatformContentKeys(private val keySystem: KeySystem, site: String, private val executor: Executor) :
    ContentKeys {
    private val drm = opened { MediaDrm(keySystem.uuid) }
    private var listener: (KeyEvent) -> Unit = {}

    init {
        if (keySystem == KeySystem.Widevine) {
            // What the browser draws itself cannot stay in the protected memory of the chip.
            setProperty("securityLevel", "L3")
            setProperty("privacyMode", "enable")
            setProperty("origin", site)
        }
        drm.setOnEventListener(executor) { _, session, event, _, data ->
            if (session != null) onEvent(session, event, data)
        }
        // NB: The one of Clear Key only tells of changes that it makes up.
        if (keySystem != KeySystem.ClearKey) {
            drm.setOnKeyStatusChangeListener(executor) { _, session, keys, _ ->
                listener(KeyEvent.KeysChanged(session, keys.map { it.keyId to statusName(it.statusCode) }))
            }
            drm.setOnExpirationUpdateListener(executor) { _, session, time ->
                listener(KeyEvent.ExpirationChanged(session, time.takeIf { it > 0 }))
            }
        }
        drm.setOnSessionLostStateListener(executor) { _, session -> listener(KeyEvent.Lost(session)) }
    }

    override fun listen(listener: (KeyEvent) -> Unit) {
        this.listener = listener
    }

    private fun setProperty(name: String, value: String) {
        try {
            drm.setPropertyString(name, value)
        } catch (exception: RuntimeException) {
            Log.w(TAG, "${keySystem.title} does not take the property $name", exception)
        }
    }

    private fun onEvent(session: ByteArray, event: Int, data: ByteArray?) {
        when (event) {
            MediaDrm.EVENT_KEY_REQUIRED -> try {
                listener(KeyEvent.Message(session, requestKeys(session, data)))
            } catch (exception: KeySystemException) {
                Log.w(TAG, "The keys could not be asked for again", exception)
            }
            MediaDrm.EVENT_SESSION_RECLAIMED -> listener(KeyEvent.Lost(session))
        }
    }

    override suspend fun openSession(): ByteArray {
        try {
            return opened { drm.openSession() }
        } catch (exception: KeySystemException) {
            if (exception.cause !is NotProvisionedException) throw exception
        }
        getCertificateOfDevice()
        return opened { drm.openSession() }
    }

    /** Has the maker of the key system vouch for the device, which each site needs once. */
    private suspend fun getCertificateOfDevice() {
        val request = opened { drm.provisionRequest }
        val response = try {
            fetch(URL("${request.defaultUrl}&signedRequest=${request.data.decodeToString()}"))
        } catch (exception: IOException) {
            throw KeySystemException("InvalidStateError", "The device got no certificate", exception)
        }
        opened { drm.provideProvisionResponse(response) }
    }

    private suspend fun fetch(url: URL): ByteArray = withContext(Dispatchers.IO) {
        if (url.protocol != "https") throw IOException("The address is not secure")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_IN_MILLISECONDS
            connection.readTimeout = TIMEOUT_IN_MILLISECONDS
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(0)
            connection.outputStream.close()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("The server answered ${connection.responseCode}")
            }
            connection.inputStream.use { it.readAtMost(MAXIMUM_CERTIFICATE_SIZE) }
        } finally {
            connection.disconnect()
        }
    }

    override fun requestKeys(session: ByteArray, initializationData: ByteArray?): KeyMessage {
        val request = opened {
            drm.getKeyRequest(session, initializationData, "cenc", MediaDrm.KEY_TYPE_STREAMING, null)
        }
        val type = when (request.requestType) {
            MediaDrm.KeyRequest.REQUEST_TYPE_RENEWAL -> "license-renewal"
            MediaDrm.KeyRequest.REQUEST_TYPE_RELEASE -> "license-release"
            else -> "license-request"
        }
        return KeyMessage(type, request.data)
    }

    override fun update(session: ByteArray, response: ByteArray) {
        opened { drm.provideKeyResponse(session, response) }
        if (keySystem == KeySystem.ClearKey) {
            val keyIds = keyIdsOfClearKeys(response)
            listener(KeyEvent.KeysChanged(session, keyIds.map { it to "usable" }))
        }
    }

    override fun removeKeys(session: ByteArray) = opened { drm.removeKeys(session) }

    override fun closeSession(session: ByteArray) = opened { drm.closeSession(session) }

    override fun setCertificate(certificate: ByteArray): Boolean {
        if (keySystem != KeySystem.Widevine) return false
        opened { drm.setPropertyByteArray("serviceCertificate", certificate) }
        return true
    }

    override fun isOutputProtected(hdcpVersion: String): Boolean {
        val needed = when (hdcpVersion) {
            "" -> return true
            "1.0", "1.1", "1.2", "1.3", "1.4" -> MediaDrm.HDCP_V1
            "2.0" -> MediaDrm.HDCP_V2
            "2.1" -> MediaDrm.HDCP_V2_1
            "2.2" -> MediaDrm.HDCP_V2_2
            "2.3" -> MediaDrm.HDCP_V2_3
            else -> throw KeySystemException("NotSupportedError", "There is no such version of HDCP")
        }
        return opened { drm.connectedHdcpLevel } >= needed
    }

    override fun close() = drm.close()

    private companion object {
        const val TIMEOUT_IN_MILLISECONDS = 10_000
        const val MAXIMUM_CERTIFICATE_SIZE = 1024 * 1024

        fun statusName(code: Int): String = when (code) {
            MediaDrm.KeyStatus.STATUS_USABLE -> "usable"
            MediaDrm.KeyStatus.STATUS_EXPIRED -> "expired"
            MediaDrm.KeyStatus.STATUS_OUTPUT_NOT_ALLOWED -> "output-restricted"
            MediaDrm.KeyStatus.STATUS_PENDING -> "status-pending"
            MediaDrm.KeyStatus.STATUS_USABLE_IN_FUTURE -> "usable-in-future"
            else -> "internal-error"
        }

        /** Does something that a key system can refuse, in which case a page is told why. */
        inline fun <T> opened(action: () -> T): T = try {
            action()
        } catch (exception: ResourceBusyException) {
            throw KeySystemException("QuotaExceededError", "The key system has no more sessions", exception)
        } catch (exception: NotProvisionedException) {
            throw KeySystemException("InvalidStateError", "The device has no certificate", exception)
        } catch (exception: DeniedByServerException) {
            throw KeySystemException("TypeError", "The server refused the license", exception)
        } catch (exception: MediaDrmException) {
            throw KeySystemException("NotSupportedError", "The device does not have the key system", exception)
        } catch (exception: IllegalArgumentException) {
            throw KeySystemException("TypeError", "The key system makes nothing of this: ${exception.message}", exception)
        } catch (exception: RuntimeException) {
            throw KeySystemException("InvalidStateError", "The key system failed: ${exception.message}", exception)
        }
    }
}

/** What the keys are called that a server of Clear Key answered with. */
internal fun keyIdsOfClearKeys(license: ByteArray): List<ByteArray> =
    jsonObjectOf(license.decodeToString())?.objects("keys").orEmpty()
        .filter { it.text("kty") == "oct" && it.text("k") != null }
        .mapNotNull { key -> key.text("kid")?.let(::decodeUrlSafe) }
