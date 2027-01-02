// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.page

import android.view.MotionEvent
import io.github.joynix28.browser.engine.PageInput
import io.github.joynix28.browser.engine.PageInput.Contact
import io.github.joynix28.browser.engine.PageInput.ScrollPhase
import io.github.joynix28.browser.engine.PageInput.Touch
import io.github.joynix28.browser.engine.PageInput.TouchAnswer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln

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

        /** The finger moves the page, by a distance that is more than nothing if the page goes down. */
        fun onScroll(deltaY: Float) {}

        /** The finger let go of the page, which may go on by itself. */
        fun onScrollEnd() {}

        /** Has [PageGestures.onLongPressTimeout] called once the finger has stayed for long enough. */
        fun startLongPressTimer()

        fun stopLongPressTimer()

        /** Calls [action] after a time in milliseconds, unless [cancelDelayed] came before. */
        fun delay(milliseconds: Long, action: () -> Unit)

        fun cancelDelayed()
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

    /** What a finger did, for what has to wait for the page. */
    private class Step(val deltaX: Float, val deltaY: Float, val time: Long)

    /** The view of the engine that the page is in. */
    var viewId: Long? = null
        set(value) {
            if (field != value) {
                cancel()
                flingEnd = 0
            }
            field = value
        }

    /** How many pixels of the screen there are for one that the page is measured in, while it has its normal size. */
    var pixelRatio = 1f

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

    /** Whether the page said of the finger as it went down that it has no say in what it does. */
    private var isLeftToBrowser = false

    /** What the finger did since it has to wait for the page. */
    private val waitingSteps = mutableListOf<Step>()

    /** Whether the finger is gone already, while the page has yet to answer. */
    private var isLiftedEarly = false

    /** What the finger did of late, for how fast it throws the page. */
    private val latestSteps = ArrayDeque<Step>()

    /** Until when the page goes on by itself so fast that a finger can only mean to stop it. */
    private var flingEnd = 0L
    private var hasCaughtPage = false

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
        isLeftToBrowser = false
        hasCaughtPage = event.eventTime < flingEnd
        flingEnd = 0
        // A step without a distance stops a page that goes on by itself.
        if (hasCaughtPage) input.scroll(viewId, startX, startY, 0f, 0f, ScrollPhase.Ongoing)
        input.touch(viewId, Touch.Down, contact(event, 0))
        if (!hasCaughtPage) listener.startLongPressTimer()
    }

    private fun secondFingerDown(viewId: Long, event: MotionEvent) {
        listener.stopLongPressTimer()
        when (state) {
            State.OwnedByPage -> input.touch(viewId, Touch.Down, contact(event, event.actionIndex))
            State.Pressed, State.Deciding, State.Scrolling -> {
                if (state == State.Scrolling) {
                    input.scroll(viewId, lastX, lastY, 0f, 0f, ScrollPhase.Ended)
                } else {
                    stopWaiting()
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
                when {
                    isDownCanceled -> state = State.OwnedByPage
                    isLeftToBrowser || hasCaughtPage -> return startScroll(viewId)
                    else -> {
                        state = State.Deciding
                        // A page that is busy must not keep the finger from moving it.
                        listener.delay(LONGEST_WAIT_FOR_PAGE) { if (state == State.Deciding) startScroll(viewId) }
                    }
                }
                input.touch(viewId, Touch.Move, contact(event, index))
            }
            State.Deciding -> if (index >= 0) waitingSteps += step(event, index)
            State.OwnedByPage ->
                repeat(event.pointerCount) { pointer -> input.touch(viewId, Touch.Move, contact(event, pointer)) }
            State.Scrolling -> if (index >= 0) scroll(viewId, step(event, index))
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

    private fun step(event: MotionEvent, index: Int): Step {
        val step = Step(lastX - event.getX(index), lastY - event.getY(index), event.eventTime)
        lastX = event.getX(index)
        lastY = event.getY(index)
        return step
    }

    /** Takes the finger from the page, and has it scroll from now on. */
    private fun startScroll(viewId: Long) {
        val steps = waitingSteps.toList()
        val wasLifted = isLiftedEarly
        stopWaiting()
        input.touch(viewId, Touch.Cancel, Contact(pointerId, lastX, lastY, 0f, 1f, 1f))
        state = State.Scrolling
        if (!wasLifted) {
            // The page goes to where the finger is by now.
            steps.lastOrNull()?.let { last ->
                scroll(viewId, Step(steps.sumOf(Step::deltaX), steps.sumOf(Step::deltaY), last.time))
            }
            return
        }
        // The finger is gone already. The page takes the steps as they came, for the engine finds its speed by them.
        val start = steps.firstOrNull()?.time ?: 0
        steps.forEach { step -> listener.delay(step.time - start) { scroll(viewId, step) } }
        listener.delay((steps.lastOrNull()?.time ?: 0) - start) { endScroll(viewId) }
    }

    private fun List<Step>.sumOf(distance: (Step) -> Float): Float = fold(0f) { sum, step -> sum + distance(step) }

    private fun stopWaiting() {
        listener.cancelDelayed()
        waitingSteps.clear()
        isLiftedEarly = false
    }

    private fun scroll(viewId: Long, step: Step) {
        if (step.deltaX == 0f && step.deltaY == 0f) return
        hasScrolled = true
        latestSteps.addLast(step)
        while (step.time - latestSteps.first().time > SPEED_WINDOW) latestSteps.removeFirst()
        input.scroll(viewId, startX, startY, step.deltaX / pixelRatio, step.deltaY / pixelRatio, ScrollPhase.Ongoing)
        listener.onScroll(step.deltaY)
    }

    /** Lets go of the page, which goes on by itself from here at the speed that the finger left it with. */
    private fun endScroll(viewId: Long) {
        input.scroll(viewId, startX, startY, 0f, 0f, ScrollPhase.Ended)
        val first = latestSteps.firstOrNull()
        val last = latestSteps.lastOrNull()
        if (first != null && last != null && last.time > first.time) {
            val steps = latestSteps.drop(1)
            val distance = hypot(steps.sumOf(Step::deltaX), steps.sumOf(Step::deltaY)) / pixelRatio
            flingEnd = last.time + timeToStopAt(distance * MILLISECONDS_PER_SECOND / (last.time - first.time))
        }
        latestSteps.clear()
        state = State.Idle
        listener.onScrollEnd()
    }

    /** How long the page goes on by itself from now, in milliseconds. */
    fun timeToRest(now: Long): Long = if (flingEnd > now) flingEnd - now + SLOWEST_STOP.toLong() * 2 else 0

    /**
     * For how long a page that was thrown with a speed moves fast enough for a tap to be there to stop it, in
     * milliseconds. This is about what `libcompositing_rust::scrolling::scroll_fling` does.
     */
    private fun timeToStopAt(speed: Float): Long {
        if (speed <= SPEED_THAT_TAPS_STOP) return 0
        return (ln(speed / SPEED_THAT_TAPS_STOP) * SLOWEST_STOP).toLong()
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
            input.scroll(viewId, x, y, (lastX - x) / pixelRatio, (lastY - y) / pixelRatio, ScrollPhase.Ongoing)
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
                latestSteps.clear()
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
            State.Pressed -> if (hasCaughtPage) {
                // Who stops a page does not mean to press what happens to be there.
                input.touch(viewId, Touch.Cancel, contact(event, 0))
                input.scroll(viewId, startX, startY, 0f, 0f, ScrollPhase.Ended)
            } else {
                input.touch(viewId, Touch.Up, contact(event, 0))
            }
            // A quick finger is gone before the page had its say.
            State.Deciding -> {
                waitingSteps += step(event, 0)
                isLiftedEarly = true
                return
            }
            State.OwnedByPage -> input.touch(viewId, Touch.Up, contact(event, 0))
            State.Scrolling -> endScroll(viewId)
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
        stopWaiting()
        val viewId = viewId
        if (viewId != null) {
            when (state) {
                State.Pressed, State.Deciding, State.OwnedByPage -> {
                    input.touch(viewId, Touch.Cancel, Contact(pointerId, lastX, lastY, 0f, 1f, 1f))
                    if (hasCaughtPage) input.scroll(viewId, startX, startY, 0f, 0f, ScrollPhase.Ended)
                }
                State.Scrolling, State.Pinching ->
                    if (hasScrolled) input.scroll(viewId, lastX, lastY, 0f, 0f, ScrollPhase.Ended)
                State.Pulling -> listener.onPullEnd(isCanceled = true)
                State.OwnedByListener -> listener.onDragAfterLongPress(Touch.Cancel, lastX, lastY)
                else -> {}
            }
        }
        latestSteps.clear()
        state = State.Idle
    }

    /** The page has handled a touch, and may have kept the browser from doing anything for it. */
    fun onTouchHandled(viewId: Long, action: Int, answer: TouchAnswer) {
        if (viewId != this.viewId) return
        val isCanceledByPage = answer == TouchAnswer.Canceled
        when (action) {
            Touch.Down.ordinal -> {
                isLeftToBrowser = answer == TouchAnswer.LeftToBrowser
                if (isCanceledByPage) {
                    isDownCanceled = true
                    if (state == State.Deciding) leaveToPage(viewId)
                }
            }
            Touch.Move.ordinal -> if (state == State.Deciding) {
                if (isCanceledByPage || isDownCanceled) leaveToPage(viewId) else startScroll(viewId)
            }
            SCROLL_LEFT_TO_BROWSER -> if (state == State.Scrolling) {
                // Only a finger that goes down pulls, and not one that goes to a side.
                val isPull = lastY > startY && abs(lastY - startY) > 2 * abs(lastX - startX)
                if (isPull) {
                    input.scroll(viewId, startX, startY, 0f, 0f, ScrollPhase.Ended)
                    latestSteps.clear()
                    state = State.Pulling
                    pulledDistance = 0f
                }
            }
        }
    }

    private fun leaveToPage(viewId: Long) {
        val isGone = isLiftedEarly
        stopWaiting()
        state = if (isGone) State.Idle else State.OwnedByPage
        if (isGone) input.touch(viewId, Touch.Up, Contact(pointerId, lastX, lastY, 0f, 1f, 1f))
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

        /** For how long a page may think about a finger before it scrolls anyway, in milliseconds. */
        const val LONGEST_WAIT_FOR_PAGE = 120L

        private const val SPEED_WINDOW = 100L
        private const val MILLISECONDS_PER_SECOND = 1000f
        private const val SPEED_THAT_TAPS_STOP = 120f

        /** How long it takes a page to become slower by the factor e, in milliseconds. */
        private const val SLOWEST_STOP = 420f
    }
}
