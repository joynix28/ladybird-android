// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.reader

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.joynix28.browser.reader.ReaderArticle.Block
import io.github.joynix28.browser.reader.ReaderArticle.Span
import java.util.Locale

/** Reads an article out loud with the voice of the device, and tells which part of it that is at. */
@Stable
class ArticleSpeaker(private val context: Context) {
    private var engine: TextToSpeech? = null

    var isSpeaking by mutableStateOf(false)
        private set

    /** The part that is being read, by its place among [ReaderArticle.blocks]. */
    var block by mutableStateOf<Int?>(null)
        private set

    fun speak(article: ReaderArticle) {
        isSpeaking = true
        val ready = engine
        if (ready != null) return speak(ready, article)
        engine = TextToSpeech(context) { status ->
            val made = engine
            if (status == TextToSpeech.SUCCESS && made != null) speak(made, article) else isSpeaking = false
        }
    }

    private fun speak(engine: TextToSpeech, article: ReaderArticle) {
        val language = article.language?.let(Locale::forLanguageTag) ?: Locale.getDefault()
        if (engine.isLanguageAvailable(language) >= TextToSpeech.LANG_AVAILABLE) engine.language = language
        val last = article.blocks.indexOfLast { textOf(it).isNotBlank() }
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(id: String) {
                    block = id.toIntOrNull()
                }

                override fun onDone(id: String) {
                    if (id.toIntOrNull() == last) finish()
                }

                @Deprecated("The system still calls this one", ReplaceWith("onError(id, 0)"))
                override fun onError(id: String) = finish()

                override fun onError(id: String, errorCode: Int) = finish()
            },
        )
        engine.stop()
        article.blocks.forEachIndexed { index, block ->
            textOf(block).chunked(TextToSpeech.getMaxSpeechInputLength() - 1).filter(String::isNotBlank).forEach { text ->
                engine.speak(text, TextToSpeech.QUEUE_ADD, null, index.toString())
            }
        }
        if (last < 0) finish()
    }

    private fun finish() {
        isSpeaking = false
        block = null
    }

    fun stop() {
        engine?.stop()
        finish()
    }

    fun close() {
        stop()
        engine?.shutdown()
        engine = null
    }

    private companion object {
        fun textOf(block: Block): String = when (block) {
            is Block.Heading -> block.text
            is Block.Paragraph -> textOf(block.spans)
            is Block.ListItem -> textOf(block.spans)
            is Block.Quote -> textOf(block.spans)
            // Code makes no sense to the ear.
            is Block.Code -> ""
            is Block.Picture -> block.description
        }

        fun textOf(spans: List<Span>): String = spans.joinToString("") { it.text }
    }
}
