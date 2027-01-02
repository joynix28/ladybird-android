// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import org.junit.Assert.assertEquals
import org.junit.Test

class SiteCertificateTest {
    @Test
    fun `the parts of a name are told apart`() {
        val parts = SiteCertificate.partsOf("CN=www.example.com,O=Example\\, Inc.,L=Paris,C=FR")
        assertEquals(mapOf("CN" to "www.example.com", "O" to "Example, Inc.", "L" to "Paris", "C" to "FR"), parts)
    }

    @Test
    fun `quotes keep a name together`() {
        assertEquals("One + Two, Three", SiteCertificate.partsOf("O=\"One + Two, Three\",C=FR")["O"])
    }

    @Test
    fun `several names in one are told apart`() {
        assertEquals(mapOf("CN" to "a", "OU" to "b"), SiteCertificate.partsOf("cn=a+ou=b"))
    }

    @Test
    fun `what is no name has no parts`() {
        assertEquals(emptyMap<String, String>(), SiteCertificate.partsOf(""))
        assertEquals(emptyMap<String, String>(), SiteCertificate.partsOf("\\"))
    }
}
