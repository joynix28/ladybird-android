// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.util.UUID

class InitializationDataTest {
    private val keyId = ByteArray(16) { it.toByte() }

    private fun box(system: UUID, version: Int, keyIds: List<ByteArray>, data: ByteArray): ByteArray {
        val size = 32 + (if (version > 0) 4 + 16 * keyIds.size else 0) + data.size
        return ByteBuffer.allocate(size).apply {
            putInt(size)
            put("pssh".encodeToByteArray())
            putInt(version shl 24)
            putLong(system.mostSignificantBits)
            putLong(system.leastSignificantBits)
            if (version > 0) {
                putInt(keyIds.size)
                keyIds.forEach(::put)
            }
            putInt(data.size)
            put(data)
        }.array()
    }

    private val widevineBox = box(KeySystem.Widevine.uuid, 0, emptyList(), byteArrayOf(1, 2, 3))
    private val playReadyBox = box(KeySystem.PlayReady.uuid, 0, emptyList(), byteArrayOf(4))
    private val commonBox = box(InitializationData.commonSystem, 1, listOf(keyId), ByteArray(0))

    @Test
    fun `boxes follow one another`() {
        val boxes = InitializationData.boxes(playReadyBox + widevineBox + commonBox)!!
        assertEquals(
            listOf(KeySystem.PlayReady.uuid, KeySystem.Widevine.uuid, InitializationData.commonSystem),
            boxes.map { it.system },
        )
        assertArrayEquals(keyId, boxes[2].keyIds.single())
    }

    @Test
    fun `boxes that make no sense are refused`() {
        assertNull(InitializationData.boxes(ByteArray(0)))
        assertNull(InitializationData.boxes(byteArrayOf(0, 0, 0)))
        assertNull(InitializationData.boxes(widevineBox.copyOf(widevineBox.size - 1)))
        assertNull(InitializationData.boxes(widevineBox + 0))
        assertNull("A size of zero would never end", InitializationData.boxes(ByteArray(40)))
        val ofAnotherType = widevineBox.copyOf().also { it[4] = 'q'.code.toByte() }
        assertNull(InitializationData.boxes(ofAnotherType))
        val withTooManyKeys = commonBox.copyOf().also { ByteBuffer.wrap(it).putInt(28, Int.MAX_VALUE) }
        assertNull(InitializationData.boxes(withTooManyKeys))
        val withTooMuchData = widevineBox.copyOf().also { ByteBuffer.wrap(it).putInt(28, 4) }
        assertNull(InitializationData.boxes(withTooMuchData))
    }

    @Test
    fun `each key system is given its own box`() {
        val data = playReadyBox + widevineBox + commonBox
        assertArrayEquals(widevineBox, InitializationData.forKeySystem(KeySystem.Widevine, "cenc", data))
        assertArrayEquals(playReadyBox, InitializationData.forKeySystem(KeySystem.PlayReady, "cenc", data))
        assertArrayEquals(commonBox, InitializationData.forKeySystem(KeySystem.ClearKey, "cenc", data))
        assertNull(InitializationData.forKeySystem(KeySystem.Widevine, "cenc", playReadyBox))
    }

    @Test
    fun `clear key only needs the names of the keys`() {
        val widevineBoxWithKeys = box(KeySystem.Widevine.uuid, 1, listOf(keyId), byteArrayOf(1))
        assertArrayEquals(
            commonBox,
            InitializationData.forKeySystem(KeySystem.ClearKey, "cenc", widevineBoxWithKeys),
        )
        val text = """{"kids":["AAECAwQFBgcICQoLDA0ODw"],"type":"temporary"}""".encodeToByteArray()
        assertArrayEquals(commonBox, InitializationData.forKeySystem(KeySystem.ClearKey, "keyids", text))
        assertNull(InitializationData.forKeySystem(KeySystem.ClearKey, "cenc", widevineBox))
        assertNull(InitializationData.forKeySystem(KeySystem.Widevine, "keyids", text))
    }

    @Test
    fun `names of keys that make no sense are refused`() {
        for (text in listOf("", "{}", "[]", """{"kids":[]}""", """{"kids":["AAEC"]}""", """{"kids":["?"]}""", """{"kids":"AA"}""")) {
            assertNull(text, InitializationData.keyIdsOfText(text.encodeToByteArray()))
        }
    }

    @Test
    fun `other types of data are refused`() {
        assertNull(InitializationData.forKeySystem(KeySystem.Widevine, "webm", keyId))
        assertNull(InitializationData.forKeySystem(KeySystem.ClearKey, "", commonBox))
    }

    @Test
    fun `the keys of a license have names`() {
        val license = """{"keys":[
            {"kty":"oct","k":"tQ0bJVWb6b0KPL6KtZIy_A","kid":"AAECAwQFBgcICQoLDA0ODw"},
            {"kty":"RSA","k":"AA","kid":"AAECAwQFBgcICQoLDA0ODw"},
            {"kty":"oct","kid":"AAECAwQFBgcICQoLDA0ODw"}
        ],"type":"temporary"}"""
        assertArrayEquals(keyId, keyIdsOfClearKeys(license.encodeToByteArray()).single())
        assertEquals(emptyList<ByteArray>(), keyIdsOfClearKeys("no license".encodeToByteArray()))
    }

    @Test
    fun `a box of keys can be read back`() {
        val other = ByteArray(16) { 7 }
        val box = InitializationData.boxes(InitializationData.boxOfKeyIds(listOf(keyId, other)))?.single()
        assertNotNull(box)
        assertEquals(InitializationData.commonSystem, box?.system)
        assertEquals(2, box?.keyIds?.size)
    }
}
