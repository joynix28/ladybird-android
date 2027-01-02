package io.github.joynix28.browser.media

import android.media.MediaDrm
import java.util.UUID

/** The systems that films and series are protected with, of which a device has its own. */
enum class KeySystem(val title: String, val engineName: String, val uuid: UUID) {
    Widevine("Widevine", "com.widevine.alpha", UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed")),
    PlayReady("PlayReady", "com.microsoft.playready", UUID.fromString("9a04f079-9840-4286-ab92-e65be0885f95")),
    ClearKey("Clear Key", "org.w3.clearkey", UUID.fromString("e2719d58-a985-b3c9-781a-b030af78d30e")),
}

/** What the device can play of what is protected against copies. */
object ProtectedMedia {
    fun keySystems(): List<KeySystem> = KeySystem.entries.filter { MediaDrm.isCryptoSchemeSupported(it.uuid) }
}
