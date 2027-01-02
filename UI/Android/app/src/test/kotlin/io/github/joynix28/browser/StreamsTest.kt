// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class StreamsTest {
    private val bytes = byteArrayOf(1, 2, 3)

    @Test
    fun `all of a stream is read`() {
        assertArrayEquals(bytes, bytes.inputStream().readAtMost(3))
        assertArrayEquals(bytes, bytes.inputStream().readAtMost(100))
        assertArrayEquals(ByteArray(0), ByteArray(0).inputStream().readAtMost(0))
    }

    @Test
    fun `too much is not read`() {
        assertThrows(IOException::class.java) { bytes.inputStream().readAtMost(2) }
    }
}
