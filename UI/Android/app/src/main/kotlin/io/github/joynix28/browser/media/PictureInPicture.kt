// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.media

import android.content.Context
import android.content.Intent
import android.util.Rational
import android.view.Surface
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Viewport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** A video that goes on in a small window over everything else, while its page does not have to be open. */
class PictureInPicture(private val context: Context, private val engine: Engine) {
    /** @param owner the view of the page that the video is from. */
    data class Video(val viewId: Long, val owner: Long, val width: Int, val height: Int) {
        /** The shape of the window. The system refuses those that are much longer one way than the other. */
        val aspectRatio: Rational
            get() {
                val ratio = if (width > 0 && height > 0) width.toFloat() / height else DEFAULT_RATIO
                return Rational((ratio.coerceIn(MINIMUM_RATIO, MAXIMUM_RATIO) * PRECISION).toInt(), PRECISION)
            }
    }

    private val mutableVideo = MutableStateFlow<Video?>(null)
    val video: StateFlow<Video?> = mutableVideo.asStateFlow()

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.PictureInPictureOpened -> {
                mutableVideo.value = Video(event.viewId, event.owner, event.width, event.height)
                context.startActivity(Intent(context, PictureInPictureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            is EngineEvent.PictureInPictureVideoChanged -> mutableVideo.update { video ->
                if (video?.viewId == event.viewId) video.copy(width = event.width, height = event.height) else video
            }
            is EngineEvent.PictureInPictureClosed -> mutableVideo.update { video -> video.takeUnless { it?.viewId == event.viewId } }
            EngineEvent.Stopped -> mutableVideo.value = null
            else -> {}
        }
    }

    fun setSurface(surface: Surface?) = engine.setPictureInPictureSurface(surface)

    fun resize(viewport: Viewport) {
        video.value?.let { engine.commands.resizePictureInPicture(it.viewId, viewport) }
    }

    /** The window is gone. Returns the view of the page that the video was from. */
    fun close(keepsPlaying: Boolean): Long? {
        val video = video.value ?: return null
        mutableVideo.value = null
        engine.commands.closePictureInPicture(video.viewId, keepsPlaying)
        return video.owner
    }

    private companion object {
        const val DEFAULT_RATIO = 16f / 9
        const val MINIMUM_RATIO = 0.42f
        const val MAXIMUM_RATIO = 2.39f
        const val PRECISION = 1000
    }
}
