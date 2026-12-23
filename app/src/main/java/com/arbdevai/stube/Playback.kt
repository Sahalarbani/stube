package com.arbdevai.stube

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class PlayerMode { NONE, EXPANDED, MINI }

data class PlayerUiState(
    val mode: PlayerMode = PlayerMode.NONE,
    val title: String = "",
    val uploader: String = "",
    val thumbnail: String? = null,
    val qualities: List<QualityOption> = emptyList(),
    val quality: QualityOption? = null,
    val extractionMs: Long = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val buffering: Boolean = false,
    val error: String? = null,
    val url: String = "",
    val viewCount: Long = 0,
    val isLive: Boolean = false,
    val uploaderAvatar: String? = null,
    val ended: Boolean = false,
    val playbackSpeed: Float = 1f
)

/**
 * Pemilik tunggal ExoPlayer. Player hidup di service agar background dan
 * layar mati tetap jalan; UI hanya menempelkan PlayerView ke player ini.
 */
object PlayerController {
    private var player: ExoPlayer? = null
    private var resolved: ResolvedVideo? = null
    private var errorRetries = 0
    private val retryHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state

    fun ensurePlayer(context: Context): ExoPlayer {
        player?.let { return it }
        // Diagnosis macet background (HP user 2026-12-23 17:02):
        // izin WAKE_LOCK ada di manifest tapi wake mode TIDAK
        // pernah dipasang, jadi CPU/WiFi boleh tidur saat latar
        // belakang/layar mati dan stream macet. WAKE_MODE_NETWORK
        // menahan wake lock CPU+WiFi selama memutar. Audio focus
        // juga belum ditangani, dan buffer default pendek untuk
        // jaringan packet-loss user.
        val created = ExoPlayer.Builder(context.applicationContext)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        60_000, 120_000, 2_500, 5_000
                    )
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .build()
        created.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    errorRetries = 0
                }
                _state.value = _state.value.copy(
                    buffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = knownDurationMs(created),
                    isLive = _state.value.isLive || created.isCurrentMediaItemLive,
                    ended = playbackState == Player.STATE_ENDED,
                    error = if (playbackState == Player.STATE_READY) {
                        null
                    } else {
                        _state.value.error
                    }
                )
            }

            override fun onTimelineChanged(
                timeline: androidx.media3.common.Timeline,
                reason: Int
            ) {
                _state.value = _state.value.copy(
                    durationMs = knownDurationMs(created),
                    isLive = _state.value.isLive || created.isCurrentMediaItemLive
                )
            }

            override fun onPlayerError(
                error: androidx.media3.common.PlaybackException
            ) {
                // Jaringan packet-loss: error stream di background
                // dulu berhenti total tanpa pemulihan (macet
                // sendiri). Coba lagi terbatas dengan jeda naik;
                // habis jatah baru error ditampilkan jujur.
                Log.w(
                    "STubePlayback",
                    "error ${error.errorCodeName} " +
                        "retry=$errorRetries"
                )
                if (created.playWhenReady && errorRetries < 3) {
                    errorRetries++
                    _state.value = _state.value.copy(
                        buffering = true, error = null
                    )
                    retryHandler.postDelayed({
                        if (player === created &&
                            created.playWhenReady
                        ) {
                            created.prepare()
                            created.playWhenReady = true
                        }
                    }, errorRetries * 2_000L)
                } else {
                    _state.value = _state.value.copy(
                        error = "Gagal memutar: " +
                            error.errorCodeName,
                        buffering = false
                    )
                }
            }
        })
        player = created
        return created
    }

    fun currentPlayer(): ExoPlayer? = player

    // Live / belum siap: exo.duration == C.TIME_UNSET. Jangan dipaksa 0
    // lalu ditampilkan sebagai 0:00; UI memakai isLive untuk badge LIVE.
    private fun knownDurationMs(exo: ExoPlayer): Long =
        if (exo.duration == C.TIME_UNSET) 0 else exo.duration.coerceAtLeast(0)

    fun play(
        context: Context,
        video: ResolvedVideo,
        startPositionMs: Long = 0
    ) {
        resolved = video
        errorRetries = 0
        val quality = video.qualities.firstOrNull { it.height <= 720 }
            ?: video.qualities.last()
        _state.value = PlayerUiState(
            mode = PlayerMode.EXPANDED,
            title = video.title,
            uploader = video.uploader,
            thumbnail = video.thumbnail,
            qualities = video.qualities,
            quality = quality,
            extractionMs = video.extractionMs,
            buffering = true,
            url = video.url,
            viewCount = video.viewCount,
            isLive = video.isLive,
            uploaderAvatar = video.uploaderAvatar,
            playbackSpeed = _state.value.playbackSpeed
        )
        context.startService(Intent(context, PlaybackService::class.java))
        val exo = ensurePlayer(context)
        exo.setMediaSource(buildSource(video, quality))
        exo.prepare()
        // Lanjutkan posisi terakhir dari riwayat lokal (0 = awal).
        if (startPositionMs > 0 && !video.isLive) {
            exo.seekTo(startPositionMs)
        }
        exo.setPlaybackSpeed(_state.value.playbackSpeed)
        exo.playWhenReady = true
    }

    fun switchQuality(context: Context, quality: QualityOption) {
        val video = resolved ?: return
        val exo = ensurePlayer(context)
        val position = exo.currentPosition
        val wasPlaying = exo.playWhenReady
        exo.setMediaSource(buildSource(video, quality))
        exo.prepare()
        exo.seekTo(position)
        exo.playWhenReady = wasPlaying
        _state.value = _state.value.copy(quality = quality, buffering = true)
    }

    private fun buildSource(
        video: ResolvedVideo,
        quality: QualityOption
    ): androidx.media3.exoplayer.source.MediaSource {
        val factory = ProgressiveMediaSource.Factory(
            DefaultHttpDataSource.Factory()
                // Timeout longgar jaringan packet-loss user;
                // default 8 dtk terlalu cepat menyerah di latar.
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(30_000)
                .setAllowCrossProtocolRedirects(true)
                .setUserAgent(
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
                )
        )
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.uploader)
            .apply {
                video.thumbnail?.let { setArtworkUri(it.toUri()) }
            }
            .build()
        val videoItem = MediaItem.Builder()
            .setUri(quality.videoUrl)
            .setMediaMetadata(metadata)
            .build()
        val videoSource = factory.createMediaSource(videoItem)
        val audioUrl = quality.audioUrl ?: return videoSource
        val audioSource = factory.createMediaSource(
            MediaItem.Builder().setUri(audioUrl).build()
        )
        return MergingMediaSource(videoSource, audioSource)
    }

    fun setMode(mode: PlayerMode) {
        _state.value = _state.value.copy(mode = mode)
    }

    fun togglePlayPause() {
        val exo = player ?: return
        if (_state.value.ended) {
            replay()
        } else if (exo.isPlaying) {
            exo.pause()
        } else {
            exo.play()
        }
    }

    fun replay() {
        val exo = player ?: return
        exo.seekTo(0)
        exo.playWhenReady = true
        _state.value = _state.value.copy(ended = false, error = null)
    }

    fun retry() {
        val exo = player ?: return
        _state.value = _state.value.copy(error = null, buffering = true)
        exo.prepare()
        exo.playWhenReady = true
    }

    fun setPlaybackSpeed(speed: Float) {
        player?.setPlaybackSpeed(speed)
        _state.value = _state.value.copy(playbackSpeed = speed)
    }

    fun seekBy(deltaMs: Long) {
        val exo = player ?: return
        val duration = knownDurationMs(exo)
        if (duration <= 0) return
        val target = (exo.currentPosition + deltaMs).coerceIn(0, duration)
        exo.seekTo(target)
        if (target < duration) {
            _state.value = _state.value.copy(ended = false)
        }
    }

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs)
        val duration = _state.value.durationMs
        if (duration <= 0 || positionMs < duration) {
            _state.value = _state.value.copy(ended = false)
        }
    }

    fun refreshPosition() {
        val exo = player ?: return
        _state.value = _state.value.copy(
            positionMs = exo.currentPosition.coerceAtLeast(0),
            durationMs = knownDurationMs(exo),
            isPlaying = exo.isPlaying,
            isLive = _state.value.isLive || exo.isCurrentMediaItemLive
        )
    }

    fun stop(context: Context) {
        player?.stop()
        player?.clearMediaItems()
        resolved = null
        _state.value = PlayerUiState()
        context.stopService(Intent(context, PlaybackService::class.java))
    }

    fun release() {
        player?.release()
        player = null
    }
}

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = PlayerController.ensurePlayer(this)
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(pending)
            .build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build()
        )
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Layar mati / aplikasi digeser: musik tetap jalan selama playing.
        val player = PlayerController.currentPlayer()
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        session?.release()
        session = null
        PlayerController.release()
        super.onDestroy()
    }
}
