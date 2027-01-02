// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.page

import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.Selection
import android.text.SpannableStringBuilder
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.InputMethodState

/**
 * Lets a keyboard of the system type into the field of a page that has the focus.
 *
 * The keyboard reads the text from a copy here, as it cannot wait for the engine. The engine tells of each change, which
 * the copy then follows.
 */
class PageInputConnection(
    private val view: View,
    private val viewId: Long,
    private val commands: EngineCommands,
    state: InputMethodState,
) : BaseInputConnection(view, true) {
    private val text = SpannableStringBuilder()

    init {
        replaceText(state)
    }

    override fun getEditable(): Editable = text

    private val composing: String
        get() {
            val start = getComposingSpanStart(text)
            val end = getComposingSpanEnd(text)
            return if (start in 0 until end) text.substring(start, end) else ""
        }

    /** The engine tells what the field holds by now. */
    fun update(state: InputMethodState) {
        // While the keyboard composes a word, the engine counts that word as not yet in the field.
        if (composing.isNotEmpty()) return
        val isCurrent = text.toString() == state.textBefore + state.textAfter &&
            Selection.getSelectionEnd(text) == state.textBefore.length
        if (isCurrent) return
        replaceText(state)
        val start = Selection.getSelectionStart(text)
        val end = Selection.getSelectionEnd(text)
        view.context.getSystemService(InputMethodManager::class.java).updateSelection(view, start, end, -1, -1)
    }

    private fun replaceText(state: InputMethodState) {
        text.replace(0, text.length, state.textBefore + state.textAfter)
        val cursor = state.textBefore.length
        val anchor = (cursor + state.anchor - state.cursor).coerceIn(0, text.length)
        Selection.setSelection(text, anchor, cursor)
    }

    override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
        // NB: Pages expect the key for a new line, as it also sends a form.
        if (text.toString() == "\n") {
            finishComposingText()
            pressKey("Enter")
            return true
        }
        commands.commit(viewId, text.toString())
        return super.commitText(text, newCursorPosition)
    }

    override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
        commands.compose(viewId, text.toString())
        return super.setComposingText(text, newCursorPosition)
    }

    override fun finishComposingText(): Boolean {
        val composed = composing
        if (composed.isNotEmpty()) commands.commit(viewId, composed)
        return super.finishComposingText()
    }

    /** The keyboard takes up a word that is there already, as to correct it. */
    override fun setComposingRegion(start: Int, end: Int): Boolean {
        finishComposingText()
        val from = minOf(start, end).coerceIn(0, text.length)
        val to = maxOf(start, end).coerceIn(0, text.length)
        if (from < to) {
            val cursor = Selection.getSelectionEnd(text)
            commands.commit(viewId, "", replacementStart = from - cursor, replacementLength = to - from)
            commands.compose(viewId, text.substring(from, to))
        }
        return super.setComposingRegion(from, to)
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        val cursor = Selection.getSelectionEnd(text)
        val before = beforeLength.coerceIn(0, cursor)
        val after = afterLength.coerceIn(0, text.length - cursor)
        if (before + after > 0) {
            commands.commit(viewId, "", replacementStart = -before, replacementLength = before + after)
        }
        return super.deleteSurroundingText(before, after)
    }

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean {
        val cursor = Selection.getSelectionEnd(text)
        val available = Character.codePointCount(text, 0, cursor)
        val from = Character.offsetByCodePoints(text, cursor, -beforeLength.coerceIn(0, available))
        val following = Character.codePointCount(text, cursor, text.length)
        val to = Character.offsetByCodePoints(text, cursor, afterLength.coerceIn(0, following))
        return deleteSurroundingText(cursor - from, to - cursor)
    }

    // FIXME: Have the engine move the caret itself. A key for each character is slow in a long text.
    override fun setSelection(start: Int, end: Int): Boolean {
        val cursor = Selection.getSelectionEnd(text)
        val distance = end.coerceIn(0, text.length) - cursor
        if (start == end && distance != 0 && kotlin.math.abs(distance) <= MAXIMUM_KEYS_FOR_CARET) {
            repeat(kotlin.math.abs(distance)) { pressKey(if (distance < 0) "ArrowLeft" else "ArrowRight") }
        }
        return super.setSelection(start, end)
    }

    override fun sendKeyEvent(event: KeyEvent): Boolean {
        sendKey(commands, viewId, event)
        return true
    }

    override fun performEditorAction(actionCode: Int): Boolean {
        finishComposingText()
        pressKey(if (actionCode == EditorInfo.IME_ACTION_NEXT) "Tab" else "Enter")
        return true
    }

    override fun performContextMenuAction(id: Int): Boolean {
        when (id) {
            android.R.id.selectAll -> commands.selectAll(viewId)
            android.R.id.cut -> commands.cut(viewId)
            android.R.id.copy -> commands.copy(viewId)
            android.R.id.paste, android.R.id.pasteAsPlainText -> commands.paste(viewId)
            else -> return super.performContextMenuAction(id)
        }
        return true
    }

    override fun performPrivateCommand(action: String?, data: Bundle?): Boolean = false

    private fun pressKey(key: String) {
        commands.key(viewId, isDown = true, key = key)
        commands.key(viewId, isDown = false, key = key)
    }

    companion object {
        private const val MAXIMUM_KEYS_FOR_CARET = 500

        /** Tells the keyboard what the field is for. */
        fun describe(state: InputMethodState, info: EditorInfo) {
            info.inputType = when (state.mode) {
                InputMethodState.Mode.Telephone -> InputType.TYPE_CLASS_PHONE
                InputMethodState.Mode.Numeric -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
                InputMethodState.Mode.Decimal ->
                    InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
                InputMethodState.Mode.Url -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                InputMethodState.Mode.Email ->
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                else ->
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT or
                        InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            // What is typed into the field of a password is neither shown nor learned by the keyboard.
            if (state.isSensitive) {
                info.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            }
            val action = when (state.mode) {
                InputMethodState.Mode.Search -> EditorInfo.IME_ACTION_SEARCH
                InputMethodState.Mode.Url -> EditorInfo.IME_ACTION_GO
                else -> EditorInfo.IME_ACTION_UNSPECIFIED
            }
            info.imeOptions = info.imeOptions or action or EditorInfo.IME_FLAG_NO_FULLSCREEN or
                EditorInfo.IME_FLAG_NO_EXTRACT_UI
            info.initialSelStart = state.textBefore.length + state.anchor - state.cursor
            info.initialSelEnd = state.textBefore.length
            info.setInitialSurroundingText(state.textBefore + state.textAfter)
        }

        /** Sends a key of a keyboard that is attached to the device, or of one that sends keys. */
        fun sendKey(commands: EngineCommands, viewId: Long, event: KeyEvent): Boolean {
            val name = keyNames[event.keyCode]
            val codePoint = event.unicodeChar.takeIf { it and KeyCharacterMapCombiningAccent == 0 } ?: 0
            if (name == null && codePoint == 0) return false
            if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return false
            commands.key(
                viewId = viewId,
                isDown = event.action == KeyEvent.ACTION_DOWN,
                key = name.orEmpty(),
                codePoint = if (name == null) codePoint else 0,
                isRepeat = event.repeatCount > 0,
                shift = event.isShiftPressed,
                control = event.isCtrlPressed,
                alt = event.isAltPressed,
            )
            return true
        }

        private const val KeyCharacterMapCombiningAccent = KeyCharacterMap.COMBINING_ACCENT

        private val keyNames = mapOf(
            KeyEvent.KEYCODE_DEL to "Backspace",
            KeyEvent.KEYCODE_FORWARD_DEL to "Delete",
            KeyEvent.KEYCODE_ENTER to "Enter",
            KeyEvent.KEYCODE_NUMPAD_ENTER to "Enter",
            KeyEvent.KEYCODE_TAB to "Tab",
            KeyEvent.KEYCODE_ESCAPE to "Escape",
            KeyEvent.KEYCODE_DPAD_LEFT to "ArrowLeft",
            KeyEvent.KEYCODE_DPAD_RIGHT to "ArrowRight",
            KeyEvent.KEYCODE_DPAD_UP to "ArrowUp",
            KeyEvent.KEYCODE_DPAD_DOWN to "ArrowDown",
            KeyEvent.KEYCODE_MOVE_HOME to "Home",
            KeyEvent.KEYCODE_MOVE_END to "End",
            KeyEvent.KEYCODE_PAGE_UP to "PageUp",
            KeyEvent.KEYCODE_PAGE_DOWN to "PageDown",
        )
    }
}
