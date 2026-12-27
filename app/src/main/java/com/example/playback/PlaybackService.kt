@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.playback

import android.media.audiofx.LoudnessEnhancer
import android.os.Bundle
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.MediaItemConverter
import androidx.media3.cast.RemoteCastPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.android.gms.cast.MediaQueueItem
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Background audiobook playback with a MediaSession (lockscreen, notification
 * and headset controls) and an optional LoudnessEnhancer volume boost.
 *
 * CastPlayer wraps the local ExoPlayer. When the user selects a Cast device,
 * playback moves to that device and back again when it disconnects.
 */
class PlaybackService : MediaSessionService() {
    private var exoPlayer: ExoPlayer? = null
    private var castPlayer: CastPlayer? = null
    private var mediaSession: MediaSession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var boostEnabled = false

    override fun onCreate() {
        super.onCreate()
        val exo = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                applyBoost()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                applyBoost()
            }
        })
        exoPlayer = exo

        // Local files are served over HTTP to the Cast device.
        val remote = RemoteCastPlayer.Builder(this)
            .setMediaItemConverter(CastMediaItemConverter())
            .build()
        val cast = CastPlayer.Builder(this)
            .setLocalPlayer(exo)
            .setRemotePlayer(remote)
            .build()
        castPlayer = cast

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                    .add(SessionCommand(COMMAND_VOLUME_BOOST, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(commands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == COMMAND_VOLUME_BOOST) {
                    boostEnabled = args.getBoolean(EXTRA_BOOST_ENABLED, false)
                    applyBoost()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
        }

        mediaSession = MediaSession.Builder(this, cast)
            .setCallback(callback)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    private fun applyBoost() {
        val exo = exoPlayer ?: return
        if (!boostEnabled) {
            releaseEnhancer()
            return
        }
        val sessionId = exo.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        runCatching {
            if (loudnessEnhancer == null) {
                loudnessEnhancer = LoudnessEnhancer(sessionId)
            }
            loudnessEnhancer?.setTargetGain(BOOST_GAIN_MB)
            loudnessEnhancer?.enabled = true
        }
    }

    private fun releaseEnhancer() {
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        }
        loudnessEnhancer = null
    }

    override fun onDestroy() {
        releaseEnhancer()
        mediaSession?.release()
        mediaSession = null
        runCatching { castPlayer?.release() }
        castPlayer = null
        runCatching { exoPlayer?.release() }
        exoPlayer = null
        super.onDestroy()
    }

    /**
     * Converts a local file item into a Cast queue item that points at the
     * local HTTP server, so the Cast device can stream the file.
     */
    private class CastMediaItemConverter : MediaItemConverter {
        private val fallback = DefaultMediaItemConverter()

        override fun toMediaQueueItem(mediaItem: MediaItem): MediaQueueItem {
            val id = mediaItem.mediaId.toLongOrNull()
            val castUrl = id?.let { LocalMediaServer.castUrl(it) }
            val target = if (castUrl != null) {
                mediaItem.buildUpon()
                    .setUri(castUrl)
                    .setMediaId(mediaItem.mediaId)
                    .build()
            } else {
                mediaItem
            }
            return fallback.toMediaQueueItem(target)
        }

        override fun toMediaItem(mediaQueueItem: MediaQueueItem): MediaItem =
            fallback.toMediaItem(mediaQueueItem)
    }

    companion object {
        const val COMMAND_VOLUME_BOOST = "com.example.folio.volumeBoost"
        const val EXTRA_BOOST_ENABLED = "enabled"
        private const val BOOST_GAIN_MB = 800
    }
}
