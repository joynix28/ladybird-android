package io.github.joynix28.browser.ui.page

import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.engine.PageInput
import io.github.joynix28.browser.engine.PageInput.Contact
import io.github.joynix28.browser.engine.PageInput.ScrollPhase
import io.github.joynix28.browser.engine.PageInput.Touch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageGesturesTest {
    /** What the engine and the window hear, in their order. */
    private val heard = mutableListOf<String>()
    private var opensMenu = true

    private val input = object : PageInput {
        override fun touch(viewId: Long, touch: Touch, contact: Contact) {
            heard += "touch $touch"
        }

        override fun scroll(viewId: Long, x: Float, y: Float, deltaX: Float, deltaY: Float, phase: ScrollPhase) {
            heard += if (phase == ScrollPhase.Ongoing) "scroll ${deltaX.toInt()} ${deltaY.toInt()}" else "scroll $phase"
        }

        override fun pinch(viewId: Long, x: Float, y: Float, scaleDelta: Double, continuesGesture: Boolean) {
            heard += "pinch ${if (scaleDelta > 0) "out" else "in"} $continuesGesture"
        }
    }

    private val listener = object : PageGestures.Listener {
        override fun onLongPress(x: Float, y: Float): Boolean {
            heard += "long press ${x.toInt()} ${y.toInt()}"
            return opensMenu
        }

        override fun onDragAfterLongPress(touch: Touch, x: Float, y: Float) {
            heard += "drag $touch"
        }

        override fun onPull(distance: Float) {
            heard += "pull ${distance.toInt()}"
        }

        override fun onPullEnd(isCanceled: Boolean) {
            heard += "pull ends $isCanceled"
        }

        override fun startLongPressTimer() {}

        override fun stopLongPressTimer() {}
    }

    private val gestures = PageGestures(input, touchSlop = 20f, listener).apply { viewId = 7 }

    private fun event(action: Int, vararg fingers: Pair<Int, Int>, index: Int = 0) {
        val properties = Array(fingers.size) { id -> MotionEvent.PointerProperties().apply { this.id = id } }
        val coordinates = Array(fingers.size) { finger ->
            MotionEvent.PointerCoords().apply {
                x = fingers[finger].first.toFloat()
                y = fingers[finger].second.toFloat()
                pressure = 1f
            }
        }
        val fullAction = action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        val event = MotionEvent.obtain(0, 0, fullAction, fingers.size, properties, coordinates, 0, 0, 1f, 1f, 0, 0, 0, 0)
        gestures.onTouchEvent(event)
        event.recycle()
    }

    private fun down(x: Int, y: Int) = event(MotionEvent.ACTION_DOWN, x to y)

    private fun move(x: Int, y: Int) = event(MotionEvent.ACTION_MOVE, x to y)

    private fun up(x: Int, y: Int) = event(MotionEvent.ACTION_UP, x to y)

    /** The page says what it makes of a touch. */
    private fun pageHandled(touch: Touch, keepsIt: Boolean) = gestures.onTouchHandled(7, touch.ordinal, keepsIt)

    private fun expect(vararg expected: String) {
        assertEquals(expected.toList(), heard)
        heard.clear()
    }

    private fun startScroll() {
        down(100, 500)
        pageHandled(Touch.Down, keepsIt = false)
        move(100, 460)
        pageHandled(Touch.Move, keepsIt = false)
        heard.clear()
    }

    @Test
    fun `a tap is one for the page`() {
        down(100, 100)
        up(102, 101)
        expect("touch Down", "touch Up")
    }

    @Test
    fun `a finger that moves by little still taps`() {
        down(100, 100)
        move(105, 105)
        move(110, 105)
        up(110, 105)
        expect("touch Down", "touch Up")
    }

    @Test
    fun `a finger that moves scrolls`() {
        down(100, 500)
        move(100, 460)
        expect("touch Down", "touch Move")
        pageHandled(Touch.Move, keepsIt = false)
        expect("touch Cancel")
        move(100, 430)
        move(110, 400)
        expect("scroll 0 30", "scroll -10 30")
        up(110, 400)
        expect("scroll Ended")
    }

    @Test
    fun `nothing scrolls before the page has had its say`() {
        down(100, 500)
        move(100, 460)
        move(100, 400)
        expect("touch Down", "touch Move")
    }

    @Test
    fun `a page that keeps the finger to itself is not scrolled`() {
        down(100, 500)
        move(100, 460)
        pageHandled(Touch.Move, keepsIt = true)
        move(100, 400)
        up(100, 400)
        expect("touch Down", "touch Move", "touch Move", "touch Up")
    }

    @Test
    fun `a page that took the first touch gets all of them`() {
        down(100, 500)
        pageHandled(Touch.Down, keepsIt = true)
        move(100, 460)
        move(100, 430)
        up(100, 430)
        expect("touch Down", "touch Move", "touch Move", "touch Up")
    }

    @Test
    fun `an answer about another page changes nothing`() {
        down(100, 500)
        move(100, 460)
        gestures.onTouchHandled(8, Touch.Move.ordinal, false)
        move(100, 400)
        expect("touch Down", "touch Move")
    }

    @Test
    fun `two fingers zoom`() {
        event(MotionEvent.ACTION_DOWN, 100 to 500)
        event(MotionEvent.ACTION_POINTER_DOWN, 100 to 500, 200 to 500, index = 1)
        event(MotionEvent.ACTION_MOVE, 50 to 500, 250 to 500)
        event(MotionEvent.ACTION_MOVE, 100 to 500, 200 to 500)
        expect("touch Down", "touch Cancel", "pinch out false", "pinch in true")
    }

    @Test
    fun `two fingers move the page as well`() {
        event(MotionEvent.ACTION_DOWN, 100 to 500)
        event(MotionEvent.ACTION_POINTER_DOWN, 100 to 500, 200 to 500, index = 1)
        heard.clear()
        event(MotionEvent.ACTION_MOVE, 100 to 450, 200 to 450)
        expect("scroll 0 50")
    }

    @Test
    fun `the finger that stays after a zoom scrolls`() {
        event(MotionEvent.ACTION_DOWN, 100 to 500)
        event(MotionEvent.ACTION_POINTER_DOWN, 100 to 500, 200 to 500, index = 1)
        event(MotionEvent.ACTION_POINTER_UP, 100 to 500, 200 to 500, index = 1)
        heard.clear()
        move(100, 480)
        up(100, 480)
        expect("scroll 0 20", "scroll Ended")
    }

    @Test
    fun `a second finger ends a scroll`() {
        startScroll()
        move(100, 400)
        event(MotionEvent.ACTION_POINTER_DOWN, 100 to 400, 200 to 400, index = 1)
        expect("scroll 0 60", "scroll Ended")
    }

    @Test
    fun `a page that takes the fingers gets both of them`() {
        down(100, 500)
        pageHandled(Touch.Down, keepsIt = true)
        move(100, 460)
        event(MotionEvent.ACTION_POINTER_DOWN, 100 to 460, 200 to 460, index = 1)
        event(MotionEvent.ACTION_MOVE, 100 to 450, 210 to 450)
        event(MotionEvent.ACTION_POINTER_UP, 100 to 450, 210 to 450, index = 1)
        expect("touch Down", "touch Move", "touch Down", "touch Move", "touch Move", "touch Up")
    }

    @Test
    fun `a long press is for the menu`() {
        down(100, 500)
        gestures.onLongPressTimeout()
        move(120, 560)
        up(120, 560)
        expect("touch Down", "touch Cancel", "long press 100 500", "drag Move", "drag Up")
    }

    @Test
    fun `nothing follows a long press that did nothing`() {
        opensMenu = false
        down(100, 500)
        gestures.onLongPressTimeout()
        move(120, 560)
        up(120, 560)
        expect("touch Down", "touch Cancel", "long press 100 500")
    }

    @Test
    fun `a page that took the touch gets no long press`() {
        down(100, 500)
        pageHandled(Touch.Down, keepsIt = true)
        gestures.onLongPressTimeout()
        expect("touch Down")
    }

    @Test
    fun `a finger that scrolls makes no long press`() {
        startScroll()
        gestures.onLongPressTimeout()
        expect()
    }

    @Test
    fun `a page at its top is pulled`() {
        down(100, 100)
        move(100, 140)
        pageHandled(Touch.Move, keepsIt = false)
        move(100, 160)
        heard.clear()
        gestures.onTouchHandled(7, PageGestures.SCROLL_LEFT_TO_BROWSER, false)
        move(100, 200)
        move(100, 260)
        up(100, 260)
        expect("scroll Ended", "pull 40", "pull 100", "pull ends false")
    }

    @Test
    fun `a page is not pulled up or to a side`() {
        startScroll()
        move(100, 400)
        gestures.onTouchHandled(7, PageGestures.SCROLL_LEFT_TO_BROWSER, false)
        move(100, 380)
        expect("scroll 0 60", "scroll 0 20")
    }

    @Test
    fun `a second finger lets go of the pull`() {
        down(100, 100)
        move(100, 140)
        pageHandled(Touch.Move, keepsIt = false)
        move(100, 160)
        gestures.onTouchHandled(7, PageGestures.SCROLL_LEFT_TO_BROWSER, false)
        heard.clear()
        event(MotionEvent.ACTION_POINTER_DOWN, 100 to 160, 200 to 160, index = 1)
        expect("pull ends true")
    }

    @Test
    fun `the system takes the finger away`() {
        down(100, 100)
        event(MotionEvent.ACTION_CANCEL, 100 to 100)
        expect("touch Down", "touch Cancel")
        startScroll()
        move(100, 400)
        event(MotionEvent.ACTION_CANCEL, 100 to 400)
        expect("scroll 0 60", "scroll Ended")
    }

    @Test
    fun `another page does not get what the finger began`() {
        down(100, 100)
        gestures.viewId = 8
        heard.clear()
        move(100, 300)
        up(100, 300)
        expect()
    }

    @Test
    fun `there is nothing to touch without a page`() {
        gestures.viewId = null
        val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 1f, 1f, 0)
        assertFalse(gestures.onTouchEvent(event))
        gestures.viewId = 7
        assertTrue(gestures.onTouchEvent(event))
        event.recycle()
    }
}
