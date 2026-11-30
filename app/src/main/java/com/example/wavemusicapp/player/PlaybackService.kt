package com.example.wavemusicapp.player

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.Equalizer
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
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
import com.example.wavemusicapp.MainActivity
import com.example.wavemusicapp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var currentPreset: EqualizerPreset = PlaybackEffectsBridge.equalizerPreset.value

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sleepTimerJob: Job? = null
    private var activeSleepOption: SleepTimerOption = SleepTimerOption.OFF

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        isRunning = true

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val teeProcessor = TeeAudioProcessor(AudioWaveformSink())
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(teeProcessor))
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachEqualizer(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    PlaybackEffectsBridge.resetWaveform()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (activeSleepOption == SleepTimerOption.END_OF_TRACK &&
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                ) {
                    finishSleepTimerFadeOut()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (activeSleepOption == SleepTimerOption.END_OF_TRACK &&
                    playbackState == Player.STATE_ENDED
                ) {
                    finishSleepTimerFadeOut()
                }
            }
        })

        attachEqualizer(player.audioSessionId)

        PlaybackEffectsBridge.attachServiceCallbacks(
            sleepTimerHandler = ::configureSleepTimer,
            equalizerHandler = ::applyEqualizerPreset
        )

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_music_note_notif)
            }
        setMediaNotificationProvider(notificationProvider)
    }

    private fun attachEqualizer(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        runCatching {
            equalizer?.release()
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = this@PlaybackService.currentPreset != EqualizerPreset.NORMAL
            }
            applyEqualizerPreset(this@PlaybackService.currentPreset)
        }
    }

    private fun applyEqualizerPreset(preset: EqualizerPreset) {
        currentPreset = preset
        val eq = equalizer ?: return
        runCatching {
            if (preset == EqualizerPreset.NORMAL) {
                eq.enabled = false
                return
            }
            eq.enabled = true
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minLevel = range[0].toFloat()
            val maxLevel = range[1].toFloat()
            val weights = preset.bandWeights

            for (i in 0 until bands) {
                val weightIdx = ((i.toFloat() / bands.coerceAtLeast(1)) * weights.size)
                    .toInt()
                    .coerceIn(0, weights.lastIndex)
                val weight = weights[weightIdx]
                val targetLevel = if (weight >= 0f) {
                    (weight * maxLevel * 0.78f).toInt()
                } else {
                    (-weight * minLevel * 0.65f).toInt()
                }.coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
                eq.setBandLevel(i.toShort(), targetLevel)
            }
        }
    }

    private fun configureSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        activeSleepOption = option
        exoPlayer?.volume = 1.0f

        if (option == SleepTimerOption.OFF) {
            PlaybackEffectsBridge.updateSleepTimerState(SleepTimerState())
            return
        }

        if (option == SleepTimerOption.END_OF_TRACK) {
            sleepTimerJob = serviceScope.launch {
                val fadeWindowMs = 8_000L
                while (isActive && activeSleepOption == SleepTimerOption.END_OF_TRACK) {
                    val player = exoPlayer
                    if (player != null && player.duration > 0L) {
                        val remainingMs = (player.duration - player.currentPosition).coerceAtLeast(0L)
                        val fading = player.isPlaying && remainingMs <= fadeWindowMs
                        if (fading) {
                            val vol = (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.04f, 1.0f)
                            player.volume = vol
                            if (remainingMs <= 350L) {
                                finishSleepTimerFadeOut()
                                break
                            }
                        } else {
                            player.volume = 1.0f
                        }
                        PlaybackEffectsBridge.updateSleepTimerState(
                            SleepTimerState(
                                option = option,
                                remainingSeconds = remainingMs / 1000L,
                                isFadingOut = fading
                            )
                        )
                    } else {
                        PlaybackEffectsBridge.updateSleepTimerState(
                            SleepTimerState(option = option, remainingSeconds = 0L)
                        )
                    }
                    delay(300L)
                }
            }
            return
        }

        val totalSeconds = (option.durationMinutes ?: 15) * 60L
        val fadeSeconds = 12L
        sleepTimerJob = serviceScope.launch {
            var remaining = totalSeconds
            while (isActive && remaining > 0L) {
                val fading = remaining <= fadeSeconds
                if (fading) {
                    exoPlayer?.volume = (remaining.toFloat() / fadeSeconds.toFloat()).coerceIn(0.05f, 1.0f)
                }
                PlaybackEffectsBridge.updateSleepTimerState(
                    SleepTimerState(
                        option = option,
                        remainingSeconds = remaining,
                        isFadingOut = fading
                    )
                )
                delay(1000L)
                remaining--
            }
            if (isActive) {
                finishSleepTimerFadeOut()
            }
        }
    }

    private fun finishSleepTimerFadeOut() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        activeSleepOption = SleepTimerOption.OFF
        exoPlayer?.pause()
        exoPlayer?.volume = 1.0f
        PlaybackEffectsBridge.updateSleepTimerState(SleepTimerState())
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        isRunning = false
        sleepTimerJob?.cancel()
        serviceScope.cancel()
        PlaybackEffectsBridge.detachServiceCallbacks()
        PlaybackEffectsBridge.resetWaveform()
        runCatching { equalizer?.release() }
        equalizer = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
