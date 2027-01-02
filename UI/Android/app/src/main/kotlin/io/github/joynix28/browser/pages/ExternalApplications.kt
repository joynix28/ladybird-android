// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.Question
import java.net.URISyntaxException

/** Opens addresses that are for other applications, such as those of a phone number or of a map. */
class ExternalApplications(private val context: Context, private val commands: EngineCommands) {
    private val handlers = mutableMapOf<Long, Intent>()
    private var nextHandler = 1L

    fun answer(question: Question.ExternalHandler, mayOpen: Boolean) {
        val intent = if (mayOpen) intentFor(question.url) else null
        val target = intent?.let { context.packageManager.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY) }
        if (intent == null || target == null || target.activityInfo.packageName == context.packageName) {
            return commands.answer(question, handler = null, name = null)
        }
        val handler = nextHandler++
        handlers[handler] = intent
        commands.answer(question, handler, target.loadLabel(context.packageManager).toString())
    }

    fun answer(question: Question.ExternalLaunch) {
        val intent = handlers.remove(question.handler)
        val launched = intent != null && try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            // The activity is not for other applications.
            false
        }
        commands.answer(question, launched)
    }

    companion object {
        /** Schemes that a page must not reach other applications through, as these read files or run scripts. */
        private val refusedSchemes = setOf("file", "content", "javascript", "data", "about", "android-app", "blob")

        /**
         * What opens an address, or null if it is not for other applications.
         *
         * NB: An `intent:` address can name any component and hold any data. Only its action, its address, and the
         *     application that it is for are kept, so that a page cannot get at what other applications keep to
         *     themselves.
         */
        fun intentFor(url: String): Intent? {
            val scheme = url.substringBefore(':', "").lowercase()
            if (scheme.isEmpty() || scheme in refusedSchemes) return null
            val intent = if (scheme == "intent") {
                val parsed = try {
                    Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                } catch (_: URISyntaxException) {
                    return null
                }
                val data = parsed.data ?: return null
                if (data.scheme?.lowercase() in refusedSchemes) return null
                Intent(Intent.ACTION_VIEW, data).apply { `package` = parsed.`package` }
            } else {
                Intent(Intent.ACTION_VIEW, url.toUri())
            }
            return intent.addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
