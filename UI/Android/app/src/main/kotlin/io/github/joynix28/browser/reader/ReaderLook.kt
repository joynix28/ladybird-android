// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.reader

import kotlinx.serialization.Serializable

enum class ReaderFont { Sans, Serif, Legible }

/** What the text is on. */
enum class ReaderPaper { Browser, Light, Sepia, Dark, Black }

/** How the text of a page looks in the mode for reading. */
@Serializable
data class ReaderLook(
    val sizePercent: Int = 100,
    val spacingPercent: Int = 100,
    val font: ReaderFont = ReaderFont.Sans,
    val paper: ReaderPaper = ReaderPaper.Browser,
) {
    companion object {
        val SIZES: IntProgression = 70..220 step 10
        val SPACINGS: IntProgression = 80..180 step 10
    }
}
