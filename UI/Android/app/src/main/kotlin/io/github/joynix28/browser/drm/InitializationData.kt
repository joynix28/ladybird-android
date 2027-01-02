// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

import io.github.joynix28.browser.engine.jsonObjectOf
import io.github.joynix28.browser.engine.texts
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.util.Base64
import java.util.UUID

/** A box of a film that tells one key system about its keys, as ISO/IEC 23001-7 has it. */
internal class ProtectionBox(val system: UUID, val keyIds: List<ByteArray>, val bytes: ByteArray)

/** What a page hands to a key system to say which keys it needs. It comes from the page, so that none of it is trusted. */
internal object InitializationData {
    const val KEY_ID_SIZE = 16

    /** Any key system can read the boxes with this name, as long as they say nothing but what the keys are called. */
    val commonSystem: UUID = UUID.fromString("1077efec-c0b2-4d02-ace3-3c1e52e2fb4b")

    private const val BOX_TYPE = 0x70737368 // "pssh"
    private const val MAXIMUM_KEY_COUNT = 256

    /** The boxes that follow one another, or null if that is not what the bytes are. */
    fun boxes(bytes: ByteArray): List<ProtectionBox>? {
        val boxes = mutableListOf<ProtectionBox>()
        var start = 0
        while (start < bytes.size) {
            val size = if (bytes.size - start >= Int.SIZE_BYTES) ByteBuffer.wrap(bytes, start, Int.SIZE_BYTES).int else return null
            if (size <= 0 || size > bytes.size - start) return null
            val box = bytes.copyOfRange(start, start + size)
            boxes += parse(box) ?: return null
            start += size
        }
        return boxes.takeIf { it.isNotEmpty() }
    }

    private fun parse(box: ByteArray): ProtectionBox? = try {
        val reader = ByteBuffer.wrap(box)
        reader.int // The size, which was looked at already.
        if (reader.int != BOX_TYPE) throw IllegalArgumentException("This is another box")
        val version = reader.int ushr 24
        val system = UUID(reader.long, reader.long)
        val keyIds = if (version == 0) {
            emptyList()
        } else {
            val count = reader.int
            require(count in 0..MAXIMUM_KEY_COUNT)
            List(count) { ByteArray(KEY_ID_SIZE).also(reader::get) }
        }
        val dataSize = reader.int
        require(dataSize == reader.remaining())
        ProtectionBox(system, keyIds, box)
    } catch (_: BufferUnderflowException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** A box that says nothing but what the keys are called. */
    fun boxOfKeyIds(keyIds: List<ByteArray>): ByteArray {
        val size = 4 + 4 + 4 + 16 + 4 + keyIds.size * KEY_ID_SIZE + 4
        return ByteBuffer.allocate(size).apply {
            putInt(size)
            putInt(BOX_TYPE)
            putInt(1 shl 24)
            putLong(commonSystem.mostSignificantBits)
            putLong(commonSystem.leastSignificantBits)
            putInt(keyIds.size)
            keyIds.forEach(::put)
            putInt(0)
        }.array()
    }

    /** What the keys are called in `{"kids": […]}`, or null if that is not what the bytes are. */
    fun keyIdsOfText(bytes: ByteArray): List<ByteArray>? {
        val text = jsonObjectOf(bytes.decodeToString()) ?: return null
        val keyIds = text.texts("kids").map { decodeUrlSafe(it) ?: return null }
        return keyIds.takeIf { it.isNotEmpty() && it.size <= MAXIMUM_KEY_COUNT && it.all { id -> id.size == KEY_ID_SIZE } }
    }

    /**
     * What a key system is given for the data of a page.
     *
     * @return null if there is nothing in it for the key system.
     */
    fun forKeySystem(keySystem: KeySystem, type: String, data: ByteArray): ByteArray? = when (type) {
        "keyids" -> if (keySystem == KeySystem.ClearKey) keyIdsOfText(data)?.let(::boxOfKeyIds) else null
        "cenc" -> {
            val boxes = boxes(data)
            if (keySystem == KeySystem.ClearKey) {
                val own = boxes?.find { it.system == commonSystem } ?: boxes?.find { it.keyIds.isNotEmpty() }
                own?.keyIds?.takeIf { it.isNotEmpty() }?.let(::boxOfKeyIds)
            } else {
                boxes?.find { it.system == keySystem.uuid }?.bytes
            }
        }
        else -> null
    }
}

internal fun decodeUrlSafe(text: String): ByteArray? = try {
    Base64.getUrlDecoder().decode(text.trimEnd('='))
} catch (_: IllegalArgumentException) {
    null
}
