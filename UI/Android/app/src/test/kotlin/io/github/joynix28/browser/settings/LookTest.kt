package io.github.joynix28.browser.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import java.util.zip.Deflater

class LookTest {
    @Test
    fun `every preset is read as it was written`() = LookPreset.entries.forEach { preset ->
        assertEquals(preset.name, preset.look, Look.fromJson(preset.look.toJson()))
        assertEquals(preset.name, preset.look, Look.fromCode(preset.look.toCode()))
    }

    @Test
    fun `a look of a later version keeps what this one knows`() {
        val look = Look.fromJson("""{"accent":"Pink","corners":"Hexagonal","tabs":{"layout":"Spiral","columns":3},"sound":"loud"}""")
        assertEquals(Look(accent = Accent.Pink, tabs = TabsLook(columns = 3)), look)
    }

    @Test
    fun `what is not a look is none`() = listOf("", "null", "[]", "{", "\"Pink\"", "{\"tabs\":4}").forEach {
        assertNull(it, Look.fromJson(it))
    }

    @Test
    fun `the menu cannot be lost`() {
        val withoutMenu = Look.fromJson("""{"toolbar":{"before":[],"after":[]}}""")
        assertEquals(listOf(ToolbarButton.Menu), withoutMenu?.toolbar?.buttons)
        val full = Look.fromJson("""{"toolbar":{"before":["Back"],"after":["Home","Tabs","Share","Find","Menu","NewTab"]}}""")
        assertTrue(ToolbarButton.Menu in full!!.toolbar.buttons)
    }

    @Test
    fun `no button is there twice`() {
        val look = Look.fromJson("""{"toolbar":{"before":["Back","Back","Menu"],"after":["Menu","Back","Tabs"]}}""")
        assertEquals(listOf(ToolbarButton.Back, ToolbarButton.Menu), look?.toolbar?.before)
        assertEquals(listOf(ToolbarButton.Tabs), look?.toolbar?.after)
    }

    @Test
    fun `sizes stay within what can be used`() {
        val look = Look.fromJson("""{"tabs":{"columns":900},"newTab":{"iconSize":-3,"greeting":"${"a".repeat(500)}"}}""")!!
        assertEquals(Look.MAXIMUM_COLUMNS, look.tabs.columns)
        assertEquals(NewTabLook.ICON_SIZES.first, look.newTab.iconSize)
        assertEquals(Look.MAXIMUM_GREETING_LENGTH, look.newTab.greeting.length)
    }

    @Test
    fun `a color of the user is never transparent`() =
        assertEquals(0xFF112233.toInt(), Look.fromJson("""{"accent":"Custom","customAccent":1122867}""")?.accentColor)

    @Test
    fun `a code is found within a message`() {
        val look = LookPreset.Candy.look
        assertEquals(look, Look.fromCode("My style: ${look.toCode()} — try it!"))
    }

    @Test
    fun `what someone else made up is not a look`() = listOf(
        "",
        "elytre-look:",
        "elytre-look:!!!!",
        "elytre-look:AAAA",
        "elytre-look:" + "A".repeat(7999),
        "elytre-look:" + codeOf("not JSON"),
        "elytre-look:" + codeOf("""{"accent":4,"tabs":[]}"""),
    ).forEach { assertNull(it.take(40), Look.fromCode(it)) }

    @Test
    fun `a code that stands for too much is refused`() =
        assertNull(Look.fromCode("elytre-look:" + codeOf("""{"newTab":{"greeting":"${"a".repeat(4_000_000)}"}}""")))

    @Test
    fun `a code stays short enough to send`() = LookPreset.entries.forEach {
        assertTrue("${it.name}: ${it.look.toCode().length}", it.look.toCode().length < 400)
        assertNotNull(Look.fromCode(it.look.toCode()))
    }

    private fun codeOf(text: String): String {
        val output = ByteArray(64 * 1024)
        val size = Deflater().run {
            setInput(text.toByteArray())
            finish()
            deflate(output).also { end() }
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(output.copyOf(size))
    }
}
