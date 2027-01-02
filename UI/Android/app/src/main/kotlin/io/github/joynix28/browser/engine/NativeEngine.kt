package io.github.joynix28.browser.engine

import android.view.Surface
import androidx.annotation.Keep

/**
 * The functions of the engine, in `UI/Android/native/EngineEntryPoints.cpp`.
 *
 * None of these waits for the engine. What it has to say arrives at the [listener], on the thread of the engine.
 */
@Keep
internal object NativeEngine {
    interface Listener {
        fun onEvent(event: String)

        fun onTouchHandled(viewId: Long, action: Int, answer: Int)

        fun onFrameShown(viewId: Long)
    }

    @Volatile
    var listener: Listener? = null

    fun load() = System.loadLibrary("androidui")

    @JvmStatic
    external fun start(configuration: String)

    @JvmStatic
    external fun send(command: String)

    /** Returns once the engine no longer uses the surface that the window had before. */
    @JvmStatic
    external fun setSurface(window: Int, surface: Surface?)

    /** The same for the surface of the small window in which a video goes on. */
    @JvmStatic
    external fun setPictureInPictureSurface(surface: Surface?)

    @JvmStatic
    external fun touch(
        viewId: Long,
        action: Int,
        pointerId: Int,
        x: Float,
        y: Float,
        pressure: Float,
        width: Float,
        height: Float,
    )

    @JvmStatic
    external fun scroll(viewId: Long, x: Float, y: Float, deltaX: Float, deltaY: Float, phase: Int)

    @JvmStatic
    external fun pinch(viewId: Long, x: Float, y: Float, scaleDelta: Double, continuesGesture: Boolean)

    // Called by JavaApplication.cpp.

    @Keep
    @JvmStatic
    fun onEvent(event: String) {
        listener?.onEvent(event)
    }

    @Keep
    @JvmStatic
    fun onTouchHandled(viewId: Long, action: Int, answer: Int) {
        listener?.onTouchHandled(viewId, action, answer)
    }

    @Keep
    @JvmStatic
    fun onFrameShown(viewId: Long) {
        listener?.onFrameShown(viewId)
    }
}
