// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * That whoever updates the browser finds it the way it was.
 *
 * Each file in src/test/resources/settings has what a version wrote down, and what has to come of it. A version whose settings have
 * another form than those before needs a file of its own, which Documentation/Android/Releasing.md describes.
 */
@RunWith(AndroidJUnit4::class)
class SettingsOfOldVersionsTest {
    private val samples = File(checkNotNull(javaClass.getResource("/settings")).toURI()).listFiles().orEmpty().sorted()

    private fun JsonObject.toPreferences(): Preferences = mutablePreferencesOf().apply {
        for ((name, value) in this@toPreferences) {
            if (value is JsonArray) {
                this[stringSetPreferencesKey(name)] = value.map { it.jsonPrimitive.content }.toSet()
                continue
            }
            val text = value.jsonPrimitive
            when {
                text.isString -> this[stringPreferencesKey(name)] = text.content
                text.booleanOrNull != null -> this[booleanPreferencesKey(name)] = text.boolean
                else -> this[intPreferencesKey(name)] = text.int
            }
        }
    }

    private class Kept(preferences: Preferences) : DataStore<Preferences> {
        override val data = MutableStateFlow(preferences)

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = transform(data.value).also { data.value = it }
    }

    /** What the settings are, by the names that they have in the browser. */
    private fun BrowserSettings.valueOf(name: String): Any? = javaClass.methods.first { it.name == name || it.name == "get" + name.replaceFirstChar(Char::titlecase) }.invoke(this)

    @Test
    fun `nothing that the user chose is lost`() = runBlocking {
        assertTrue("There are no samples", samples.size >= 3)
        for (sample in samples) {
            val json = Json.parseToJsonElement(sample.readText()).jsonObject
            val repository = SettingsRepository(Kept(json.getValue("preferences").jsonObject.toPreferences()))
            val settings = repository.settings.first()
            check(sample.name, json.getValue("expected").jsonObject, settings)
            // The browser writes all of them down again once one of them changes.
            repository.update { it.copy(darkensPages = true) }
            check("${sample.name}, written again", json.getValue("expected").jsonObject, repository.settings.first())
        }
    }

    private fun check(name: String, expected: JsonObject, settings: BrowserSettings) {
        for ((key, value) in expected - "look") assertEquals("$key of $name", value.jsonPrimitive.content, settings.valueOf(key).toString())
        val look = expected["look"] ?: return
        assertEquals("look of $name", Json.decodeFromJsonElement<Look>(look), settings.look)
    }

    @Test
    fun `another device gets everything but what is about this one`() = runBlocking {
        val sample = Json.parseToJsonElement(samples.last { it.name.startsWith("beta-") }.readText()).jsonObject
        val theirs = SettingsRepository(Kept(sample.getValue("preferences").jsonObject.toPreferences()))
        val ours = SettingsRepository(Kept(mutablePreferencesOf()))
        assertTrue(ours.import(theirs.export()))
        val default = BrowserSettings()
        val expected = theirs.settings.first().copy(
            seenWelcome = default.seenWelcome, painting = default.painting, privateLock = default.privateLock, privatePin = default.privatePin,
        )
        assertEquals(expected, ours.settings.first())
    }

    @Test
    fun `settings of another kind are refused as a whole`() = runBlocking {
        val repository = SettingsRepository(Kept(mutablePreferencesOf()))
        val before = repository.settings.first()
        assertFalse(repository.import(Json.parseToJsonElement("""{"theme":"Dark","zoom_percent":"large"}""").jsonObject))
        assertEquals(before, repository.settings.first())
    }

    /** A change to how a look is written needs a sample of the version before it. */
    @Test
    fun `the samples have everything that there is to choose`() {
        val latest = Json.parseToJsonElement(samples.last { it.name.startsWith("beta-") }.readText()).jsonObject
        val look = Json.parseToJsonElement(latest.getValue("preferences").jsonObject.getValue("look").jsonPrimitive.content).jsonObject
        assertEquals(look.keys, look.keys.intersect(Look.serializer().descriptor.elementNames.toSet()))
    }
}
