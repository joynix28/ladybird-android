// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.media

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import io.github.joynix28.browser.BrowserApplication
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.engine.Viewport
import kotlinx.coroutines.launch

/** The small window of [PictureInPicture], which has nothing but the video in it. The system adds its own buttons. */
class PictureInPictureActivity : ComponentActivity(), SurfaceHolder.Callback {
    private val browser get() = (application as BrowserApplication).browser
    private val pictureInPicture get() = browser.pictureInPicture

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val video = pictureInPicture.video.value
        if (video == null) {
            finish()
            return
        }
        setContentView(SurfaceView(this).also { it.holder.addCallback(this) })
        enterPictureInPictureMode(parametersFor(video))
        lifecycleScope.launch {
            pictureInPicture.video.collect { if (it == null) finish() else setPictureInPictureParams(parametersFor(it)) }
        }
    }

    private fun parametersFor(video: PictureInPicture.Video) =
        PictureInPictureParams.Builder().setAspectRatio(video.aspectRatio).setSeamlessResizeEnabled(true).build()

    override fun surfaceCreated(holder: SurfaceHolder) = pictureInPicture.setSurface(holder.surface)

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) =
        pictureInPicture.resize(Viewport(width, height, resources.displayMetrics.density.toDouble(), display?.refreshRate ?: 60f))

    override fun surfaceDestroyed(holder: SurfaceHolder) = pictureInPicture.setSurface(null)

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) return
        // The system stops the activity first if the user closed the window, and makes it large if the user wants more of it.
        val isWanted = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val owner = pictureInPicture.close(keepsPlaying = isWanted)
        if (isWanted) {
            owner?.let { view -> browser.tabs.state.value.findByView(view) }?.let { browser.tabs.select(it.id) }
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
    }
}
