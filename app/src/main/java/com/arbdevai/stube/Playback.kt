package com.arbdevai.stube

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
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
    val playbackSpeed: Float = 1f,
    // Izin notifikasi ditolak user (Android 13+): pemutaran tetap
    // jalan, tapi panel media/notifikasi mungkin tidak tampil.
    // Ditampilkan jujur di player, bukan disembunyikan.
    val notificationPermissionDenied: Boolean = false
)

// Kunci extras MediaItem: MediaController hanya bisa mengirim
// MediaItem, jadi URL audio terpisah + identitas halaman dibawa di
// extras metadata dan dibaca MediaSource.Factory di service.
private const val EXTRA_AUDIO_URL = "stube_audio_url"
private const val EXTRA_PAGE_URL = "stube_page_url"
private const val EXTRA_THUMBNAIL = "stube_thumbnail"
private const val EXTRA_UPLOADER_AVATAR = "stube_uploader_avatar"
private const val EXTRA_IS_LIVE = "stube_is_live"
private const val EXTRA_VIEW_COUNT = "stube_view_count"
private const val EXTRA_EXTRACTION_MS = "stube_extraction_ms"

/**
 * Fasad UI ke pemutaran. Player TIDAK dimiliki UI/singleton ini:
 * ExoPlayer + MediaSession dimiliki [PlaybackService]
 * (MediaSessionService foreground). UI hanya memegang
 * [MediaController] dan mengirim perintah lewat controller itu.
 *
 * Akar bukti HP 2026-12-23 17:09 (dumpsys media_session
 * 0 sessions, panel status bar tidak bisa mengontrol, lagu macet
 * di latar): player dulu dibuat singleton UI dan service hanya
 * di-startService tanpa controller yang terhubung, jadi service
 * tidak pernah jadi foreground, sesi tidak terdaftar aktif, dan
 * service bisa dibunuh sistem lalu onDestroy melepas player.
 */
object PlayerController {
    private var appContext: Context? = null
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var resolved: ResolvedVideo? = null
    private var pendingPlay: Triple<ResolvedVideo, QualityOption, Long>? = null
    private var pendingAction: (() -> Unit)? = null

    // Handler antrean Berikutnya/sebelumnya milik UI (ranker +
    // adapter di MainActivity). Tombol next/prev notifikasi dan
    // panel media masuk lewat custom command service lalu ke sini.
    // Activity mati = handler kosong, service mencatatnya di log.
    private var onNextRequest: (() -> Unit)? = null
    private var onPreviousRequest: (() -> Unit)? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state

    // Player untuk PlayerView = MediaController yang terhubung
    // (null sebelum terhubung/sesudah dilepas). PlayerSurface
    // mengamati flow ini, bukan membuat player sendiri.
    private val _player = MutableStateFlow<Player?>(null)
    val playerFlow: StateFlow<Player?> = _player

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val current = controller
            // Stop dari notifikasi/panel saat UI terbuka: item
            // dikosongkan service, UI harus ikut bersih, bukan
            // miniplayer hantu yang tidak bisa diputar.
            if (playbackState == Player.STATE_IDLE &&
                current != null && current.mediaItemCount == 0 &&
                pendingPlay == null &&
                _state.value.mode != PlayerMode.NONE
            ) {
                Log.i("STubePlayback", "sesi berhenti, UI direset")
                resolved = null
                _state.value = PlayerUiState(
                    playbackSpeed = _state.value.playbackSpeed,
                    notificationPermissionDenied =
                        _state.value.notificationPermissionDenied
                )
                return
            }
            _state.value = _state.value.copy(
                buffering = playbackState == Player.STATE_BUFFERING,
                durationMs = current?.let { knownDurationMs(it) }
                    ?: _state.value.durationMs,
                isLive = _state.value.isLive ||
                    (current?.isCurrentMediaItemLive == true),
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
            val current = controller ?: return
            _state.value = _state.value.copy(
                durationMs = knownDurationMs(current),
                isLive = _state.value.isLive ||
                    current.isCurrentMediaItemLive
            )
        }

