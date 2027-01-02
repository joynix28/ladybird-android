// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import android.util.Base64

/** A page that shows at a glance whether pages get to the screen. It has a picture that moves, as WebGL pages and videos do. */
object TrialPage {
    private const val PREFIX = "data:text/html;charset=utf-8;base64,"

    fun url(text: String): String {
        val page = """
            <!doctype html>
            <meta name="viewport" content="width=device-width">
            <title>Lagon</title>
            <style>
              html { background: linear-gradient(#00465e, #009fa8 60%, #86ebdc); color: white; font: 600 28px/1.3 sans-serif; height: 100% }
              body { margin: 0; padding: 15vh 24px 0 }
              div { width: 64px; height: 64px; border-radius: 24px 18px 26px 20px; background: #ffe3a8; animation: sway 2s ease-in-out infinite alternate }
              @keyframes sway { to { transform: translateX(60vw) rotate(1turn) } }
            </style>
            <div></div><p>${text.replace("&", "&amp;").replace("<", "&lt;")}</p>
        """.trimIndent()
        return PREFIX + Base64.encodeToString(page.encodeToByteArray(), Base64.NO_WRAP)
    }

    fun isOne(url: String): Boolean = url.startsWith(PREFIX)
}
