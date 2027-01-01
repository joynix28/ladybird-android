package io.github.joynix28.browser.ui.page

import org.junit.Assert.assertEquals
import org.junit.Test

class PageEdgesTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    @Test
    fun `an edge has the color that most of it has`() {
        assertEquals(white, PageEdges.colorOf(intArrayOf(white, black, white, white)))
        assertEquals(black, PageEdges.colorOf(intArrayOf(black, 0, 0, white)))
    }

    @Test
    fun `colors that look the same count together`() {
        assertEquals(0xFF202122.toInt(), PageEdges.colorOf(intArrayOf(0xFF202021.toInt(), 0xFF202122.toInt(), 0xFF212121.toInt(), white, white)))
    }

    @Test
    fun `an edge of nothing is black`() = assertEquals(black, PageEdges.colorOf(IntArray(0)))
}
