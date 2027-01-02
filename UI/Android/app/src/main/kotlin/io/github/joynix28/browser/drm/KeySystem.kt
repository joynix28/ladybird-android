// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

import android.media.MediaDrm
import java.util.UUID

/**
 * The systems that films and series are protected with, of which a device has its own.
 *
 * @property encryptionSchemes how the media may be encrypted, as the types of ISO/IEC 23001-7.
 * @property robustness how well the pictures are kept from being copied, in the words of the key system. The browser draws
 *   them itself, so they are never kept in the protected memory of the chip.
 */
enum class KeySystem(
    val title: String,
    val engineName: String,
    val uuid: UUID,
    val initializationDataTypes: List<String>,
    val encryptionSchemes: List<String>,
    val robustness: List<String>,
) {
    Widevine(
        "Widevine",
        "com.widevine.alpha",
        UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"),
        listOf("cenc"),
        listOf("cenc", "cbcs"),
        listOf("SW_SECURE_CRYPTO", "SW_SECURE_DECODE"),
    ),
    PlayReady(
        "PlayReady",
        "com.microsoft.playready",
        UUID.fromString("9a04f079-9840-4286-ab92-e65be0885f95"),
        listOf("cenc"),
        listOf("cenc"),
        listOf("150", "2000"),
    ),
    ClearKey(
        "Clear Key",
        "org.w3.clearkey",
        UUID.fromString("e2719d58-a985-b3c9-781a-b030af78d30e"),
        listOf("cenc", "keyids"),
        listOf("cenc"),
        emptyList(),
    ),
    ;

    companion object {
        /** Those that the device has. */
        fun available(): List<KeySystem> = entries.filter { MediaDrm.isCryptoSchemeSupported(it.uuid) }
    }
}