        override fun onPlayerError(error: PlaybackException) {
            // Keputusan retry vs error final milik service (dia
            // yang tahu jatah retry); di sini hanya dicatat agar
            // tidak senyap. State error diisi service lewat
            // onPlaybackErrorFinal/onPlaybackRetrying.
            Log.w(
                "STubePlayback",
                "controller error ${error.errorCodeName}"
            )
        }
    }

    /** Hubungkan MediaController ke PlaybackService (idempotent). */
    fun connect(context: Context) {
        if (controller != null || controllerFuture != null) return
        val app = context.applicationContext
        appContext = app
        val token = SessionToken(
            app, ComponentName(app, PlaybackService::class.java)
        )
        val future = MediaController.Builder(app, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(c: MediaController) {
                    Log.i("STubePlayback", "controller terputus")
                    if (controller === c) {
                        controller = null
                        controllerFuture = null
                        _player.value = null
                    }
                }
            })
            .buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val connected = future.get()
                controller = connected
                _player.value = connected
                connected.addListener(playerListener)
                Log.i(
                    "STubePlayback",
                    "controller terhubung items=" +
                        connected.mediaItemCount
                )
                resyncFromController(connected)
                flushPending(connected)
            } catch (e: Exception) {
                Log.w(
                    "STubePlayback",
                    "gagal menghubungkan controller: " +
                        e.javaClass.simpleName
                )
                if (controllerFuture === future) controllerFuture = null
                if (_state.value.mode != PlayerMode.NONE) {
                    _state.value = _state.value.copy(
                        buffering = false,
                        error = "Gagal menghubungkan pemutar. " +
                            "Coba lagi."
                    )
                }
            }
        }, ContextCompat.getMainExecutor(app))
    }

    /**
     * Lepas controller (activity hancur / stop dari UI). Service
     * yang sedang memutar tetap foreground dan jalan; service
     * idle tanpa controller akan dihancurkan sistem/Media3.
     */
    fun disconnect() {
        controller?.removeListener(playerListener)
        controller = null
        _player.value = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }

    private fun flushPending(connected: MediaController) {
        pendingPlay?.let { (video, quality, startMs) ->
            pendingPlay = null
            executePlay(connected, video, quality, startMs)
        }
        pendingAction?.let { action ->
            pendingAction = null
            action()
        }
    }

    /**
     * Sinkronkan UI dari sesi yang sudah ada (mis. kembali ke
     * aplikasi saat lagu jalan di latar / activity dibuat ulang).
     */
    private fun resyncFromController(connected: MediaController) {
        if (pendingPlay != null) return
        val item = connected.currentMediaItem
        if (item == null || connected.mediaItemCount == 0) {
            if (_state.value.mode != PlayerMode.NONE) {
                // Sesi sudah berhenti saat UI pergi (stop dari
                // notifikasi): jangan tampilkan player hantu.
                resolved = null
                _state.value = PlayerUiState(
                    playbackSpeed = _state.value.playbackSpeed,
                    notificationPermissionDenied =
                        _state.value.notificationPermissionDenied
                )
            }
            return
        }
        if (_state.value.mode != PlayerMode.NONE &&
            _state.value.url == item.mediaId
        ) {
            refreshPosition()
            return
        }
        val metadata = item.mediaMetadata
        val extras = metadata.extras
        _state.value = PlayerUiState(
            mode = PlayerMode.MINI,
            title = metadata.title?.toString() ?: "",
            uploader = metadata.artist?.toString() ?: "",
            thumbnail = extras?.getString(EXTRA_THUMBNAIL),
            extractionMs = extras?.getLong(EXTRA_EXTRACTION_MS) ?: 0,
            isPlaying = connected.isPlaying,
            positionMs = connected.currentPosition.coerceAtLeast(0),
            durationMs = knownDurationMs(connected),
            buffering = connected.playbackState ==
                Player.STATE_BUFFERING,
            url = extras?.getString(EXTRA_PAGE_URL)
                ?: item.mediaId,
            viewCount = extras?.getLong(EXTRA_VIEW_COUNT) ?: 0,
            isLive = (extras?.getBoolean(EXTRA_IS_LIVE) == true) ||
                connected.isCurrentMediaItemLive,
            uploaderAvatar =
                extras?.getString(EXTRA_UPLOADER_AVATAR),
            ended = connected.playbackState == Player.STATE_ENDED,
            playbackSpeed = connected.playbackParameters.speed,
            notificationPermissionDenied =
                _state.value.notificationPermissionDenied
        )
        Log.i("STubePlayback", "resync sesi aktif ke miniplayer")
    }

    // Live / belum siap: duration == C.TIME_UNSET. Jangan dipaksa
    // 0 lalu ditampilkan 0:00; UI memakai isLive untuk badge LIVE.
    private fun knownDurationMs(player: Player): Long =
        if (player.duration == C.TIME_UNSET) {
            0
        } else {
            player.duration.coerceAtLeast(0)
        }

    fun play(
        context: Context,
        video: ResolvedVideo,
        startPositionMs: Long = 0
    ) {
        resolved = video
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
            playbackSpeed = _state.value.playbackSpeed,
            notificationPermissionDenied =
                _state.value.notificationPermissionDenied
        )
        pendingPlay = Triple(video, quality, startPositionMs)
        connect(context)
        controller?.let { flushPending(it) }
    }

    private fun executePlay(
        connected: MediaController,
        video: ResolvedVideo,
        quality: QualityOption,
        startPositionMs: Long
    ) {
        Log.i(
            "STubePlayback",
            "play quality=${quality.height} live=${video.isLive}"
        )
        connected.setMediaItem(
            buildMediaItem(video, quality),
            if (video.isLive) 0 else startPositionMs.coerceAtLeast(0)
        )
        connected.prepare()
        connected.setPlaybackSpeed(_state.value.playbackSpeed)
        connected.playWhenReady = true
    }

    private fun buildMediaItem(
        video: ResolvedVideo,
        quality: QualityOption
    ): MediaItem {
        val extras = Bundle().apply {
            quality.audioUrl?.let { putString(EXTRA_AUDIO_URL, it) }
            putString(EXTRA_PAGE_URL, video.url)
            video.thumbnail?.let { putString(EXTRA_THUMBNAIL, it) }
            video.uploaderAvatar?.let {
                putString(EXTRA_UPLOADER_AVATAR, it)
            }
            putBoolean(EXTRA_IS_LIVE, video.isLive)
            putLong(EXTRA_VIEW_COUNT, video.viewCount)
            putLong(EXTRA_EXTRACTION_MS, video.extractionMs)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.uploader)
            .setExtras(extras)
            .apply {
                video.thumbnail?.let { setArtworkUri(it.toUri()) }
            }
            .build()
        return MediaItem.Builder()
            .setMediaId(video.url)
            .setUri(quality.videoUrl)
            .setMediaMetadata(metadata)
            .build()
    }

    fun switchQuality(context: Context, quality: QualityOption) {
        val video = resolved ?: return
        _state.value = _state.value.copy(
            quality = quality, buffering = true
        )
        pendingPlay?.let {
            pendingPlay = Triple(video, quality, it.third)
            return
        }
        val connected = controller
        if (connected == null) {
            pendingPlay = Triple(
                video, quality, _state.value.positionMs
            )
            connect(context)
            return
        }
        val position = connected.currentPosition
        val wasPlaying = connected.playWhenReady
        connected.setMediaItem(buildMediaItem(video, quality), position)
        connected.prepare()
        connected.playWhenReady = wasPlaying
    }

    fun setMode(mode: PlayerMode) {
        _state.value = _state.value.copy(mode = mode)
    }

    fun setNotificationPermissionDenied(denied: Boolean) {
        if (_state.value.notificationPermissionDenied != denied) {
            _state.value = _state.value.copy(
                notificationPermissionDenied = denied
            )
        }
    }

    fun setQueueHandlers(
        onNext: (() -> Unit)?,
        onPrevious: (() -> Unit)?
    ) {
        onNextRequest = onNext
        onPreviousRequest = onPrevious
    }

    /** Dipanggil service dari tombol next notifikasi/panel. */
    fun requestNext(): Boolean {
        val handler = onNextRequest
        if (handler == null) {
            Log.w(
                "STubePlayback",
                "next dari panel: handler antrean tidak ada " +
                    "(activity mati)"
            )
            return false
        }
        handler()
        return true
    }

    /** Dipanggil service dari tombol prev notifikasi/panel. */
    fun requestPrevious(): Boolean {
        val handler = onPreviousRequest ?: return false
        handler()
        return true
    }

    /** Service: error stream sedang dicoba lagi (bukan final). */
    fun onPlaybackRetrying() {
        if (_state.value.mode != PlayerMode.NONE) {
            _state.value = _state.value.copy(
                buffering = true, error = null
            )
        }
    }

    /** Service: jatah retry habis, error ditampilkan jujur. */
    fun onPlaybackErrorFinal(message: String) {
        if (_state.value.mode != PlayerMode.NONE) {
            _state.value = _state.value.copy(
                error = message, buffering = false
            )
        }
    }

    private fun withController(action: (MediaController) -> Unit) {
        val connected = controller
        if (connected != null) {
            action(connected)
            return
        }
        // Belum terhubung (mis. baru kembali ke aplikasi):
        // antrekan perintahnya, jangan hilang diam-diam.
        pendingAction = { controller?.let(action) }
        appContext?.let { connect(it) }
    }

    fun togglePlayPause() {
        if (_state.value.ended) {
            replay()
            return
        }
        withController { connected ->
            if (connected.isPlaying) {
                connected.pause()
            } else {
                connected.play()
            }
        }
    }

    fun replay() {
        _state.value = _state.value.copy(ended = false, error = null)
        withController { connected ->
            connected.seekTo(0)
            connected.playWhenReady = true
        }
    }

    fun retry() {
        _state.value = _state.value.copy(
            error = null, buffering = true
        )
        withController { connected ->
            // Service mereset jatah retry lalu prepare ulang.
            connected.sendCustomCommand(
                SessionCommand(PlaybackPolicy.ACTION_RETRY, Bundle.EMPTY),
                Bundle.EMPTY
            )
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _state.value = _state.value.copy(playbackSpeed = speed)
        controller?.setPlaybackSpeed(speed)
    }

    fun seekBy(deltaMs: Long) {
        val duration = _state.value.durationMs
        if (duration <= 0) return
        val connected = controller ?: return
        val target = (connected.currentPosition + deltaMs)
            .coerceIn(0, duration)
        connected.seekTo(target)
        if (target < duration) {
            _state.value = _state.value.copy(ended = false)
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        val duration = _state.value.durationMs
        if (duration <= 0 || positionMs < duration) {
            _state.value = _state.value.copy(ended = false)
        }
    }

    fun refreshPosition() {
        val connected = controller ?: return
        if (_state.value.mode == PlayerMode.NONE) return
        _state.value = _state.value.copy(
            positionMs = connected.currentPosition.coerceAtLeast(0),
            durationMs = knownDurationMs(connected),
            isPlaying = connected.isPlaying,
            isLive = _state.value.isLive ||
                connected.isCurrentMediaItemLive
        )
    }

    /**
     * Stop dari UI (tutup miniplayer): hentikan + kosongkan item
     * lewat controller, lalu lepas controller agar service idle
     * benar-benar dihancurkan dan sesi dibersihkan.
     */
    fun stop(context: Context) {
        pendingPlay = null
        pendingAction = null
        resolved = null
        _state.value = PlayerUiState(
            playbackSpeed = _state.value.playbackSpeed,
            notificationPermissionDenied =
                _state.value.notificationPermissionDenied
        )
        val connected = controller
        if (connected != null) {
            connected.stop()
            connected.clearMediaItems()
            disconnect()
        } else {
            context.stopService(
                Intent(context, PlaybackService::class.java)
            )
        }
        Log.i("STubePlayback", "stop dari UI, sesi dibersihkan")
    }
}

/**
 * MediaSource.Factory service: MediaItem dari controller membawa
 * URL video di uri dan URL audio terpisah di extras; di sini
 * keduanya digabung MergingMediaSource seperti sebelumnya.
 * Tanpa audio terpisah, perilaku DefaultMediaSourceFactory
 * (progressive/HLS sesuai uri) dipakai apa adanya.
 */
private class STubeMediaSourceFactory(
    private val httpFactory: DefaultHttpDataSource.Factory
) : DefaultMediaSourceFactory(httpFactory, DefaultExtractorsFactory()) {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val audioUrl = mediaItem.mediaMetadata.extras
            ?.getString(EXTRA_AUDIO_URL)
            ?: return super.createMediaSource(mediaItem)
        val progressive = ProgressiveMediaSource.Factory(httpFactory)
        val videoSource = progressive.createMediaSource(mediaItem)
        val audioSource = progressive.createMediaSource(
            MediaItem.Builder().setUri(audioUrl).build()
        )
        return MergingMediaSource(videoSource, audioSource)
    }
}

