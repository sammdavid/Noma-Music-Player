package com.example.noma.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.noma.MainActivity
import com.example.noma.R
import com.example.noma.audio.eq.EqAudioProcessor
import com.example.noma.audio.eq.EqualizerState
import com.example.noma.audio.rta.RtaAnalyzer
import com.example.noma.audio.rta.RtaBus
import com.example.noma.player.AudioSpectrumBus

/**
 * Background service that owns the ExoPlayer instance and MediaSession.
 * Media3 manages the foreground service lifecycle, system media notification,
 * lockscreen controls, and headset button events.
 */
class MusicService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var crossfadeController: CrossfadeController? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        // Explicit Media3 notification provider with dedicated channel and app small icon
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setNotificationId(NOTIFICATION_ID)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_launcher_foreground)
            }
        setMediaNotificationProvider(notificationProvider)

        EqualizerState.ensureInitialized(this)

        val preEqRtaAnalyzer = RtaAnalyzer(
            isActiveProvider = { RtaBus.isPreActive },
            onPublish = { smoothed, _ -> RtaBus.publishPre(smoothed) }
        )
        val eqAudioProcessor = EqAudioProcessor()
        val postEqRtaAnalyzer = RtaAnalyzer(
            isActiveProvider = { RtaBus.isPostActive },
            onPublish = { smoothed, peak -> RtaBus.publishPost(smoothed, peak) }
        )
        val spectrumAnalyzer = AudioSpectrumAnalyzer()
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        arrayOf(
                            TeeAudioProcessor(preEqRtaAnalyzer),
                            eqAudioProcessor,
                            TeeAudioProcessor(postEqRtaAnalyzer),
                            TeeAudioProcessor(spectrumAnalyzer)
                        )
                    )
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    AudioSpectrumBus.clear()
                    RtaBus.clear()
                }
            }
        })

        crossfadeController = CrossfadeController(
            player,
            getSharedPreferences("noma_playback_prefs", Context.MODE_PRIVATE)
        ) {
            // Short-lived "ghost" player used only to finish the outgoing track during a
            // crossfade. It has its own EQ instance (same shared settings) but no RTA, no
            // audio focus and no session; the main player stays the single source of truth.
            val ghostFactory = object : DefaultRenderersFactory(this) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(EqAudioProcessor()))
                    .build()
            }
            ExoPlayer.Builder(this, ghostFactory)
                .setAudioAttributes(audioAttributes, false)
                .build()
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        AudioSpectrumBus.clear()
        RtaBus.clear()
        crossfadeController?.release()
        crossfadeController = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "noma_playback_channel"
        private const val NOTIFICATION_ID = 1001
    }
}
