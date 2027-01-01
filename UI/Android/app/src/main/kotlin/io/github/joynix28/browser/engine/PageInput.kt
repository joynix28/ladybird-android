package io.github.joynix28.browser.engine

/** What the fingers do on the page of a tab, many times a second. */
interface PageInput {
    /** In the order of `AndroidUI::Tab::TouchAction`, and the same as those of `MotionEvent`. */
    enum class Touch { Down, Up, Move, Cancel }

    /** In the order of `Web::ScrollGesturePhase`. */
    enum class ScrollPhase { None, Ongoing, Momentum, Ended }

    data class Contact(val pointerId: Int, val x: Float, val y: Float, val pressure: Float, val width: Float, val height: Float)

    fun touch(viewId: Long, touch: Touch, contact: Contact)

    fun scroll(viewId: Long, x: Float, y: Float, deltaX: Float, deltaY: Float, phase: ScrollPhase)

    fun pinch(viewId: Long, x: Float, y: Float, scaleDelta: Double, continuesGesture: Boolean)

    /** Sends the input to the engine. */
    object ToEngine : PageInput {
        override fun touch(viewId: Long, touch: Touch, contact: Contact) = NativeEngine.touch(
            viewId,
            touch.ordinal,
            contact.pointerId,
            contact.x,
            contact.y,
            contact.pressure,
            contact.width,
            contact.height,
        )

        override fun scroll(viewId: Long, x: Float, y: Float, deltaX: Float, deltaY: Float, phase: ScrollPhase) =
            NativeEngine.scroll(viewId, x, y, deltaX, deltaY, phase.ordinal)

        override fun pinch(viewId: Long, x: Float, y: Float, scaleDelta: Double, continuesGesture: Boolean) =
            NativeEngine.pinch(viewId, x, y, scaleDelta, continuesGesture)
    }
}
