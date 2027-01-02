// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SiteNamesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.root.resolve("names") }
    private val site = "https://films.example"

    @Test
    fun `a site keeps its name`() {
        val name = SiteNames(file).nameOf(site, isPrivate = false)
        assertEquals(name, SiteNames(file).nameOf(site, isPrivate = false))
        assertEquals(64, name.length)
        assertFalse(name.contains("films"))
    }

    @Test
    fun `no two sites have the same name`() {
        val names = SiteNames(file)
        assertNotEquals(names.nameOf(site, false), names.nameOf("https://series.example", false))
    }

    @Test
    fun `another device has other names`() {
        val name = SiteNames(file).nameOf(site, false)
        assertNotEquals(name, SiteNames(folder.root.resolve("others")).nameOf(site, false))
    }

    @Test
    fun `private tabs have names of their own, which are not kept`() {
        val names = SiteNames(file)
        val name = names.nameOf(site, isPrivate = true)
        assertEquals(name, names.nameOf(site, isPrivate = true))
        assertNotEquals(name, names.nameOf(site, isPrivate = false))
        assertNotEquals(name, SiteNames(file).nameOf(site, isPrivate = true))
    }

    @Test
    fun `a secret that was cut short is replaced`() {
        file.writeBytes(byteArrayOf(1, 2, 3))
        SiteNames(file).nameOf(site, false)
        assertEquals(32, file.length())
    }
}
