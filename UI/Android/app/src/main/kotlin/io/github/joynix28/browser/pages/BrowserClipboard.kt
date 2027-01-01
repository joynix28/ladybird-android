package io.github.joynix28.browser.pages

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.view.textclassifier.TextClassifier
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Question

/** Shares the clipboard of the system with the pages. */
class BrowserClipboard(private val context: Context, private val commands: EngineCommands) {
    private val clipboard = context.getSystemService(ClipboardManager::class.java)

    fun handle(event: EngineEvent) {
        if (event !is EngineEvent.ClipboardSet) return
        val text = event.text ?: return
        copy(text, event.html)
    }

    fun copy(text: String, html: String? = null, isSensitive: Boolean = false) {
        val clip = if (html != null) ClipData.newHtmlText("", text, html) else ClipData.newPlainText("", text)
        if (isSensitive) {
            val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ClipDescription.EXTRA_IS_SENSITIVE
            } else {
                "android.content.extra.IS_SENSITIVE"
            }
            clip.description.extras = PersistableBundle().apply { putBoolean(key, true) }
        }
        clipboard.setPrimaryClip(clip)
    }

    fun answer(question: Question.ReadClipboard) {
        val item = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        commands.answer(question, item?.coerceToText(context)?.toString(), item?.htmlText)
    }

    /** Whether there is an address to offer. This asks for the kind of the content alone, which the system allows. */
    val hasAddress: Boolean
        get() = clipboard.primaryClipDescription?.let { description ->
            description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) &&
                description.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE &&
                description.getConfidenceScore(TextClassifier.TYPE_URL) > MINIMUM_CONFIDENCE
        } ?: false

    fun text(): String? = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

    private companion object {
        const val MINIMUM_CONFIDENCE = 0.7f
    }
}
