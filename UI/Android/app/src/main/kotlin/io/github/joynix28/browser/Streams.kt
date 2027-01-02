// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser

import java.io.IOException
import java.io.InputStream

/** Reads everything that there is, but gives up on more than [maximum] bytes, which whoever sends them decides. */
@Throws(IOException::class)
fun InputStream.readAtMost(maximum: Int): ByteArray {
    val buffer = ByteArray(maximum + 1)
    var size = 0
    while (size < buffer.size) {
        val count = read(buffer, size, buffer.size - size)
        if (count < 0) return buffer.copyOf(size)
        size += count
    }
    throw IOException("There are more than $maximum bytes")
}
