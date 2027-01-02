// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    private val base = "https://github.com/$PROJECT/releases/download"
    private val sha256 = "ab".repeat(32)

    private fun release(vararg urls: String, prerelease: Boolean = true, draft: Boolean = false) = """
        {"name": "Beta 12", "tag_name": "beta-12", "body": " New look ", "draft": $draft, "prerelease": $prerelease, "assets": [
            ${urls.joinToString { """{"name": "${it.substringAfterLast('/')}", "browser_download_url": "$it"}""" }}
        ]}
    """

    private fun manifest(name: String = "browser.apk", abi: String = "universal", size: Long = 10, hash: String = sha256) =
        """{"versionCode": 15, "versionName": "0.1.0-dev.15", "files": [
            {"name": "$name", "abi": "$abi", "size": $size, "sha256": "$hash"}]}"""

    @Test
    fun `a release names what it brings and where its files are`() {
        val release = Release.parseAll("[${release("$base/beta-12/update.json", "$base/beta-12/browser.apk")}]").single()
        assertEquals("Beta 12", release.title)
        assertEquals("New look", release.notes)
        assertTrue(release.isBeta)
        assertEquals("$base/beta-12/update.json", release.manifestUrl)
        assertEquals("$base/beta-12/browser.apk", release.urlOf(UpdateFile("browser.apk", "universal", 10, sha256)))
    }

    @Test
    fun `files from elsewhere do not count`() {
        val urls = listOf(
            "http://github.com/$PROJECT/releases/download/beta-12/update.json",
            "https://github.com.evil.example/$PROJECT/releases/download/beta-12/update.json",
            "https://github.com/someone/else/releases/download/beta-12/update.json",
            "https://evil.example/update.json",
        )
        for (url in urls) assertNull(url, Release.parseAll("[${release(url)}]").single().manifestUrl)
    }

    @Test
    fun `drafts do not count, and neither does anything that is no list`() {
        assertTrue(Release.parseAll("[${release(draft = true)}]").isEmpty())
        for (text in listOf("", "{}", "[", "[3, null, \"a\"]", "{\"message\": \"API rate limit exceeded\"}")) {
            assertEquals(text, emptyList<Release>(), Release.parseAll(text))
        }
    }

    @Test
    fun `a device gets the file that is made for it, or else the one for all`() {
        val files = listOf(
            UpdateFile("all.apk", "universal", 3, sha256),
            UpdateFile("arm.apk", "arm64-v8a", 1, sha256),
        )
        val manifest = UpdateManifest(15, "15", files)
        assertEquals("arm.apk", manifest.fileFor(listOf("arm64-v8a", "armeabi-v7a"))?.name)
        assertEquals("all.apk", manifest.fileFor(listOf("x86_64"))?.name)
        assertNull(UpdateManifest(15, "15", files.drop(1)).fileFor(listOf("x86_64")))
    }

    @Test
    fun `a description has to be complete`() {
        assertEquals(15L, UpdateManifest.parse(manifest())?.versionCode)
        for (text in listOf(
            "", "{}", "[]", "{\"versionCode\": 15, \"versionName\": \"a\", \"files\": []}", manifest(hash = "abc"), manifest(size = 0),
            manifest(size = 1L shl 40), manifest(name = "../browser.apk"), manifest(name = "browser.exe"),
        )) assertNull(text, UpdateManifest.parse(text))
    }
}
