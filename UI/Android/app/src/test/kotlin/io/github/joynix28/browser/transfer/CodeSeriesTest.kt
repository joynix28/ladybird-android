// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.transfer

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.pages.QrCode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Random

@RunWith(RobolectricTestRunner::class)
class CodeSeriesTest {
    private val random = Random(28)

    private fun content(size: Int) = ByteArray(size).also(random::nextBytes)

    /** Has a camera see only some of the codes, and returns how many it took. */
    private fun film(series: CodeSeries, expected: ByteArray, sees: (Int) -> Boolean): Int {
        val collector = CodeCollector()
        var seen = 0
        for (index in 0 until 100 * series.partCount + 100) {
            if (!sees(index)) continue
            seen++
            val whole = collector.add(series.code(index)) ?: continue
            assertArrayEquals(expected, whole)
            return seen
        }
        throw AssertionError("The codes do not come to a whole")
    }

    @Test
    fun `the codes come to what they were made from`() {
        for (size in listOf(1, CodeSeries.PART_SIZE - 1, CodeSeries.PART_SIZE, CodeSeries.PART_SIZE + 1, 20_000, CodeSeries.MAXIMUM_SIZE)) {
            val content = content(size)
            val series = checkNotNull(CodeSeries.of(content, random))
            assertEquals(CodeSeries.partCountOf(size), series.partCount)
            assertEquals(series.partCount, film(series, content) { true })
        }
    }

    @Test
    fun `it does not matter which codes the camera misses`() {
        val content = content(60_000)
        val series = checkNotNull(CodeSeries.of(content, random))
        for (misses in listOf<(Int) -> Boolean>({ it % 2 == 0 }, { it % 7 == 3 }, { random.nextInt(10) < 8 }, { it < series.partCount })) {
            val seen = film(series, content) { !misses(it) }
            assertTrue("$seen codes for ${series.partCount} parts", seen <= series.partCount + 12)
        }
    }

    @Test
    fun `codes that come twice add nothing`() {
        val series = checkNotNull(CodeSeries.of(content(5_000), random))
        val collector = CodeCollector()
        repeat(4) { collector.add(series.code(2)) }
        assertEquals(1, collector.found)
        assertEquals(series.partCount, collector.needed)
    }

    @Test
    fun `other codes are left alone, and another series starts again`() {
        val collector = CodeCollector()
        assertNull(collector.add("https://example.com".encodeToByteArray()))
        assertNull(collector.add(ByteArray(CodeSeries.HEADER_SIZE + CodeSeries.PART_SIZE)))
        assertEquals(0, collector.needed)

        val first = checkNotNull(CodeSeries.of(content(5_000), random))
        val content = content(900)
        val second = checkNotNull(CodeSeries.of(content, random))
        collector.add(first.code(0))
        assertNull(collector.add(second.code(0)))
        assertArrayEquals(content, collector.add(second.code(1)))
    }

    @Test
    fun `a size that no series has is refused`() {
        val code = checkNotNull(CodeSeries.of(content(10), random)).code(0)
        for (size in listOf(0, -1, Int.MAX_VALUE, CodeSeries.MAXIMUM_SIZE + 1)) {
            val changed = code.copyOf()
            java.nio.ByteBuffer.wrap(changed).putInt(CodeSeries.NAME.size + Int.SIZE_BYTES, size)
            assertNull(CodeCollector().add(changed))
        }
    }

    @Test
    fun `too much is for a file`() {
        assertNull(CodeSeries.of(ByteArray(0)))
        assertNull(CodeSeries.of(ByteArray(CodeSeries.MAXIMUM_SIZE + 1)))
    }

    @Test
    fun `a code keeps each byte on its way through the camera`() {
        val code = checkNotNull(CodeSeries.of(content(3_000), random)).code(9)
        val picture = checkNotNull(QrCode.of(code))
        // NB: As a screen shows it: fields of a few pixels, with paper around them.
        val scale = 4
        val size = (picture.size + 8) * scale
        val pixels = IntArray(size * size) {
            val x = it % size / scale - 4
            val y = it / size / scale - 4
            val isDark = x in 0 until picture.size && y in 0 until picture.size && picture.isDark(x, y)
            if (isDark) 0xff000000.toInt() else 0xffffffff.toInt()
        }
        val read = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(size, size, pixels))))
        val segments = read.resultMetadata[ResultMetadataType.BYTE_SEGMENTS] as List<*>
        assertArrayEquals(code, segments.filterIsInstance<ByteArray>().reduce(ByteArray::plus))
    }

    @Test
    fun `the history comes along, without what is no page`() {
        val pages = listOf(HistoryEntry("https://example.com/", "Example", 1_000, 3), HistoryEntry("https://example.org/", "", 2_000))
        val luggage = Luggage(history = pages + HistoryEntry("javascript:alert(1)", "No", 3_000))
        val bytes = luggage.toBytes()
        assertEquals(pages, Luggage.fromBytes(bytes)?.history)
        assertEquals(pages, Luggage.fromBytes(luggage.toJson().encodeToByteArray())?.history)
        assertNotNull(Luggage.fromBytes("""{"credentials": {"accounts": []}}""".encodeToByteArray()))
        assertNull(Luggage.fromBytes(bytes.copyOf(bytes.size / 2)))
    }
}
