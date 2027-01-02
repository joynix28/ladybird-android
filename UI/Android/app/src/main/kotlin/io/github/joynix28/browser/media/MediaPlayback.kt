// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.media

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.joynix28.browser.BrowserApplication
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.MediaSessionState
import io.github.joynix28.browser.engine.MediaSessionState.Action
import io.github.joynix28.browser.engine.MediaSessionState.Playback
import io.github.joynix28.browser.notifications.NotificationChannels

/** What a page plays, which the system shows and controls, and which goes on while the browser is in the background. */
class MediaPlayback(private val context: Context, private val commands: EngineCommands) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var focusRequest: AudioFocusRequest? = null

    private val session = MediaSession(context, "page").apply {
        setCallback(
            object : MediaSession.Callback() {
                override fun onPlay() = commands.controlMedia(Action.Play)

                override fun onPause() = commands.controlMedia(Action.Pause)

                override fun onStop() = commands.controlMedia(Action.Stop)

                override fun onSkipToNext() = commands.controlMedia(Action.NextTrack)

                override fun onSkipToPrevious() = commands.controlMedia(Action.PreviousTrack)

                override fun onSeekTo(position: Long) = commands.controlMedia(Action.SeekTo, position / 1000.0)
            },
        )
    }

    var state: MediaSessionState? = null
        private set

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.MediaSessionChanged -> update(event.session)
            EngineEvent.Stopped -> update(null)
            else -> {}
        }
    }

    private fun update(state: MediaSessionState?) {
        this.state = state
        if (state == null || state.playback == Playback.None) {
            session.isActive = false
            abandonFocus()
            context.stopService(Intent(context, PlaybackService::class.java))
            return
        }
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, state.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, state.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, state.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, ((state.duration ?: -1.0) * 1000).toLong())
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork(state))
                .build(),
        )
        val isPlaying = state.playback == Playback.Playing
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(state.actions.fold(0L) { actions, action -> actions or systemAction(action) })
                .setState(
                    if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    ((state.position ?: 0.0) * 1000).toLong(),
                    if (isPlaying) state.playbackRate.toFloat() else 0f,
                    SystemClock.elapsedRealtime(),
                )
                .build(),
        )
        session.isActive = true
        if (isPlaying) {
            requestFocus()
            startService()
        }
    }

    private fun startService() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java))
        } catch (error: IllegalStateException) {
            // The system refuses this to an application in the background. The page plays on until the system stops it.
            Log.i("MediaPlayback", "The playback cannot be shown from the background", error)
        }
    }

    private fun requestFocus() {
        if (focusRequest != null) return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        commands.controlMedia(Action.Pause)
                        if (change == AudioManager.AUDIOFOCUS_LOSS) abandonFocus()
                    }
                }
            }
            .build()
        if (audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focusRequest = request
    }

    private fun abandonFocus() {
        focusRequest?.let(audioManager::abandonAudioFocusRequest)
        focusRequest = null
    }

    fun notification(): Notification {
        val state = state
        val isPlaying = state?.playback == Playback.Playing
        val builder = Notification.Builder(context, NotificationChannels.MEDIA)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(state?.title)
            .setContentText(state?.artist)
            .setLargeIcon(state?.let(::artwork))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setOngoing(isPlaying)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0),
            )
        val (icon, title, action) = if (isPlaying) {
            Triple(R.drawable.ic_pause, R.string.action_pause, Action.Pause)
        } else {
            Triple(R.drawable.ic_play, R.string.action_play, Action.Play)
        }
        val intent = PendingIntent.getService(
            context,
            0,
            Intent(context, PlaybackService::class.java).setAction(action.name),
            PendingIntent.FLAG_IMMUTABLE,
        )
        builder.addAction(Notification.Action.Builder(Icon.createWithResource(context, icon), context.getString(title), intent).build())
        return builder.build()
    }

    /** Does what a button of the notification is for. */
    fun handleButton(intent: Intent) {
        Action.entries.find { it.name == intent.action }?.let { commands.controlMedia(it) }
    }

    private fun artwork(state: MediaSessionState): Bitmap? = state.artwork?.let { text ->
        val png = Base64.decode(text, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(png, 0, png.size)
    }

    private fun systemAction(action: Action): Long = when (action) {
        Action.Play -> PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE
        Action.Pause -> PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE
        Action.PreviousTrack -> PlaybackState.ACTION_SKIP_TO_PREVIOUS
        Action.NextTrack -> PlaybackState.ACTION_SKIP_TO_NEXT
        Action.SeekBackward -> PlaybackState.ACTION_REWIND
        Action.SeekForward -> PlaybackState.ACTION_FAST_FORWARD
        Action.SeekTo -> PlaybackState.ACTION_SEEK_TO
        Action.Stop -> PlaybackState.ACTION_STOP
        Action.SkipAd -> 0
    }

    /** Keeps the browser running while a page plays, which the system only lets a service do that is seen. */
    class PlaybackService : Service() {
        private val playback: MediaPlayback
            get() = (application as BrowserApplication).browser.mediaPlayback

        override fun onBind(intent: Intent?): IBinder? = null

        override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                playback.notification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
            if (intent != null) playback.handleButton(intent)
            if (playback.state == null) stopSelf()
            return START_NOT_STICKY
        }

        private companion object {
            const val NOTIFICATION_ID = 1
        }
    }
}
