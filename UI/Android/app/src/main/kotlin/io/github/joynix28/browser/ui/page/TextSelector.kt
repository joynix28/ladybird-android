package io.github.joynix28.browser.ui.page

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.ContextMenu
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.InputMethodState
import io.github.joynix28.browser.engine.PageInput
import io.github.joynix28.browser.engine.SelectionEnd
import io.github.joynix28.browser.engine.TextSelection
import kotlinx.serialization.json.add
import kotlin.math.roundToInt

/**
 * What is selected on a page, and what the finger does about it: a long press takes a word, the finger goes on from there,
 * and each end can be moved later on.
 */
@Stable
class TextSelector(private val commands: EngineCommands) {
    /** A finger that stayed where it was, until it is gone. */
    private class Press(val viewId: Long, val x: Float, val y: Float) {
        var lastX = x
        var lastY = y
        var isLifted = false
        var isSelecting = false
        var hasMoved = false
    }

    private var press: Press? = null

    /** Gets the text that is selected, once the engine tells it. */
    private var textRequest: ((String) -> Unit)? = null

    /** Where the ends are, as the engine last told. */
    var selection by mutableStateOf<TextSelection?>(null)
        private set

    /** Whether the text is one that the user can change. */
    var isEditable by mutableStateOf(false)
        private set

    /** Whether the user asked for what there is to do with the text, which a page that selects text by itself does not. */
    var isWanted by mutableStateOf(false)
        private set

    /** Whether a finger moves something, so that the buttons would be in its way. */
    var isMoving by mutableStateOf(false)
        private set

    /** Where the finger was, for a field without any text to select. */
    var pressedAt by mutableStateOf(IntOffset.Zero)
        private set

    fun onLongPress(viewId: Long, x: Float, y: Float) {
        press = Press(viewId, x, y)
        pressedAt = IntOffset(x.roundToInt(), y.roundToInt())
        // The engine tells what is there, from which it follows what the finger is for.
        commands.openContextMenu(viewId, x, y)
    }

    fun onDrag(touch: PageInput.Touch, x: Float, y: Float) {
        val press = press ?: return
        press.lastX = x
        press.lastY = y
        press.hasMoved = press.hasMoved || touch == PageInput.Touch.Move
        if (press.isSelecting) commands.selectText(press.viewId, touch, x, y)
        if (touch != PageInput.Touch.Move) {
            press.isLifted = true
            if (press.isSelecting) finish(press)
        }
    }

    /** The engine told what is under the finger. Returns whether that is text, so that no menu is needed. */
    fun onMenu(viewId: Long, menu: ContextMenu): Boolean {
        textRequest?.let { request ->
            textRequest = null
            menu.selectedText?.let(request)
            return true
        }
        val press = press?.takeIf { it.viewId == viewId } ?: return false
        if (menu.linkUrl != null || menu.resourceUrl != null || menu.media != null) {
            this.press = null
            return false
        }
        isEditable = menu.isEditable
        isWanted = true
        if (menu.selectedText != null) {
            finish(press)
            return true
        }
        press.isSelecting = true
        isMoving = true
        commands.selectText(viewId, PageInput.Touch.Down, press.x, press.y)
        if (press.hasMoved) commands.selectText(viewId, PageInput.Touch.Move, press.lastX, press.lastY)
        if (press.isLifted) {
            commands.selectText(viewId, PageInput.Touch.Up, press.lastX, press.lastY)
            finish(press)
        }
        return true
    }

    private fun finish(press: Press) {
        this.press = null
        isMoving = false
        commands.requestSelection(press.viewId)
    }

    fun onState(state: InputMethodState) {
        selection = state.selection
        // NB: A field without text keeps the button to paste, as there is nothing to select in it.
        if (state.selection == null && !(isEditable && state.isEnabled && state.textBefore.isEmpty() && state.textAfter.isEmpty())) {
            if (press == null) clear()
        }
    }

    /** Moves one end to where the finger is. */
    fun moveHandle(viewId: Long, handle: EngineCommands.SelectionHandle, x: Float, y: Float) {
        isMoving = true
        commands.moveSelectionHandle(viewId, handle, x, y)
    }

    fun endHandle(viewId: Long) {
        isMoving = false
        commands.requestSelection(viewId)
    }

    /** The page moves under what is on top of it. */
    fun setScrolling(viewId: Long, isScrolling: Boolean) {
        if (!isWanted) return
        isMoving = isScrolling
        if (!isScrolling) commands.requestSelection(viewId)
    }

    /** Has the engine tell the text that is selected. */
    fun withText(viewId: Long, use: (String) -> Unit) {
        val start = selection?.start ?: return
        textRequest = use
        commands.openContextMenu(viewId, start.x + 2f, start.y + start.height / 2f)
    }

    fun clear() {
        isWanted = false
        isMoving = false
        isEditable = false
        selection = null
        textRequest = null
    }
}

/** What to do with the text, each in the order of the buttons. */
enum class TextAction(@param:StringRes val label: Int) {
    Cut(R.string.action_cut),
    Copy(R.string.action_copy),
    Paste(R.string.action_paste),
    SelectAll(R.string.action_select_all),
    Share(R.string.action_share),
    Search(R.string.action_search),
}

