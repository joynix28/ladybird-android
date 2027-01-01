package io.github.joynix28.browser.ui.page

import android.view.MotionEvent
import io.github.joynix28.browser.engine.PageInput
import io.github.joynix28.browser.engine.PageInput.Contact
import io.github.joynix28.browser.engine.PageInput.ScrollPhase
import io.github.joynix28.browser.engine.PageInput.Touch
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Turns what the fingers do on a page into touches, scrolls and pinches.
 *
 * A page hears of a finger first, and may keep what it does to itself, as a map does. Otherwise, a finger that moves
 * scrolls, two fingers zoom, and one that stays opens the menu of what is under it.
 *
 * @param touchSlop how far a finger has to move for it to be more than a tap, in pixels.
 */
class PageGestures(
    private val input: PageInput,
    private val touchSlop: Float,
    private val listener: Listener,
) {
    interface Listener {
        /** A finger stays where it is. Returns whether what the finger does from now on is for the listener. */
        fun onLongPress(x: Float, y: Float): Boolean

        /** What the finger of a long press does from then on. */
        fun onDragAfterLongPress(touch: Touch, x: Float, y: Float)

        /** The page cannot go further up, and the finger goes on by this much from there. */
        fun onPull(distance: Float)

        fun onPullEnd(isCanceled: Boolean)

        /** Has [PageGestures.onLongPressTimeout] called once the finger has stayed for long enough. */
        fun startLongPressTimer()

        fun stopLongPressTimer()
    }

    private sealed interface State {
        data object Idle : State

        /** A finger is down, and has not moved by much. */
        data object Pressed : State

        /** The finger moved, and the page has yet to say whether it keeps that to itself. */
        data object Deciding : State

        /** The page uses the fingers itself. */
        data object OwnedByPage : State

        data object Scrolling : State

        /** The page is at its top, and the finger pulls it further down. */
        data object Pulling : State

        data object Pinching : State

        /** A long press was for the listener. */
        data object OwnedByListener : State

        /** Nothing more happens until all fingers are gone. */
        data object Ignoring : State
    }

    /** The view of the engine that the page is in. */
    var viewId: Long? = null
        set(value) {
            if (field != value) cancel()
            field = value
        }

    private var state: State = State.Idle
    private var pointerId = 0
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var lastSpan = 0f
    private var pulledDistance = 0f
    private var hasPinched = false
    private var hasScrolled = false
    private var isDownCanceled = false

    fun onTouchEvent(event: MotionEvent): Boolean {
        val viewId = viewId ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(viewId, event)
            MotionEvent.ACTION_POINTER_DOWN -> secondFingerDown(viewId, event)
            MotionEvent.ACTION_MOVE -> move(viewId, event)
            MotionEvent.ACTION_POINTER_UP -> fingerUp(viewId, event)
            MotionEvent.ACTION_UP -> up(viewId, event)
            MotionEvent.ACTION_CANCEL -> cancel()
        }
        return true
    }

    private fun down(viewId: Long, event: MotionEvent) {
        cancel()
        state = State.Pressed
        pointerId = event.getPointerId(0)
        startX = event.x
        startY = event.y
        lastX = event.x
        lastY = event.y
        pulledDistance = 0f
        hasPinched = false
        hasScrolled = false
        isDownCanceled = false
        input.touch(viewId, Touch.Down, contact(event, 0))
        listener.startLongPressTimer()
    }

    private fun secondFingerDown(viewId: Long, event: MotionEvent) {
        listener.stopLongPressTimer()
        when (state) {
            State.OwnedByPage -> input.touch(viewId, Touch.Down, contact(event, event.actionIndex))
            State.Pressed, State.Deciding, State.Scrolling -> {
                if (state == State.Scrolling) {
                    input.scroll(viewId, lastX, lastY, 0f, 0f, ScrollPhase.Ended)
                } else {
                    input.touch(viewId, Touch.Cancel, contact(event, 0))
                }
                state = State.Pinching
                lastSpan = span(event)
                lastX = focusX(event)
                lastY = focusY(event)
            }
            State.Pulling -> {
                listener.onPullEnd(isCanceled = true)
                state = State.Ignoring
            }
            else -> {}
        }
    }

    private fun move(viewId: Long, event: MotionEvent) {
        val index = event.findPointerIndex(pointerId)
        when (state) {
            State.Pressed -> {
                if (index < 0 || hypot(event.getX(index) - startX, event.getY(index) - startY) < touchSlop) return
                listener.stopLongPressTimer()
                // The scroll starts from here, so that the page does not jump by as far as the finger went for it.
                lastX = event.getX(index)
                lastY = event.getY(index)
                state = if (isDownCanceled) State.OwnedByPage else State.Deciding
                input.touch(viewId, Touch.Move, contact(event, index))
            }
            State.OwnedByPage ->
                repeat(event.pointerCount) { pointer -> input.touch(viewId, Touch.Move, contact(event, pointer)) }
            State.Scrolling -> if (index >= 0) scroll(viewId, event.getX(index), event.getY(index))
            State.Pulling -> if (index >= 0) {
                pulledDistance += event.getY(index) - lastY
                lastY = event.getY(index)
                listener.onPull(pulledDistance.coerceAtLeast(0f))
            }
            State.Pinching -> if (event.pointerCount >= 2) pinch(viewId, event)
            State.OwnedByListener -> if (index >= 0) {
                listener.onDragAfterLongPress(Touch.Move, event.getX(index), event.getY(index))
            }
            else -> {}
        }
    }

    private fun scroll(viewId: Long, x: Float, y: Float) {
        val deltaX = lastX - x
        val deltaY = lastY - y
        lastX = x
        lastY = y
        if (deltaX == 0f && deltaY == 0f) return
        hasScrolled = true
        input.scroll(viewId, startX, startY, deltaX, deltaY, ScrollPhase.Ongoing)
    }

    private fun pinch(viewId: Long, event: MotionEvent) {
        val span = span(event)
        val x = focusX(event)
        val y = focusY(event)
        if (lastSpan > 0 && span > 0 && abs(span - lastSpan) >= MINIMUM_SPAN_CHANGE) {
            input.pinch(viewId, x, y, span / lastSpan - 1.0, continuesGesture = hasPinched)
            hasPinched = true
            lastSpan = span
        }
        if (x != lastX || y != lastY) {
            input.scroll(viewId, x, y, lastX - x, lastY - y, ScrollPhase.Ongoing)
            hasScrolled = true
            lastX = x
            lastY = y
        }
    }

    private fun fingerUp(viewId: Long, event: MotionEvent) {
        when (state) {
            State.OwnedByPage -> input.touch(viewId, Touch.Up, contact(event, event.actionIndex))
            State.Pinching -> if (event.pointerCount == 2) {
                if (hasScrolled) input.scroll(viewId, lastX, lastY, 0f, 0f, ScrollPhase.Ended)
                // The finger that stays goes on with a scroll.
                val remaining = 1 - event.actionIndex
                pointerId = event.getPointerId(remaining)
                lastX = event.getX(remaining)
                lastY = event.getY(remaining)
                state = State.Scrolling
            }
            else -> if (event.getPointerId(event.actionIndex) == pointerId) {
                val other = (0 until event.pointerCount).first { it != event.actionIndex }
                pointerId = event.getPointerId(other)
                lastX = event.getX(other)
                lastY = event.getY(other)
            }
        }
    }

    private fun up(viewId: Long, event: MotionEvent) {
        listener.stopLongPressTimer()
        when (state) {
            State.Pressed, State.Deciding, State.OwnedByPage -> input.touch(viewId, Touch.Up, contact(event, 0))
            // The page goes on by itself from here, at the speed that the finger left it with.
            State.Scrolling -> input.scroll(viewId, startX, startY, 0f, 0f, ScrollPhase.Ended)
            State.Pulling -> listener.onPullEnd(isCanceled = false)
            State.Pinching -> if (hasScrolled) input.scroll(viewId, lastX, lastY, 0f, 0f, ScrollPhase.Ended)
            State.OwnedByListener -> listener.onDragAfterLongPress(Touch.Up, event.x, event.y)
            else -> {}
        }
        state = State.Idle
    }

    /** Ends what the fingers do, as when the system takes them over or another page is shown. */
    fun cancel() {
        listener.stopLongPressTimer()
        val viewId = viewId
        if (viewId != null) {
            when (state) {
                State.Pressed, State.Deciding, State.OwnedByPage ->
                    input.touch(viewId, Touch.Cancel, Contact(pointerId, lastX, lastY, 0f, 1f, 1f))
                State.Scrolling, State.Pinching ->
                    if (hasScrolled) input.scroll(viewId, lastX, lastY, 0f, 0f, ScrollPhase.Ended)
                State.Pulling -> listener.onPullEnd(isCanceled = true)
                State.OwnedByListener -> listener.onDragAfterLongPress(Touch.Cancel, lastX, lastY)
                else -> {}
            }
        }
        state = State.Idle
    }

    /** The page has handled a touch, and may have kept the browser from doing anything for it. */
    fun onTouchHandled(viewId: Long, action: Int, isCanceledByPage: Boolean) {
        if (viewId != this.viewId) return
        when (action) {
            Touch.Down.ordinal -> if (isCanceledByPage) {
                isDownCanceled = true
                if (state == State.Deciding) state = State.OwnedByPage
            }
            Touch.Move.ordinal -> if (state == State.Deciding) {
                if (isCanceledByPage || isDownCanceled) {
                    state = State.OwnedByPage
                } else {
                    input.touch(viewId, Touch.Cancel, Contact(pointerId, lastX, lastY, 0f, 1f, 1f))
                    state = State.Scrolling
                }
            }
            SCROLL_LEFT_TO_BROWSER -> if (state == State.Scrolling) {
                // Only a finger that goes down pulls, and not one that goes to a side.
                val isPull = lastY > startY && abs(lastY - startY) > 2 * abs(lastX - startX)
                if (isPull) {
                    input.scroll(viewId, startX, startY, 0f, 0f, ScrollPhase.Ended)
                    state = State.Pulling
                    pulledDistance = 0f
                }
            }
        }
    }

    fun onLongPressTimeout() {
        val viewId = viewId ?: return
        if (state != State.Pressed || isDownCanceled) return
        input.touch(viewId, Touch.Cancel, Contact(pointerId, startX, startY, 0f, 1f, 1f))
        state = if (listener.onLongPress(startX, startY)) State.OwnedByListener else State.Ignoring
    }

    private fun contact(event: MotionEvent, index: Int) = Contact(
        pointerId = event.getPointerId(index),
        x = event.getX(index),
        y = event.getY(index),
        pressure = event.getPressure(index),
        width = event.getTouchMajor(index),
        height = event.getTouchMinor(index),
    )

    private fun span(event: MotionEvent) = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))

    private fun focusX(event: MotionEvent) = (event.getX(0) + event.getX(1)) / 2

    private fun focusY(event: MotionEvent) = (event.getY(0) + event.getY(1)) / 2

    companion object {
        /** `AndroidUI::Tab::TouchAction::ScrollLeftToApplication` */
        const val SCROLL_LEFT_TO_BROWSER = 4

        /** Two fingers are never quite still. */
        private const val MINIMUM_SPAN_CHANGE = 2f
    }
}
