// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import android.util.Base64
import io.github.joynix28.browser.engine.boolean
import io.github.joynix28.browser.engine.objectAt
import io.github.joynix28.browser.engine.objects
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.engine.texts
import io.github.joynix28.browser.pages.PageAddress
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

/** What a file of another manager of passwords has in it. */
data class Credentials(val logins: List<LoginFile.Entry> = emptyList(), val passkeys: List<JsonObject> = emptyList()) {
    val isEmpty: Boolean get() = logins.isEmpty() && passkeys.isEmpty()

    /** NB: Passwords and passkeys stay out of logs. */
    override fun toString() = "Credentials(${logins.size}, ${passkeys.size})"
}

/**
 * The format in which managers of passwords hand over to each other what they keep.
 *
 * https://fidoalliance.org/specs/cx/cxf-v1.0-ps-20250814.html
 */
object CredentialExchange {
    fun write(credentials: Credentials, now: Long = System.currentTimeMillis()): JsonObject = buildJsonObject {
        putJsonObject("version") {
            put("major", 1)
            put("minor", 0)
        }
        put("exporterRpId", "")
        put("exporterDisplayName", "Lagon")
        put("timestamp", now / 1000)
        putJsonArray("accounts") {
            addJsonObject {
                put("id", idOf("account"))
                put("username", "")
                put("email", "")
                putJsonArray("collections") {}
                putJsonArray("items") {
                    credentials.logins.forEach { login -> add(itemOf(login.origin, login.userName, listOf(login.origin), basicAuthOf(login))) }
                    credentials.passkeys.forEach { passkey ->
                        val site = passkey.text("rpId").orEmpty()
                        add(itemOf(site, passkey.text("username").orEmpty(), listOf("https://$site"), passkey))
                    }
                }
            }
        }
    }

    private fun itemOf(site: String, userName: String, urls: List<String>, credential: JsonObject) = buildJsonObject {
        put("id", idOf("${credential.text("type")} $site $userName"))
        put("title", PageAddress(site).site)
        putJsonObject("scope") {
            putJsonArray("urls") { urls.forEach(::add) }
            putJsonArray("androidApps") {}
        }
        putJsonArray("credentials") { add(credential) }
    }

    private fun basicAuthOf(login: LoginFile.Entry) = buildJsonObject {
        put("type", BASIC_AUTH)
        putJsonObject("username") {
            put("fieldType", "string")
            put("value", login.userName)
        }
        putJsonObject("password") {
            put("fieldType", "concealed-string")
            put("value", login.password)
        }
    }

    /** NB: An ID is the same each time, so that whoever reads the file twice can tell that it is the same item. */
    private fun idOf(text: String): String =
        Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).copyOf(ID_SIZE), BASE64_FLAGS)

    /** What is in a text of this format or of Bitwarden, or null if it is neither. */
    fun parse(json: JsonObject): Credentials? = when {
        json["accounts"] is JsonArray -> {
            val items = json.objects("accounts").flatMap { it.objects("items") }
            Credentials(items.flatMap(::loginsOf), items.flatMap { it.objects("credentials") }.filter { it.text("type") == PASSKEY })
        }
        json["items"] is JsonArray && !json.boolean("encrypted") -> {
            val items = json.objects("items").mapNotNull { it.objectAt("login") }
            Credentials(items.flatMap(::loginsOfBitwarden), items.flatMap { it.objects("fido2Credentials") }.mapNotNull(::passkeyOfBitwarden))
        }
        else -> null
    }

    private fun loginsOf(item: JsonObject): List<LoginFile.Entry> = item.objects("credentials").filter { it.text("type") == BASIC_AUTH }.flatMap { credential ->
        // Files from before the format was done have the addresses in another place.
        val urls = item.objectAt("scope")?.texts("urls").orEmpty().ifEmpty { credential.texts("urls") }
        entriesOf(urls, credential.objectAt("username")?.text("value"), credential.objectAt("password")?.text("value"))
    }

    private fun loginsOfBitwarden(login: JsonObject) =
        entriesOf(login.objects("uris").mapNotNull { it.text("uri") }, login.text("username"), login.text("password"))

    private fun entriesOf(urls: List<String>, userName: String?, password: String?): List<LoginFile.Entry> {
        if (password.isNullOrEmpty()) return emptyList()
        return urls.mapNotNull(LoginFile::originOf).distinct().map { LoginFile.Entry(it, userName.orEmpty(), password) }
    }

    private fun passkeyOfBitwarden(json: JsonObject): JsonObject? {
        val id = json.text("credentialId")?.let(::credentialIdOfBitwarden) ?: return null
        return buildJsonObject {
            put("type", PASSKEY)
            put("credentialId", id)
            put("rpId", json.text("rpId") ?: return null)
            put("username", json.text("userName").orEmpty())
            put("userDisplayName", json.text("userDisplayName").orEmpty())
            put("userHandle", json.text("userHandle").orEmpty())
            put("key", json.text("keyValue") ?: return null)
        }
    }

    /** Bitwarden writes the 16 bytes of an ID as a UUID, and others as Base64url behind a mark. */
    private fun credentialIdOfBitwarden(text: String): String? = when {
        text.startsWith("b64.") -> text.removePrefix("b64.")
        else -> try {
            val uuid = UUID.fromString(text)
            val bytes = ByteBuffer.allocate(ID_SIZE).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).array()
            Base64.encodeToString(bytes, BASE64_FLAGS)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private const val BASIC_AUTH = "basic-auth"
    private const val PASSKEY = "passkey"
    private const val ID_SIZE = 16
    private const val BASE64_FLAGS = Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE
}
