// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.page

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeProvider
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.engine.InputMethodState
import io.github.joynix28.browser.engine.PageInput
import io.github.joynix28.browser.engine.PageInput.ScrollPhase
import io.github.joynix28.browser.engine.PageInput.Touch
import io.github.joynix28.browser.engine.PageInput.TouchAnswer
import io.github.joynix28.browser.engine.PageNode
import io.github.joynix28.browser.engine.Viewport

/** The area of the window that the engine draws the page of the selected tab into, and that the user touches it in. */
@SuppressLint("ViewConstructor")
class PageView(
    context: Context,
    private val engine: Engine,
    private val window: Int,
    private val onViewportChanged: (Viewport) -> Unit,
) : SurfaceView(context), SurfaceHolder.Callback, Engine.TouchListener {
    interface Listener {
        fun onLongPress(x: Float, y: Float): Boolean

        fun onSelectText(touch: Touch, x: Float, y: Float)

        fun onPull(distance: Float)

        fun onPullEnd(isCanceled: Boolean)

        fun onScroll(deltaY: Float)

        /** The page rests where it is. */
        fun onScrollEnd()
    }

    var listener: Listener? = null

    /** Whether what the view is in never gets a finger that came down on the page, as to move the page out of the way. */
    var keepsTouches = false

    private val handler = Handler(Looper.getMainLooper())
    private val longPressTimeout: Runnable = Runnable { gestures.onLongPressTimeout() }
    private val rest: Runnable = Runnable { listener?.onScrollEnd() }

    private val gestures: PageGestures = PageGestures(
        input = PageInput.ToEngine,
        touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        listener = object : PageGestures.Listener {
            override fun onLongPress(x: Float, y: Float): Boolean {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                return listener?.onLongPress(x, y) ?: false
            }

            override fun onDragAfterLongPress(touch: Touch, x: Float, y: Float) {
                listener?.onSelectText(touch, x, y)
            }

            override fun onPull(distance: Float) {
                listener?.onPull(distance)
            }

            override fun onPullEnd(isCanceled: Boolean) {
                listener?.onPullEnd(isCanceled)
            }

            override fun onScroll(deltaY: Float) {
                removeCallbacks(rest)
                listener?.onScroll(deltaY)
            }

            override fun onScrollEnd() {
                // NB: The engine does not tell when a page that goes on by itself stops.
                val timeToRest = (gestures.timeToRest(SystemClock.uptimeMillis())).coerceAtLeast(SHORTEST_REST_IN_MILLISECONDS)
                postDelayed(rest, timeToRest)
            }

            override fun startLongPressTimer() {
                postDelayed(longPressTimeout, ViewConfiguration.getLongPressTimeout().toLong())
            }

            override fun stopLongPressTimer() {
                removeCallbacks(longPressTimeout)
            }

            override fun delay(milliseconds: Long, action: () -> Unit) {
                handler.postDelayed(action, GESTURES, milliseconds)
            }

            override fun cancelDelayed() = handler.removeCallbacksAndMessages(GESTURES)
        },
    )

    private val accessibility = PageAccessibility(this, engine.commands)
    private var inputMethodState = InputMethodState()
    private var inputConnection: PageInputConnection? = null

    /** How many pixels of the screen there are for one that the page is measured in. */
    var pixelRatio: Float
        get() = gestures.pixelRatio
        set(value) {
            gestures.pixelRatio = value
        }

    /** The view of the engine that the page is in. */
    var viewId: Long? = null
        set(value) {
            if (field == value) return
            field = value
            gestures.viewId = value
            accessibility.viewId = value
            onInputMethodChanged(InputMethodState())
        }

    init {
        holder.addCallback(this)
        isFocusable = true
        isFocusableInTouchMode = true
        // The frames have the color of the page where it has none of its own, so nothing shows through.
        setZOrderOnTop(false)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        engine.addTouchListener(this)
    }

    override fun onDetachedFromWindow() {
        engine.removeTouchListener(this)
        gestures.cancel()
        super.onDetachedFromWindow()
    }

    // --- The surface

    override fun surfaceCreated(holder: SurfaceHolder) = engine.setSurface(window, holder.surface)

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        val framesPerSecond = display?.refreshRate ?: 60f
        holder.surface.setFrameRate(framesPerSecond, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
        onViewportChanged(Viewport(width, height, resources.displayMetrics.density.toDouble(), framesPerSecond))
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) = engine.setSurface(window, null)

    // --- Touch, mouse and keys

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            requestFocus()
            if (keepsTouches) parent.requestDisallowInterceptTouchEvent(true)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_UP -> {
                accessibility.followMovement()
                // A tap on the field that has the focus already changes nothing for the page. It takes the focus away from
                // the field soon enough if the tap was anywhere else.
                val isTap = event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
                if (isTap && !isKeyboardWanted) postDelayed(showKeyboardAgain, TIME_TO_LOSE_FOCUS_IN_MILLISECONDS)
            }
            MotionEvent.ACTION_DOWN -> removeCallbacks(showKeyboardAgain)
        }
        return gestures.onTouchEvent(event)
    }

    override fun onTouchHandled(viewId: Long, action: Int, answer: TouchAnswer) =
        gestures.onTouchHandled(viewId, action, answer)

    /** The wheel of a mouse, or a touchpad. */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val viewId = viewId
        if (viewId == null || !event.isFromSource(InputDevice.SOURCE_CLASS_POINTER) ||
            event.actionMasked != MotionEvent.ACTION_SCROLL
        ) {
            return super.onGenericMotionEvent(event)
        }
        val configuration = ViewConfiguration.get(context)
        PageInput.ToEngine.scroll(
            viewId,
            event.x,
            event.y,
            event.getAxisValue(MotionEvent.AXIS_HSCROLL) * configuration.scaledHorizontalScrollFactor / pixelRatio,
            -event.getAxisValue(MotionEvent.AXIS_VSCROLL) * configuration.scaledVerticalScrollFactor / pixelRatio,
            ScrollPhase.None,
        )
        accessibility.followMovement()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = sendKey(event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = sendKey(event) || super.onKeyUp(keyCode, event)

    private fun sendKey(event: KeyEvent): Boolean {
        val viewId = viewId ?: return false
        return PageInputConnection.sendKey(engine.commands, viewId, event)
    }

    // --- The keyboard of the system

    /** Whether the user wants to type into the field that has the focus, and did not put the keyboard away. */
    private var isKeyboardWanted = false
    private var isKeyboardShown = false
    private val showKeyboardAgain = Runnable { if (inputMethodState.isEnabled) showKeyboard() }

    override fun onCheckIsTextEditor(): Boolean = inputMethodState.isEnabled && isKeyboardWanted

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val isShown = insets.isVisible(WindowInsets.Type.ime())
        // NB: The system shows the keyboard for a field again whenever the window gets the focus back, as after a menu.
        if (isKeyboardShown && !isShown && hasWindowFocus()) isKeyboardWanted = false
        isKeyboardShown = isShown
        return super.onApplyWindowInsets(insets)
    }

    private fun showKeyboard() {
        val wasWanted = isKeyboardWanted
        isKeyboardWanted = true
        requestFocus()
        val inputMethodManager = context.getSystemService(InputMethodManager::class.java)
        if (!wasWanted) inputMethodManager.restartInput(this)
        inputMethodManager.showSoftInput(this, 0)
    }

    /** Something else covers the page. */
    fun putKeyboardAway() {
        isKeyboardWanted = false
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val viewId = viewId
        if (!onCheckIsTextEditor() || viewId == null) return null
        PageInputConnection.describe(inputMethodState, outAttrs)
        return PageInputConnection(this, viewId, engine.commands, inputMethodState).also { inputConnection = it }
    }

    fun onInputMethodChanged(state: InputMethodState) {
        val previous = inputMethodState
        inputMethodState = state
        val inputMethodManager = context.getSystemService(InputMethodManager::class.java)
        val isSameField = previous.isEnabled == state.isEnabled && previous.mode == state.mode &&
            previous.isSensitive == state.isSensitive
        if (isSameField) {
            inputConnection?.update(state)
            return
        }
        inputConnection = null
        isKeyboardWanted = state.isEnabled
        inputMethodManager.restartInput(this)
        if (state.isEnabled && state.mode != InputMethodState.Mode.None) {
            showKeyboard()
        } else if (previous.isEnabled) {
            inputMethodManager.hideSoftInputFromWindow(windowToken, 0)
        }
    }

    // --- Accessibility

    val isAccessibilityNeeded: Boolean
        get() = context.getSystemService(AccessibilityManager::class.java).isEnabled

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = accessibility

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.onHover(event) || super.dispatchHoverEvent(event)

    fun onAccessibilityTree(nodes: List<PageNode>) = accessibility.setNodes(nodes)

    fun onAccessibilityTreeChanged() = accessibility.requestNodes()

    private companion object {
        /** What the gestures wait for, among all that there is to wait for. */
        val GESTURES = Any()
        const val TIME_TO_LOSE_FOCUS_IN_MILLISECONDS = 250L
        const val SHORTEST_REST_IN_MILLISECONDS = 120L
    }
}
