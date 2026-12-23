package com.arbdevai.stube

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * MediaSource.Factory service: MediaItem dari controller membawa
 * URL stream video di uri dan URL audio terpisah di extras; di
 * sini keduanya digabung MergingMediaSource (progressive).
 * DefaultMediaSourceFactory final di Media3 1.11.2 (terverifikasi
 * dari source artefak resmi), jadi implement interface langsung.
 */
private class STubeMediaSourceFactory(
    httpFactory: DefaultHttpDataSource.Factory
) : MediaSource.Factory {
    private val progressive =
        ProgressiveMediaSource.Factory(httpFactory)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val videoSource = progressive.createMediaSource(mediaItem)
        val audioUrl = mediaItem.mediaMetadata.extras
            ?.getString(MediaItems.EXTRA_AUDIO_URL)
            ?: return videoSource
        val audioSource = progressive.createMediaSource(
            MediaItem.Builder().setUri(audioUrl).build()
        )
        return MergingMediaSource(videoSource, audioSource)
    }

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider
    ): MediaSource.Factory {
        progressive.setDrmSessionManagerProvider(
            drmSessionManagerProvider
        )
        return this
    }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy
    ): MediaSource.Factory {
        progressive.setLoadErrorHandlingPolicy(
            loadErrorHandlingPolicy
        )
        return this
    }

    // CONTENT_TYPE_OTHER DISENGAJA: factory ini hanya progressive
    // (video+audio URL langsung dari extractor). Tidak ada jalur
    // DASH/HLS di STube (grep mpd/m3u8/dash/hls kosong, extractor
    // hanya memberi stream progressive), jadi tidak ada yang
    // bergantung pada factory ini untuk manifest adaptif.
    override fun getSupportedTypes(): IntArray =
        intArrayOf(C.CONTENT_TYPE_OTHER)
}

/**
 * Pemilik ExoPlayer + MediaSession + antrean pemutaran.
 * MediaSessionService mengurus promosi foreground + notifikasi
 * media, panel status bar/lockscreen, dan tombol headset lewat
 * sesi platform. UI hanya terhubung sebagai MediaController.
 *
 * Akar bukti HP 2026-12-23 17:09 (dumpsys media_session
 * 0 sessions, panel tidak bisa mengontrol, lagu macet di latar):
 * player dulu dimiliki singleton UI dan service hanya
 * di-startService tanpa controller terhubung, jadi service tidak
 * pernah foreground dan bisa dibunuh sistem.
 *
 * Antrean dimiliki service ini (PlaybackQueue): tombol next/prev
 * panel/notifikasi/headset adalah perintah STANDAR Player
 * (seekToNext/seekToPrevious/stop) yang ditangani QueuePlayer,
 * bukan custom command dan bukan handler UI — tetap bekerja saat
 * activity mati. Autoplay lanjut antrean juga di sini, bukan
 * menunggu UI mengamati STATE_ENDED.
 */
class PlaybackService : MediaSessionService() {
    private var exo: ExoPlayer? = null
    private var session: MediaSession? = null
    private val queue = PlaybackQueue()
    private val scope = CoroutineScope(
        Dispatchers.Main + SupervisorJob()
    )
    private val handler = Handler(Looper.getMainLooper())

    private var errorRetries = 0
    private var retryPending = false
    private var finalError: String? = null
    private var behindLiveRecoveredUrl: String? = null
    private var preferredQualityHeight = 720
    private var transitionGeneration = 0
    private var resolveJob: Job? = null
    private var prefetched: Pair<String, ResolvedVideo>? = null
    // Sinkron antrean yang tiba sebelum service berpindah ke
    // video itu (build antrean UI mulai sebelum resolve/play
    // selesai): disimpan, diterapkan saat transisi ke URL itu.
    // Tanpa ini sinkron provisional ditolak dan antrean service
    // kosong = next/autoplay mati walau antrean UI penuh.
    private var pendingSync: MediaItems.QueueSync? = null
    private var prefetchJob: Job? = null
    private var prefetchUrl: String? = null
    private var stopping = false
    // Callback retry + cek prefetch disimpan eksplisit agar
    // bisa dibatalkan satu-satu tanpa membunuh callback lain.
    private var retryRunnable: Runnable? = null
    private var prefetchCheckRunnable: Runnable? = null
    private var queuePlayer: QueuePlayer? = null

