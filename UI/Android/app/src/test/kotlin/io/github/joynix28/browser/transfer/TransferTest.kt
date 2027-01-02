// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.transfer

import io.github.joynix28.browser.data.BookmarkFile
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.logins.Credentials
import io.github.joynix28.browser.logins.LoginFile
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransferTest {
    private val code = TransferCode.make()

    private val luggage = Luggage(
        Credentials(
            listOf(LoginFile.Entry("https://example.com", "ada", "a, \"b\" & é"), LoginFile.Entry("https://example.org:8443", "", "secret")),
            listOf(passkey("example.net", "ada")),
        ),
        listOf(BookmarkFile.Folder("News", listOf(BookmarkFile.Page("https://news.example/", "News & more"))), BookmarkFile.Page("https://example.com/", "Example")),
        listOf(HistoryEntry("https://example.com/", "Example", 1_000, 3)),
        listOf(Shortcut("Example", "https://example.com/", "🐟")),
        buildJsonObject { put("theme", "Dark") },
    )

    private fun passkey(site: String, userName: String) = buildJsonObject {
        put("type", "passkey")
        put("credentialId", "AAECAwQFBgcICQoLDA0ODw")
        put("rpId", site)
        put("username", userName)
        put("userDisplayName", "Ada")
        put("userHandle", "AQID")
        put("key", "MIGHAgEA")
    }

    @Test
    fun `a file opens with its code and no other one`() {
        val sealed = SealedFile.seal(luggage.toJson().encodeToByteArray(), code)
        assertTrue(SealedFile.isOne(sealed))
        assertFalse("secret" in sealed.decodeToString())
        assertEquals(luggage.toJson(), SealedFile.open(sealed, code)?.decodeToString())
        assertNull(SealedFile.open(sealed, TransferCode.make()))
    }

    @Test
    fun `a file that was changed does not open`() {
        val sealed = SealedFile.seal("hello".encodeToByteArray(), code)
        for (index in listOf(10, 25, sealed.lastIndex)) {
            val changed = sealed.copyOf().also { it[index] = (it[index] + 1).toByte() }
            assertNull(SealedFile.open(changed, code))
        }
        assertNull(SealedFile.open(sealed.copyOf(20), code))
        assertNull(SealedFile.open("name,url".encodeToByteArray(), code))
    }

    @Test
    fun `a code is read however it was typed`() {
        val typed = TransferCode.of("0123-4567-89AB-CDEF")
        assertEquals("0123-4567-89AB-CDEF", typed.toString())
        assertEquals(typed, TransferCode.of(" o i23 4567\n89ab cdef"))
        assertNull(TransferCode.of("0123-4567-89AB-CDE"))
        assertNull(TransferCode.of("0123-4567-89AB-CDEF-0"))
        assertEquals(code, TransferCode.of(code.toString().lowercase()))
    }

    @Test
    fun `everything comes out as it went in`() {
        val read = Luggage.fromJson(luggage.toJson())
        assertEquals(luggage.credentials, read?.credentials)
        assertEquals(luggage.shortcuts, read?.shortcuts)
        assertEquals(luggage.settings, read?.settings)
        assertEquals(2, read?.count(Kind.Bookmarks))
        assertEquals(Kind.entries.toList(), read?.kinds)
    }

    @Test
    fun `what the user leaves out is not in the file`() {
        val text = luggage.only(setOf(Kind.Bookmarks)).toJson()
        assertEquals(listOf(Kind.Bookmarks), Luggage.fromJson(text)?.kinds)
        assertFalse("secret" in text)
        assertFalse("MIGHAgEA" in text)
    }

    @Test
    fun `a file of Bitwarden has passwords and passkeys`() {
        val text = """
            {"encrypted": false, "folders": [], "items": [
                {"type": 1, "name": "Example", "login": {
                    "uris": [{"match": null, "uri": "https://example.com/login"}, {"uri": "androidapp://com.example"}],
                    "username": "ada", "password": "secret",
                    "fido2Credentials": [{
                        "credentialId": "00010203-0405-0607-0809-0a0b0c0d0e0f", "keyType": "public-key", "keyAlgorithm": "ECDSA", "keyCurve": "P-256",
                        "keyValue": "MIGHAgEA", "rpId": "example.com", "userHandle": "AQID", "userName": "ada", "userDisplayName": "Ada"
                    }]
                }},
                {"type": 2, "name": "A note", "notes": "hello"}
            ]}
        """.trimIndent()
        val read = Luggage.ofOther(text)
        assertEquals(listOf(LoginFile.Entry("https://example.com", "ada", "secret")), read?.credentials?.logins)
        assertEquals(listOf(passkey("example.com", "ada")), read?.credentials?.passkeys)
    }

    @Test
    fun `an encrypted file of Bitwarden is not read as an empty one`() {
        assertNull(Luggage.ofOther("""{"encrypted": true, "items": [{"login": {"password": "2.abc"}}]}"""))
    }

    @Test
    fun `tables and bookmarks of other browsers are known by what they begin with`() {
        assertEquals(listOf(Kind.Passwords), Luggage.ofOther("name,url,username,password\nExample,https://example.com/,ada,secret\n")?.kinds)
        assertEquals(listOf(Kind.Bookmarks), Luggage.ofOther("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<DL><p><DT><A HREF=\"https://example.com/\">Example</A></DL>")?.kinds)
        assertNull(Luggage.ofOther("hello"))
        assertNull(Luggage.ofOther("{\"a\": 1}"))
        assertNull(Luggage.ofOther(""))
    }
}
