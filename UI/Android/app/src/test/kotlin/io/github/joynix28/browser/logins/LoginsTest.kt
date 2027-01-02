// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.data.Login
import io.github.joynix28.browser.data.LoginDao
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(AndroidJUnit4::class)
class LoginsTest {
    private class MemoryDao : LoginDao {
        val logins = MutableStateFlow<List<Login>>(emptyList())
        private var nextId = 1L

        override fun all() = logins

        override suspend fun find(origin: String, userName: String) = logins.value.find { it.origin == origin && it.userName == userName }

        override suspend fun put(login: Login): Long {
            val id = if (login.id != 0L) login.id else nextId++
            logins.value = logins.value.filterNot { it.id == id || it.origin == login.origin && it.userName == login.userName } + login.copy(id = id)
            return id
        }

        override suspend fun setLastUsed(id: Long, time: Long) {
            logins.value = logins.value.map { if (it.id == id) it.copy(lastUsed = time) else it }
        }

        override suspend fun remove(id: Long) {
            logins.value = logins.value.filterNot { it.id == id }
        }
    }

    private val sent = mutableListOf<JsonObject>()
    private val dao = MemoryDao()
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val refused = mutableSetOf<String>()
    private val logins = Logins(
        dao,
        LoginCipher { key },
        EngineCommands { sent += Json.parseToJsonElement(it).jsonObject },
        CoroutineScope(Dispatchers.Unconfined),
        isPrivate = { it == PRIVATE_VIEW },
        offersToKeep = { it !in refused },
        background = Dispatchers.Unconfined,
        now = { 1000 },
    )

    private fun submit(vararg fields: Pair<String, String>, origin: String = SITE, view: Long = VIEW) =
        runBlocking { logins.handle(EngineEvent.AutofillFieldsSubmitted(view, origin, mapOf(*fields))) }

    private fun enter(field: String, origin: String = SITE) =
        runBlocking { logins.handle(EngineEvent.AutofillFieldEntered(VIEW, origin, field)) }

    private fun keep(userName: String = "ada", password: String = "secret") = runBlocking { logins.keep(SITE, userName, password) }

    @Test
    fun `a sign-in is offered to be kept`() {
        submit("username" to "ada", "current-password" to "secret")
        val proposal = checkNotNull(logins.proposal.value)
        assertEquals("ada", proposal.userName)
        runBlocking { logins.keep(proposal) }
        assertNull(logins.proposal.value)
        assertEquals("secret", runBlocking { logins.passwordOf(dao.logins.value.single()) })
    }

    @Test
    fun `passwords are never written as they are`() {
        keep()
        assertFalse("secret" in dao.logins.value.single().toString())
        submit("username" to "bob", "current-password" to "hidden")
        assertFalse("hidden" in logins.proposal.value.toString())
    }

    @Test
    fun `a sign-in that is known is not asked about again`() {
        keep()
        submit("username" to "ada", "current-password" to "secret")
        assertNull(logins.proposal.value)
    }

    @Test
    fun `another password is an update`() {
        keep()
        submit("username" to "ada", "current-password" to "changed")
        assertNotNull(logins.proposal.value?.known)
        runBlocking { logins.keep(logins.proposal.value!!) }
        assertEquals("changed", runBlocking { logins.passwordOf(dao.logins.value.single()) })
    }

    @Test
    fun `a user name on a page of its own goes with the password on the next`() {
        submit("username" to "ada")
        assertNull(logins.proposal.value)
        submit("current-password" to "secret")
        assertEquals("ada", logins.proposal.value?.userName)
    }

    @Test
    fun `private tabs and refused sites are not asked about`() {
        submit("username" to "ada", "current-password" to "secret", view = PRIVATE_VIEW)
        assertNull(logins.proposal.value)
        refused += SITE
        submit("username" to "ada", "current-password" to "secret")
        assertNull(logins.proposal.value)
    }

    @Test
    fun `a login is filled in on its own site alone`() {
        keep()
        enter("username", origin = "https://example.org.evil.test")
        assertNull(logins.offer.value)
        enter("username")
        val offer = checkNotNull(logins.offer.value)
        runBlocking { logins.fillIn(offer, offer.logins.single()) }
        val command = sent.single()
        assertEquals("fillInFields", command["command"]?.jsonPrimitive?.content)
        assertEquals(SITE, command["origin"]?.jsonPrimitive?.content)
        val values = command["fields"]!!.jsonArray.zip(command["values"]!!.jsonArray).associate { (field, value) ->
            field.jsonPrimitive.content to value.jsonPrimitive.content
        }
        assertEquals("ada", values["username"])
        assertEquals("secret", values["current-password"])
    }

    @Test
    fun `a new password can be made for a field that wants one`() {
        enter("new-password")
        val offer = checkNotNull(logins.offer.value)
        assertTrue(offer.isForNewPassword)
        logins.fillInNewPassword(offer, "made-up")
        assertEquals("made-up", sent.single()["values"]!!.jsonArray.single().jsonPrimitive.content)
    }

    @Test
    fun `logins go out and come back in`() {
        keep()
        keep("bob", "with, \"quotes\"")
        val text = LoginFile.write(runBlocking { logins.export() })
        dao.logins.value = emptyList()
        assertEquals(2, runBlocking { logins.import(LoginFile.parse(text)) })
        assertEquals("nothing is new the second time", 0, runBlocking { logins.import(LoginFile.parse(text)) })
        val bob = dao.logins.value.single { it.userName == "bob" }
        assertEquals("with, \"quotes\"", runBlocking { logins.passwordOf(bob) })
    }

    @Test
    fun `a password that was moved to another site cannot be read`() {
        keep()
        val stolen = dao.logins.value.single().copy(origin = "https://evil.test")
        assertNull(runBlocking { logins.passwordOf(stolen) })
    }

    private companion object {
        const val SITE = "https://example.org"
        const val VIEW = 1L
        const val PRIVATE_VIEW = 2L
    }
}