/** The two ends of the selection, each with a handle for the finger, and the buttons of the system next to them. */
@Composable
fun SelectionOverlay(selector: TextSelector, viewId: Long, view: View, onAction: (TextAction) -> Unit, onSend: (Intent, String) -> Unit) {
    if (!selector.isWanted) return
    val selection = selector.selection
    val isMoving = selector.isMoving
    if (selection != null && !isMoving) {
        Handle(selector, viewId, EngineCommands.SelectionHandle.Start, selection.start)
        Handle(selector, viewId, EngineCommands.SelectionHandle.End, selection.end)
    } else if (selection != null) {
        // The one that the finger has stays there, as it would lose the finger otherwise.
        Handle(selector, viewId, EngineCommands.SelectionHandle.Start, selection.start)
        Handle(selector, viewId, EngineCommands.SelectionHandle.End, selection.end)
    }
    val area = remember(selection, selector.pressedAt) { areaOf(selection, selector.pressedAt) }
    if (!isMoving) TextButtons(view, area, selector.isEditable, selection != null, onAction, onSend, selector::clear)
}

private fun areaOf(selection: TextSelection?, pressedAt: IntOffset): Rect {
    if (selection == null) return Rect(pressedAt.x - 1, pressedAt.y - 1, pressedAt.x + 1, pressedAt.y + 1)
    val (start, end) = selection
    val isOneLine = start.y == end.y
    return Rect(
        if (isOneLine) minOf(start.x, end.x) else 0,
        minOf(start.y, end.y),
        if (isOneLine) maxOf(start.x, end.x) else Int.MAX_VALUE,
        maxOf(start.bottom, end.bottom),
    )
}

@Composable
private fun Handle(selector: TextSelector, viewId: Long, handle: EngineCommands.SelectionHandle, end: SelectionEnd) {
    val isStart = handle == EngineCommands.SelectionHandle.Start
    val color = MaterialTheme.colorScheme.primary
    val current by rememberUpdatedState(end)
    val size = HANDLE_SIZE
    val label = stringResource(if (isStart) R.string.selection_start else R.string.selection_end)
    Box(
        Modifier
            .offset {
                val reach = TOUCH_MARGIN.roundToPx()
                IntOffset(end.x - (if (isStart) size.roundToPx() else 0) - reach, end.bottom)
            }
            .size(size + TOUCH_MARGIN * 2, size + TOUCH_MARGIN)
            .semantics { contentDescription = label }
            .testTag(if (isStart) "selection_start" else "selection_end")
            .pointerInput(viewId, handle) {
                var position = Offset.Zero
                var isTaken = false
                detectDragGestures(
                    onDragStart = {
                        // The finger is below the text, and moves the middle of its line.
                        position = Offset(current.x.toFloat(), current.y + current.height / 2f)
                        isTaken = false
                    },
                    onDragEnd = { selector.endHandle(viewId) },
                    onDragCancel = { selector.endHandle(viewId) },
                ) { change, amount ->
                    change.consume()
                    position += amount
                    selector.moveHandle(viewId, if (isTaken) EngineCommands.SelectionHandle.Moving else handle, position.x, position.y)
                    isTaken = true
                }
            },
    ) {
        Canvas(Modifier.padding(start = TOUCH_MARGIN).size(size)) {
            val radius = this.size.width / 2
            drawCircle(color, radius, Offset(radius, radius))
            // The corner that points at the text.
            drawRect(color, if (isStart) Offset(radius, 0f) else Offset.Zero, Size(radius, radius))
        }
    }
}

private val HANDLE_SIZE = 22.dp
private val TOUCH_MARGIN = 14.dp

/** The small bar of the system with what there is to do with text. */
@Composable
private fun TextButtons(
    view: View,
    area: Rect,
    isEditable: Boolean,
    hasText: Boolean,
    onAction: (TextAction) -> Unit,
    onSend: (Intent, String) -> Unit,
    onClose: () -> Unit,
) {
    val currentArea by rememberUpdatedState(area)
    val act by rememberUpdatedState(onAction)
    val send by rememberUpdatedState(onSend)
    DisposableEffect(view, isEditable, hasText) {
        var isReplaced = false
        val actions = TextAction.entries.filter { action ->
            when (action) {
                TextAction.Cut -> isEditable && hasText
                TextAction.Paste -> isEditable
                TextAction.SelectAll -> true
                else -> hasText
            }
        }
        val others = if (hasText) applicationsForText(view.context) else emptyList()
        val mode = view.startActionMode(
            object : ActionMode.Callback2() {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    actions.forEach { action -> menu.add(Menu.NONE, action.ordinal, action.ordinal, action.label) }
                    others.forEachIndexed { index, (name, _) -> menu.add(Menu.NONE, FIRST_APPLICATION + index, FIRST_APPLICATION + index, name) }
                    return true
                }

                override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false

                override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                    val action = TextAction.entries.getOrNull(item.itemId)
                    if (action != null) {
                        act(action)
                    } else {
                        val (name, intent) = others.getOrNull(item.itemId - FIRST_APPLICATION) ?: return false
                        send(intent, name)
                    }
                    return true
                }

                override fun onDestroyActionMode(mode: ActionMode) {
                    if (!isReplaced) onClose()
                }

                override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
                    outRect.set(currentArea)
                    if (outRect.right == Int.MAX_VALUE) outRect.right = view.width
                }
            },
            ActionMode.TYPE_FLOATING,
        )
        onDispose {
            isReplaced = true
            mode?.finish()
        }
    }
}

private const val FIRST_APPLICATION = 100
private const val MAXIMUM_APPLICATIONS = 4

/** What other applications do with text, such as to translate it. */
private fun applicationsForText(context: Context): List<Pair<String, Intent>> {
    val intent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
    return context.packageManager.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != context.packageName && it.activityInfo.exported }
        .take(MAXIMUM_APPLICATIONS)
        .map { found ->
            found.loadLabel(context.packageManager).toString() to
                Intent(intent).setClassName(found.activityInfo.packageName, found.activityInfo.name).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        }
}
