// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.danger

import androidx.compose.foundation.layout.size
import io.github.joynix28.browser.pages.PageAddress
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Addresses that lists warn of. Each is kept as the first 8 bytes of its SHA-256, so that hundreds of thousands fit into a few
 * megabytes, and can be looked up in no time.
 *
 * An address is a host, which stands for everything that is there, or a host with a path and a query. The engine reads the same
 * file, and refuses the pages: see `Libraries/LibFetch/Rust/src/site_rules.rs`.
 *
 * @param entries in order. NB: Their first bit is turned around, as the order is that of numbers without a sign.
 */
class DangerIndex private constructor(private val entries: LongArray) {
    val size: Int get() = entries.size

    fun warnsOf(url: String): Boolean {
        if (entries.isEmpty()) return false
        val address = PageAddress(url)
        val host = address.host?.lowercase() ?: return false
        var site: String? = host
        while (site != null) {
            if (has(site)) return true
            // What is left of an IP address without its first number is none, and lists have no whole top-level domains.
            site = site.substringAfter('.', "").takeIf { '.' in it && !address.isIpAddress }
        }
        val rest = url.substringBefore('#').substringAfter("://").let { it.substring(it.indexOfAny(charArrayOf('/', '?')).takeIf { start -> start >= 0 } ?: it.length) }
        val path = rest.substringBefore('?').ifEmpty { "/" }
        return has(host + path) || '?' in rest && has("$host$path?${rest.substringAfter('?')}")
    }

    private fun has(address: String) = entries.binarySearch(entryOf(address, MessageDigest.getInstance(ALGORITHM))) >= 0

    operator fun plus(other: DangerIndex): DangerIndex = DangerIndex((entries + other.entries).apply(LongArray::sort))

    /** NB: The file gets its name once all of it is there, so that nobody reads half of it. */
    fun write(file: File) {
        val buffer = ByteBuffer.allocate(entries.size * Long.SIZE_BYTES)
        entries.forEach { buffer.putLong(it xor Long.MIN_VALUE) }
        val unfinished = File(file.path + ".new")
        unfinished.writeBytes(buffer.array())
        if (!unfinished.renameTo(file)) throw IOException("The list could not be put in its place")
    }

    companion object {
        private const val ALGORITHM = "SHA-256"
        val EMPTY = DangerIndex(LongArray(0))

        private fun entryOf(address: String, digest: MessageDigest): Long =
            ByteBuffer.wrap(digest.digest(address.encodeToByteArray())).getLong() xor Long.MIN_VALUE

        fun of(addresses: Sequence<String>): DangerIndex {
            val digest = MessageDigest.getInstance(ALGORITHM)
            var entries = LongArray(1024)
            var size = 0
            for (address in addresses) {
                if (size == entries.size) entries = entries.copyOf(size * 2)
                entries[size++] = entryOf(address, digest)
            }
            return DangerIndex(entries.copyOf(size).apply(LongArray::sort))
        }

        /** What [write] wrote, or an empty one if that is not there. */
        fun read(file: File): DangerIndex {
            val bytes = try {
                file.readBytes()
            } catch (_: IOException) {
                return EMPTY
            }
            val buffer = ByteBuffer.wrap(bytes)
            return DangerIndex(LongArray(bytes.size / Long.SIZE_BYTES) { buffer.getLong() xor Long.MIN_VALUE }.apply(LongArray::sort))
        }
    }
}