/**
 * Pemilik ExoPlayer + MediaSession. MediaSessionService yang
 * mengurus promosi foreground + notifikasi media saat memutar,
 * panel status bar/lockscreen, dan tombol headset/media button
 * lewat sesi platform. UI terhubung sebagai MediaController.
 */
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var errorRetries = 0
    private val retryHandler = Handler(Looper.getMainLooper())

    private val nextCommand = SessionCommand(
        PlaybackPolicy.ACTION_NEXT, Bundle.EMPTY
    )
    private val previousCommand = SessionCommand(
        PlaybackPolicy.ACTION_PREVIOUS, Bundle.EMPTY
    )
    private val stopCommand = SessionCommand(
        PlaybackPolicy.ACTION_STOP, Bundle.EMPTY
    )
    private val retryCommand = SessionCommand(
        PlaybackPolicy.ACTION_RETRY, Bundle.EMPTY
    )

    override fun onCreate() {
        super.onCreate()
        val httpFactory = DefaultHttpDataSource.Factory()
            // Timeout longgar jaringan packet-loss user; default
            // 8 dtk terlalu cepat menyerah di latar belakang.
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
            )
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(STubeMediaSourceFactory(httpFactory))
            .setHandleAudioBecomingNoisy(true)
            // WAKE_MODE_NETWORK menahan wake lock CPU+WiFi selama
            // memutar (izin WAKE_LOCK di manifest). Tanpa ini
            // stream macet saat latar belakang/layar mati.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // Audio focus ditangani ExoPlayer: aplikasi lain
            // mengambil fokus = duck/pause, fokus kembali =
            // resume sopan hanya bila sebelumnya memutar.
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
        exo.addListener(playerListener(exo))
        player = exo

        val sessionActivity = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
        // Tombol panel/notifikasi: prev + next antrean STube
        // (antrean bukan playlist player, jadi custom command)
        // + stop yang membersihkan sesi. Play/pause bawaan sesi.
        val mediaButtons = listOf(
            CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                .setDisplayName("Sebelumnya")
                .setSessionCommand(previousCommand)
                .build(),
            CommandButton.Builder(CommandButton.ICON_NEXT)
                .setDisplayName("Berikutnya")
                .setSessionCommand(nextCommand)
                .build(),
            CommandButton.Builder(CommandButton.ICON_STOP)
                .setDisplayName("Berhenti")
                .setSessionCommand(stopCommand)
                .build()
        )
        val built = MediaSession.Builder(this, exo)
            .setSessionActivity(sessionActivity)
            .setCallback(sessionCallback())
            .setMediaButtonPreferences(mediaButtons)
            .build()
        session = built
        // Daftarkan sesi ke service agar notifikasi + promosi
        // foreground dikelola MediaSessionService sejak awal,
        // bukan menunggu controller tertentu.
        addSession(built)
        // Nama method Builder Media3 1.11: setChannelName(resId),
        // ikon kecil lewat provider.setSmallIcon sesudah build
        // (CI 51306940599 merah: setChannelNameResourceId dan
        // setSmallIconResourceId tidak ada).
        val notificationProvider =
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("stube_playback")
                .setChannelName(R.string.playback_channel_name)
                .build()
        notificationProvider.setSmallIcon(R.drawable.ic_headphones)
        setMediaNotificationProvider(notificationProvider)
        Log.i("STubePlayback", "service dibuat, sesi terdaftar")
    }

    private fun playerListener(exo: ExoPlayer): Player.Listener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    errorRetries = 0
                }
                Log.i(
                    "STubePlayback",
                    "state=$playbackState " +
                        "playWhenReady=${exo.playWhenReady}"
                )
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                errorRetries = 0
            }

            override fun onPlayerError(error: PlaybackException) {
                // Jaringan packet-loss: error stream di latar
                // dicoba lagi terbatas jeda naik; habis jatah
                // error tampil jujur di UI + log, tidak senyap.
                Log.w(
                    "STubePlayback",
                    "error ${error.errorCodeName} " +
                        "retry=$errorRetries " +
                        "playWhenReady=${exo.playWhenReady}"
                )
                if (PlaybackPolicy.shouldRetryError(
                        errorRetries, exo.playWhenReady
                    )
                ) {
                    errorRetries++
                    PlayerController.onPlaybackRetrying()
                    val delay = PlaybackPolicy.retryDelayMs(
                        errorRetries
                    )
                    retryHandler.postDelayed({
                        if (player === exo && exo.playWhenReady) {
                            Log.i(
                                "STubePlayback",
                                "retry prepare ke-$errorRetries"
                            )
                            exo.prepare()
                            exo.playWhenReady = true
                        }
                    }, delay)
                } else {
                    PlayerController.onPlaybackErrorFinal(
                        "Gagal memutar: " + error.errorCodeName
                    )
                }
            }
        }

    private fun sessionCallback(): MediaSession.Callback =
        object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                Log.i(
                    "STubePlayback",
                    "controller masuk: ${controller.packageName}"
                )
                return MediaSession.ConnectionResult
                    .AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(
                        MediaSession.ConnectionResult
                            .DEFAULT_SESSION_COMMANDS.buildUpon()
                            .add(nextCommand)
                            .add(previousCommand)
                            .add(stopCommand)
                            .add(retryCommand)
                            .build()
                    )
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (PlaybackPolicy.parseSessionAction(
                    customCommand.customAction
                )) {
                    PlaybackPolicy.SessionAction.NEXT -> {
                        Log.i(
                            "STubePlayback",
                            "next dari panel/notifikasi"
                        )
                        PlayerController.requestNext()
                    }
                    PlaybackPolicy.SessionAction.PREVIOUS -> {
                        Log.i(
                            "STubePlayback",
                            "prev dari panel/notifikasi"
                        )
                        if (!PlayerController.requestPrevious()) {
                            // Tidak ada riwayat antrean: prev =
                            // ulang dari awal, perilaku standar.
                            player?.seekTo(0)
                        }
                    }
                    PlaybackPolicy.SessionAction.STOP -> {
                        Log.i(
                            "STubePlayback",
                            "stop dari panel/notifikasi"
                        )
                        stopPlaybackAndSelf()
                    }
                    PlaybackPolicy.SessionAction.RETRY -> {
                        Log.i(
                            "STubePlayback",
                            "retry manual dari UI"
                        )
                        errorRetries = 0
                        player?.let {
                            it.prepare()
                            it.playWhenReady = true
                        }
                    }
                    PlaybackPolicy.SessionAction.UNKNOWN -> {
                        Log.w(
                            "STubePlayback",
                            "custom command tidak dikenal: " +
                                customCommand.customAction
                        )
                    }
                }
                return Futures.immediateFuture(
                    SessionResult(SessionResult.RESULT_SUCCESS)
                )
            }
        }

    /**
     * Stop dari notifikasi/panel: hentikan, kosongkan item,
     * cabut notifikasi foreground, lalu stopSelf. Sesi dilepas
     * di onDestroy saat service benar-benar hancur (sesudah
     * controller UI juga lepas).
     */
    private fun stopPlaybackAndSelf() {
        retryHandler.removeCallbacksAndMessages(null)
        player?.stop()
        player?.clearMediaItems()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Digeser dari recent: sedang memutar = foreground
        // service + notifikasi menjaga sesi; tidak memutar =
        // berhenti bersih, tidak ada service zombie.
        val exo = player
        val stop = exo == null || PlaybackPolicy
            .shouldStopOnTaskRemoved(
                exo.playWhenReady, exo.mediaItemCount
            )
        Log.i(
            "STubePlayback",
            "task removed stop=$stop " +
                "playWhenReady=${exo?.playWhenReady}"
        )
        if (stop) {
            stopPlaybackAndSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        Log.i("STubePlayback", "service hancur, sesi dilepas")
        retryHandler.removeCallbacksAndMessages(null)
        session?.let {
            removeSession(it)
            it.release()
        }
        session = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
