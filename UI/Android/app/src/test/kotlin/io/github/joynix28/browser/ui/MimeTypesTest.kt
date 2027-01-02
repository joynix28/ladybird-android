// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MimeTypesTest {
    private val known = mapOf("pdf" to "application/pdf", "jpg" to "image/jpeg")

    private fun types(vararg accepted: String) = mimeTypes(accepted.toList(), known::get)

    @Test
    fun `types are passed on`() = assertEquals(listOf("image/*", "text/plain"), types("image/*", "text/plain"))

    @Test
    fun `extensions are turned into types`() = assertEquals(listOf("application/pdf", "image/jpeg"), types(".pdf", ".JPG"))

    @Test
    fun `no type is there twice`() = assertEquals(listOf("image/jpeg"), types("image/jpeg", ".jpg"))

    @Test
    fun `all files can be picked if one of the types is not known`() {
        assertEquals(listOf("*/*"), types(".pdf", ".unknownextension"))
        assertEquals(listOf("*/*"), types())
        assertEquals(listOf("*/*"), types("nonsense"))
    }
}