    /**
     * Putaran yang menunggu bukti STATE_READY sebelum dicatat ke
     * DB personal. Stream 403/gagal tidak pernah sampai READY,
     * jadi tidak tercatat sebagai tontonan.
     */
    private data class PendingRecord(
        val video: ResolvedVideo,
        val source: PlaySource,
        val sessionId: String
    )

    private var pendingRecord: PendingRecord? = null

    private fun cancelRetry() {
        retryRunnable?.let { handler.removeCallbacks(it) }
        retryRunnable = null
        retryPending = false
    }

    private fun cancelPrefetchCheck() {
        prefetchCheckRunnable?.let { handler.removeCallbacks(it) }
        prefetchCheckRunnable = null
    }

    private val syncQueueCommand = SessionCommand(
        MediaItems.ACTION_SYNC_QUEUE, Bundle.EMPTY
    )

    /**
     * Player yang dilihat sesi/controller: ExoPlayer satu item
     * (stream ter-resolve) + antrean halaman milik service.
     * Perintah standar next/prev/stop diterjemahkan ke antrean;
     * sisanya diteruskan apa adanya ke ExoPlayer.
     */
    private inner class QueuePlayer(
        delegate: ExoPlayer
    ) : ForwardingPlayer(delegate) {
        // ForwardingPlayer tidak memberi tahu listener bila
        // perintah tersedia berubah karena antrean service
        // berubah; listener dilacak sendiri dan diberi tahu
        // eksplisit lewat notifyCommandsChanged().
        private val listeners = mutableSetOf<Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            listeners += listener
            super.addListener(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            listeners -= listener
            super.removeListener(listener)
        }

        fun notifyCommandsChanged() {
            val commands = availableCommands
            listeners.toList().forEach {
                it.onAvailableCommandsChanged(commands)
            }
        }

        override fun seekToNext() = playNext(PlaySource.MANUAL)
        override fun seekToNextMediaItem() =
            playNext(PlaySource.MANUAL)

        override fun seekToPrevious() = playPrevious()
        override fun seekToPreviousMediaItem() = playPrevious()

        override fun stop() = stopPlayback()

        override fun hasNextMediaItem(): Boolean = queue.hasNext
        override fun hasPreviousMediaItem(): Boolean =
            queue.hasPrevious

        // Perintah next/prev/stop mengikuti isi antrean: hanya
        // tersedia bila memang ada tujuannya. Stop tersedia
        // selama ada item (termasuk pause), hilang saat kosong.
        override fun getAvailableCommands(): Player.Commands {
            val builder = super.getAvailableCommands().buildUpon()
                .removeAll(
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_STOP
                )
            if (queue.hasNext) {
                builder.addAll(
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
                )
            }
            if (queue.hasPrevious) {
                builder.addAll(
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                )
            }
            if (mediaItemCount > 0) {
                builder.add(Player.COMMAND_STOP)
            }
            return builder.build()
        }

        override fun isCommandAvailable(command: Int): Boolean =
            when (command) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> queue.hasNext
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                    queue.hasPrevious
                Player.COMMAND_STOP -> mediaItemCount > 0
                else -> super.isCommandAvailable(command)
            }
    }

    override fun onCreate() {
        super.onCreate()
        LocalDb.init(this)
        val httpFactory = DefaultHttpDataSource.Factory()
            // Timeout longgar jaringan packet-loss user; default
            // 8 dtk terlalu cepat menyerah di latar belakang.
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
            // UA sama persis dengan extractor (STREAM_USER_AGENT):
            // stream diterbitkan untuk UA itu.
            .setUserAgent(STREAM_USER_AGENT)
        val player = ExoPlayer.Builder(this)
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
                    // Buffer 30-60 dtk, bukan 60-120: di jaringan
                    // packet-loss user buffer panjang memang
                    // menolong, tapi 120 dtk 720p menarik puluhan
                    // MB di muka yang terbuang tiap skip/next.
                    // 60 dtk maksimum kompromi data vs macet.
                    .setBufferDurationsMs(
                        30_000, 60_000, 2_500, 5_000
                    )
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .build()
        player.addListener(playerListener(player))
        exo = player

        val sessionActivity = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
        // Tombol panel/notifikasi dibuat mediaButtons() dengan
        // enabled mengikuti isi antrean (diperbarui tiap
        // publishSessionExtras).
        val qp = QueuePlayer(player)
        queuePlayer = qp
        val built = MediaSession.Builder(this, qp)
            .setSessionActivity(sessionActivity)
            .setCallback(sessionCallback())
            .setMediaButtonPreferences(mediaButtons())
            .build()
        session = built
        addSession(built)
        // Nama method Media3 1.11.2 terverifikasi dari source
        // artefak: Builder.setChannelName(resId), ikon kecil
        // provider.setSmallIcon(resId) sesudah build.
        val notificationProvider =
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("stube_playback")
                .setChannelName(R.string.playback_channel_name)
                .build()
        notificationProvider.setSmallIcon(R.drawable.ic_headphones)
        setMediaNotificationProvider(notificationProvider)
        publishSessionExtras()
        Log.i("STubePlayback", "service dibuat, sesi terdaftar")
    }

    private fun playerListener(player: ExoPlayer): Player.Listener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    errorRetries = 0
                    cancelRetry()
                    // Baru sekarang putaran dicatat: stream yang
                    // 403/gagal tidak pernah READY dan tidak
                    // mencemari DB personal.
                    pendingRecord?.let { pending ->
                        if (pending.video.url ==
                            queue.current?.url
                        ) {
                            pendingRecord = null
                            scope.launch(Dispatchers.IO) {
                                LocalDb.recordPlayStart(
                                    pending.video,
                                    pending.source,
                                    pending.sessionId
                                )
                            }
                            Log.i(
                                "STubePlayback",
                                "putaran dicatat sesudah READY " +
                                    "source=${pending.source.key}"
                            )
                        }
                    }
                    if (finalError != null) {
                        finalError = null
                        publishSessionExtras()
                    }
                    schedulePrefetchCheck()
                }
                if (playbackState == Player.STATE_ENDED) {
                    // Setiap keputusan autoplay ter-log, tidak
                    // senyap (cacat HP v0.9.1: autoplay nyala
                    // tapi tidak lanjut, antrean terbukti ada).
                    Log.i(
                        "STubePlayback",
                        "ended autoplay=${queue.autoplay} " +
                            "hasNext=${queue.hasNext} " +
                            "upcoming=${queue.upcoming.size} " +
                            "stopping=$stopping"
                    )
                    if (queue.autoplay && queue.hasNext &&
                        !stopping
                    ) {
                        playNext(PlaySource.AUTOPLAY)
                    }
                }
                Log.i(
                    "STubePlayback",
                    "state=$playbackState " +
                        "playWhenReady=${player.playWhenReady}"
                )
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int
            ) {
                if (!playWhenReady && retryPending) {
                    // Pause membatalkan retry yang menunggu:
                    // jangan bangkitkan pemutaran yang user
                    // hentikan. Error jadi final yang jujur.
                    cancelRetry()
                    if (finalError == null) {
                        finalError = "Pemutaran gagal, " +
                            "percobaan ulang dibatalkan."
                    }
                    publishSessionExtras()
                    Log.i(
                        "STubePlayback",
                        "retry dibatalkan oleh pause"
                    )
                }
                if (playWhenReady && finalError != null &&
                    player.playbackState == Player.STATE_IDLE &&
                    player.mediaItemCount > 0 && !stopping
                ) {
                    // Retry manual user (play/prepare sesudah
                    // error final): jatah retry direset.
                    errorRetries = 0
                    finalError = null
                    publishSessionExtras()
                    player.prepare()
                    Log.i(
                        "STubePlayback",
                        "retry manual, jatah direset"
                    )
                }
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                errorRetries = 0
                retryPending = false
                if (mediaItem == null) return
                val entry = MediaItems.queueEntryOf(mediaItem)
                val height = mediaItem.mediaMetadata.extras
                    ?.getInt(MediaItems.EXTRA_QUALITY_HEIGHT, 0) ?: 0
                if (height > 0) preferredQualityHeight = height
                if (queue.current?.url != entry.url &&
                    pendingRecord?.video?.url != entry.url
                ) {
                    // Item baru dari UI: atribusi dari extras
                    // item, dicatat saat STATE_READY. Ganti
                    // kualitas URL sama tidak mencatat ulang.
                    val extras = mediaItem.mediaMetadata.extras
                    pendingRecord = PendingRecord(
                        video = ResolvedVideo(
                            url = entry.url,
                            title = entry.title,
                            uploader = entry.uploader,
                            durationSec = entry.durationSec,
                            thumbnail = entry.thumbnail,
                            qualities = emptyList(),
                            extractionMs = extras?.getLong(
                                MediaItems.EXTRA_EXTRACTION_MS
                            ) ?: 0,
                            viewCount = entry.viewCount,
                            isLive = entry.isLive,
                            uploaderAvatar = entry.uploaderAvatar
                        ),
                        source = PlaySource.fromKey(
                            extras?.getString(
                                MediaItems.EXTRA_PLAY_SOURCE
                            ) ?: PlaySource.MANUAL.key
                        ),
                        sessionId = extras?.getString(
                            MediaItems.EXTRA_SESSION_ID
                        ) ?: ""
                    )
                }
                if (queue.current?.url != entry.url) {
                    // Item baru dari UI (bukan transisi antrean
                    // service, yang sudah commit duluan):
                    // antrean lama tidak berlaku lagi, kecuali
                    // sinkron yang menunggu URL ini.
                    queue.setCurrent(entry)
                    prefetched = null
                    val pending = pendingSync
                    if (pending != null &&
                        pending.currentUrl == entry.url
                    ) {
                        pendingSync = null
                        queue.syncUpcoming(
                            pending.currentUrl,
                            pending.upcoming,
                            pending.autoplay
                        )
                        Log.i(
                            "STubeQueue",
                            "sinkron menunggu diterapkan " +
                                "upcoming=${queue.upcoming.size} " +
                                "autoplay=${queue.autoplay}"
                        )
                    }
                    Log.i(
                        "STubePlayback",
                        "item baru dari UI, antrean direset " +
                            "upcoming=${queue.upcoming.size}"
                    )
                }
                publishSessionExtras()
            }

            override fun onPlayerError(error: PlaybackException) {
                val httpStatus = httpStatusOf(error)
                Log.w(
                    "STubePlayback",
                    "error ${error.errorCodeName} " +
                        "http=$httpStatus retry=$errorRetries " +
                        "playWhenReady=${player.playWhenReady}"
                )
                if (stopping) return
                if (error.errorCode ==
                    PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
                    behindLiveRecoveredUrl != queue.current?.url
                ) {
                    // Pemulihan standar live: lompat ke posisi
                    // default live lalu prepare, sekali per item.
                    behindLiveRecoveredUrl = queue.current?.url
                    player.seekToDefaultPosition()
                    player.prepare()
                    Log.i(
                        "STubePlayback",
                        "behind live window, seek default"
                    )
                    return
                }
                if (PlaybackPolicy.shouldRetryError(
                        error.errorCode, httpStatus,
                        errorRetries, player.playWhenReady
                    )
                ) {
                    errorRetries++
                    retryPending = true
                    publishSessionExtras()
                    val delay = PlaybackPolicy.retryDelayMs(
                        errorRetries
                    )
                    // Runnable disimpan agar pause/stop/next
                    // membatalkannya eksplisit tanpa membunuh
                    // callback lain (prefetch).
                    val runnable = Runnable {
                        retryRunnable = null
                        retryPending = false
                        if (!stopping && exo === player &&
                            player.playWhenReady
                        ) {
                            Log.i(
                                "STubePlayback",
                                "retry prepare ke-$errorRetries"
                            )
                            player.prepare()
                        }
                        publishSessionExtras()
                    }
                    retryRunnable = runnable
                    handler.postDelayed(runnable, delay)
                } else {
                    cancelRetry()
                    finalError = if (httpStatus == 403 ||
                        httpStatus == 404 || httpStatus == 410
                    ) {
                        "Stream ditolak/kedaluwarsa (HTTP " +
                            "$httpStatus). Coba lagi untuk " +
                            "memuat ulang."
                    } else {
                        "Gagal memutar: " + error.errorCodeName
                    }
                    publishSessionExtras()
                }
            }
        }

    /** Kode HTTP dari rantai cause error, null bila bukan HTTP. */
    private fun httpStatusOf(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource
                    .InvalidResponseCodeException
            ) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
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
                val builder = MediaSession.ConnectionResult
                    .AcceptedResultBuilder(session, controller)
                // Sinkron antrean hanya untuk aplikasi sendiri;
                // controller luar (panel/headset) cukup perintah
                // standar Player.
                if (controller.packageName == packageName) {
                    builder.setAvailableSessionCommands(
                        MediaSession.ConnectionResult
                            .DEFAULT_SESSION_COMMANDS.buildUpon()
                            .add(syncQueueCommand)
                            .build()
                    )
                }
                return builder.build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction ==
                    MediaItems.ACTION_SYNC_QUEUE &&
                    controller.packageName == packageName
                ) {
                    val sync = MediaItems.decodeQueueSync(args)
                    // Toggle autoplay adalah niat global user:
                    // selalu diterapkan walau sinkron antreannya
                    // untuk video yang belum jadi current.
                    if (sync != null) {
                        queue.autoplay = sync.autoplay
                    }
                    val accepted = sync != null &&
                        queue.syncUpcoming(
                            sync.currentUrl, sync.upcoming,
                            sync.autoplay
                        )
                    if (!accepted && sync != null) {
                        pendingSync = sync
                    }
                    Log.i(
                        "STubeQueue",
                        "sinkron antrean diterima=$accepted " +
                            "menunggu=${pendingSync != null} " +
                            "upcoming=${queue.upcoming.size} " +
                            "autoplay=${queue.autoplay}"
                    )
                    if (accepted) {
                        if (prefetched?.first !=
                            queue.peekNext()?.url
                        ) {
                            prefetched = null
                        }
                        publishSessionExtras()
                        schedulePrefetchCheck()
                    }
                    return Futures.immediateFuture(
                        SessionResult(
                            if (sync != null) {
                                SessionResult.RESULT_SUCCESS
                            } else {
                                SessionResult.RESULT_ERROR_INVALID_STATE
                            }
                        )
                    )
                }
                Log.w(
                    "STubePlayback",
                    "custom command ditolak: " +
                        customCommand.customAction +
                        " dari ${controller.packageName}"
                )
                return Futures.immediateFuture(
                    SessionResult(
                        SessionResult.RESULT_ERROR_NOT_SUPPORTED
                    )
                )
            }
        }

    /**
     * Tombol panel/notifikasi: prev/next/stop perintah STANDAR
     * Player, enabled hanya bila antrean punya tujuannya.
     * Play/pause ditambah DefaultMediaNotificationProvider.
     */
    private fun mediaButtons(): List<CommandButton> = listOf(
        CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setDisplayName("Sebelumnya")
            .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS)
            .setEnabled(queue.hasPrevious)
            .build(),
        CommandButton.Builder(CommandButton.ICON_NEXT)
            .setDisplayName("Berikutnya")
            .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT)
            .setEnabled(queue.hasNext)
            .build(),
        CommandButton.Builder(CommandButton.ICON_STOP)
            .setDisplayName("Berhenti")
            .setPlayerCommand(Player.COMMAND_STOP)
            .setEnabled((exo?.mediaItemCount ?: 0) > 0)
            .build()
    )

    /**
     * Keadaan service yang tidak terbaca dari Player standar.
     * Sekaligus menyegarkan tombol panel + memberi tahu
     * controller perintah next/prev/stop yang tersedia berubah
     * mengikuti antrean.
     */
    private fun publishSessionExtras() {
        val extras = Bundle().apply {
            finalError?.let {
                putString(MediaItems.EXTRA_SESSION_ERROR, it)
            }
            putBoolean(
                MediaItems.EXTRA_SESSION_RETRYING, retryPending
            )
            putBoolean(
                MediaItems.EXTRA_SESSION_HAS_NEXT, queue.hasNext
            )
            putBoolean(
                MediaItems.EXTRA_SESSION_HAS_PREVIOUS,
                queue.hasPrevious
            )
        }
        session?.let {
            it.setSessionExtras(extras)
            it.setMediaButtonPreferences(mediaButtons())
        }
        queuePlayer?.notifyCommandsChanged()
    }

    private fun playNext(source: PlaySource) {
        val next = queue.peekNext()
        if (next == null) {
            Log.i(
                "STubePlayback",
                "next: antrean kosong, tidak ada yang diputar"
            )
            return
        }
        resolveAndPlay(next, source) { queue.commitNext() }
    }

    private fun playPrevious() {
        val player = exo
        val position = player?.currentPosition ?: 0
        if (PlaybackPolicy.shouldRestartOnPrevious(
                position, queue.hasPrevious
            )
        ) {
            // Standar pemutar musik: sudah jalan >3 detik (atau
            // tanpa riwayat) prev = ulang lagu sekarang; baru
            // mulai = lompat lagu sebelumnya di bawah.
            player?.seekTo(0)
            Log.i(
                "STubePlayback",
                "prev: ulang dari awal posisi=${position}ms " +
                    "hasPrevious=${queue.hasPrevious}"
            )
            return
        }
        val previous = queue.peekPrevious() ?: return
        resolveAndPlay(previous, PlaySource.MANUAL) {
            queue.commitPrevious()
        }
    }

    /**
     * Resolve stream entri antrean di service lalu putar.
     * Commit antrean hanya sesudah resolve berhasil; gagal =
     * entri tetap di antrean + error jujur di session extras.
     * Generasi menjaga transisi basi (user next dua kali /
     * stop di tengah resolve) tidak menimpa yang terbaru.
     */
    private fun resolveAndPlay(
        entry: QueueEntry,
        source: PlaySource,
        commit: () -> QueueEntry?
    ) {
        if (stopping) return
        val generation = ++transitionGeneration
        cancelRetry()
        finalError = null
        publishSessionExtras()
        resolveJob?.cancel()
        resolveJob = scope.launch {
            try {
                // Prefetch video yang sama sedang berjalan:
                // ditunggu dan dipakai, bukan resolve kedua
                // bersamaan untuk video yang sama.
                val inFlight = prefetchJob
                if (inFlight?.isActive == true &&
                    prefetchUrl == entry.url
                ) {
                    Log.i(
                        "STubePlayback",
                        "menunggu prefetch yang berjalan"
                    )
                    inFlight.join()
                } else if (inFlight?.isActive == true) {
                    inFlight.cancel()
                }
                val cached = prefetched
                    ?.takeIf { it.first == entry.url }
                val resolved = cached?.second
                    ?: ExtractorRepo.resolve(entry.url)
                if (cached != null) prefetched = null
                if (generation != transitionGeneration || stopping) {
                    return@launch
                }
                val quality = PlaybackPolicy.pickQuality(
                    resolved.qualities, preferredQualityHeight
                )
                if (quality == null) {
                    finalError =
                        "Tidak ada stream yang bisa diputar."
                    publishSessionExtras()
                    return@launch
                }
                val player = exo ?: return@launch
                commit()
                // Transisi antrean (next/prev/autoplay) selalu
                // mulai dari nol, bukan resumeMs posisi lama.
                // Resume hanya jalur eksplisit user dari Riwayat
                // lewat UI open(). Pencatatan putaran menunggu
                // STATE_READY (pendingRecord).
                pendingRecord = PendingRecord(
                    resolved, source, ""
                )
                player.setMediaItem(
                    MediaItems.buildMediaItem(
                        resolved, quality, source
                    ),
                    0
                )
                player.prepare()
                player.playWhenReady = true
                behindLiveRecoveredUrl = null
                publishSessionExtras()
                Log.i(
                    "STubePlayback",
                    "transisi antrean source=${source.key} " +
                        "upcoming=${queue.upcoming.size}"
                )
            } catch (e: Exception) {
                if (generation != transitionGeneration || stopping) {
                    return@launch
                }
                Log.w(
                    "STubePlayback",
                    "resolve antrean gagal: ${e.message}"
                )
                finalError = "Gagal membuka video berikutnya: " +
                    (e.message ?: "sebab tidak diketahui")
                publishSessionExtras()
            }
        }
    }

    /**
     * Prefetch resolve entri berikutnya saat sisa <= 30 detik
     * agar transisi autoplay/next tidak menunggu ekstraksi.
     * Satu entri saja, dibatalkan bila antrean berubah.
     */
    private fun schedulePrefetchCheck() {
        // Satu job cek tunggal: panggilan berulang mengganti
        // yang lama, tidak menumpuk loop postDelayed.
        cancelPrefetchCheck()
        val runnable = Runnable {
            prefetchCheckRunnable = null
            val player = exo
            if (stopping || player == null) return@Runnable
            val next = queue.peekNext() ?: return@Runnable
            if (prefetched?.first == next.url) return@Runnable
            if (prefetchJob?.isActive == true &&
                prefetchUrl == next.url
            ) {
                return@Runnable
            }
            val remaining = if (player.duration == C.TIME_UNSET) {
                Long.MAX_VALUE
            } else {
                player.duration - player.currentPosition
            }
            if (player.isPlaying && remaining in 1..30_000) {
                prefetchUrl = next.url
                prefetchJob = scope.launch {
                    try {
                        val resolved =
                            ExtractorRepo.resolve(next.url)
                        if (!stopping &&
                            queue.peekNext()?.url == next.url
                        ) {
                            prefetched = next.url to resolved
                            Log.i(
                                "STubePlayback",
                                "prefetch berikutnya selesai"
                            )
                        }
                    } catch (e: Exception) {
                        Log.w(
                            "STubePlayback",
                            "prefetch gagal: ${e.message}"
                        )
                    } finally {
                        if (prefetchUrl == next.url) {
                            prefetchUrl = null
                        }
                    }
                }
            } else if (player.isPlaying) {
                schedulePrefetchCheck()
            }
        }
        prefetchCheckRunnable = runnable
        handler.postDelayed(runnable, 5_000)
    }

    /**
     * Stop eksplisit (tombol panel/notifikasi, tutup miniplayer):
     * batalkan retry/resolve/prefetch, hentikan player,
     * kosongkan item + antrean, turunkan foreground/notifikasi.
     *
     * Sesi + player SENGAJA dipertahankan dan stopping direset:
     * sesudah stop, play lagi di aplikasi harus tersambung ke
     * sesi yang sama tanpa membunuh aplikasi. Melepas sesi +
     * stopSelf di sini membuat onGetSession mengembalikan null
     * selamanya selama instance service masih terikat controller
     * (zombie tidak bisa play lagi). Service idle tanpa
     * foreground/wake lock; ia benar-benar mati lewat
     * onTaskRemoved saat tidak memutar atau onDestroy sistem.
     */
    private fun stopPlayback() {
        if (stopping) return
        stopping = true
        transitionGeneration++
        cancelRetry()
        cancelPrefetchCheck()
        resolveJob?.cancel()
        prefetchJob?.cancel()
        prefetchUrl = null
        finalError = null
        pendingRecord = null
        queue.clear()
        pendingSync = null
        prefetched = null
        exo?.stop()
        exo?.clearMediaItems()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopping = false
        publishSessionExtras()
        Log.i(
            "STubePlayback",
            "stop eksplisit: player berhenti, sesi siap dipakai lagi"
        )
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = exo
        val stop = player == null || PlaybackPolicy
            .shouldStopOnTaskRemoved(
                player.playWhenReady, player.mediaItemCount
            )
        Log.i(
            "STubePlayback",
            "task removed stop=$stop " +
                "playWhenReady=${player?.playWhenReady}"
        )
        if (stop) {
            stopPlayback()
            stopSelf()
        } else {
            super.onTaskRemoved(rootIntent)
        }
    }

    override fun onDestroy() {
        Log.i("STubePlayback", "service hancur")
        cancelRetry()
        cancelPrefetchCheck()
        scope.cancel()
        session?.let {
            removeSession(it)
            it.release()
        }
        session = null
        exo?.release()
        exo = null
        super.onDestroy()
    }
}
