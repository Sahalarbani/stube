package com.arbdevai.stube

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.net.Uri
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

/**
 * MediaSource.Factory service: MediaItem DASH membawa MPD segar
 * di extras (DashMediaSource, adaptif mulus); selain itu URL
 * stream video di uri + URL audio terpisah di extras digabung
 * MergingMediaSource (progressive, fallback + live/post/OTF).
 * DefaultMediaSourceFactory final di Media3 1.11.2 (terverifikasi
 * dari source artefak resmi), jadi implement interface langsung.
 */
internal class STubeMediaSourceFactory(
    httpFactory: DefaultHttpDataSource.Factory
) : MediaSource.Factory {
    internal val progressive =
        ProgressiveMediaSource.Factory(httpFactory)
    internal val dash = DashMediaSource.Factory(httpFactory)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        // DASH tahap 2: MPD segar di extras (dibuat MediaItems
        // dari metadata resolve yang sama, tidak di-cache).
        // Parse gagal = fallback progressive item yang sama,
        // ter-log, bukan crash/mati. API exact Media3 1.11.2
        // dari source artefak resmi: DashManifestParser.parse
        // (Uri, InputStream) + Factory.createMediaSource
        // (DashManifest, MediaItem) sideloaded manifest.
        val mpd = mediaItem.mediaMetadata.extras
            ?.getString(MediaItems.EXTRA_DASH_MPD)
        if (!mpd.isNullOrBlank()) {
            try {
                val manifest = DashManifestParser().parse(
                    Uri.EMPTY,
                    ByteArrayInputStream(
                        mpd.toByteArray(Charsets.UTF_8)
                    )
                )
                Log.i("STubeDash", "DashMediaSource dipakai")
                return dash.createMediaSource(manifest, mediaItem)
            } catch (e: Exception) {
                Log.w(
                    "STubeDash",
                    "parse MPD gagal, fallback progressive: " +
                        e.message
                )
            }
        }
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
        dash.setDrmSessionManagerProvider(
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
        dash.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    // DASH (MPD sideloaded extras) + OTHER (progressive
    // video+audio URL langsung). HLS tidak ada jalurnya.
    override fun getSupportedTypes(): IntArray =
        intArrayOf(C.CONTENT_TYPE_DASH, C.CONTENT_TYPE_OTHER)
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
/** Batas autoplay melewati video permanen tidak tersedia. */
internal const val MAX_AUTOPLAY_SKIP = 5

class PlaybackService : MediaSessionService() {
    internal var exo: ExoPlayer? = null
    // Mode live/background musik (persist stube_player):
    // handleAudioFocus mati, STube tidak di-pause aplikasi
    // lain dan tidak merebut fokus/mic (TikTok live).
    internal var liveMode = false
    internal var session: MediaSession? = null
    internal val queue = PlaybackQueue()
    internal val scope = CoroutineScope(
        Dispatchers.Main + SupervisorJob()
    )
    internal val handler = Handler(Looper.getMainLooper())

    internal var errorRetries = 0
    internal var retryPending = false
    // Status pemulihan berjalan untuk UI (session extras):
    // null = tidak ada pemulihan. Diisi startRecovery/retry
    // transient, dibersihkan READY/error final/stop/item baru.
    internal var recoveryStatus: String? = null
    internal var finalError: String? = null
    internal var behindLiveRecoveredUrl: String? = null
    internal var preferredQualityHeight = 720
    internal var transitionGeneration = 0
    internal var resolveJob: Job? = null
    internal var prefetched: Pair<String, ResolvedVideo>? = null
    // Sinkron antrean yang tiba sebelum service berpindah ke
    // video itu (build antrean UI mulai sebelum resolve/play
    // selesai): disimpan, diterapkan saat transisi ke URL itu.
    // Tanpa ini sinkron provisional ditolak dan antrean service
    // kosong = next/autoplay mati walau antrean UI penuh.
    internal var pendingSync: MediaItems.QueueSync? = null
    internal var prefetchJob: Job? = null
    internal var prefetchUrl: String? = null
    internal var stopping = false
    // Callback retry + cek prefetch disimpan eksplisit agar
    // bisa dibatalkan satu-satu tanpa membunuh callback lain.
    internal var retryRunnable: Runnable? = null
    internal var prefetchCheckRunnable: Runnable? = null
    internal var queuePlayer: QueuePlayer? = null
    // Tangga resolver anti-403 (ResolverPolicy): percobaan untuk
    // video sekarang, direset saat READY/ganti video/stop/retry
    // manual. recoveryGeneration membatalkan pemulihan basi
    // (next/stop/ganti video di tengah re-resolve).
    internal var resolveAttempts = 0
    internal var recoveryJob: Job? = null
    internal var recoveryGeneration = 0
    internal var lastRejectedHttp: Int? = null
    internal var currentQualityHeight = 0
    internal var applyingRecovery = false
    // Posisi tujuan item (resume) sebagai cadangan pemulihan:
    // 403 awal sebelum resume diterapkan membuat
    // currentPosition nol, posisi user tidak boleh hilang.
    internal var intendedPositionMs = 0L
    // Auto turun kualitas saat buffering berkepanjangan.
    // bufferingSinceMs awal episode berjalan; segmen buffering
    // selesai diakumulasi dalam jendela 60 dtk (R2: pendek
    // berulang tetap memicu). autoCapHeight = cap SESI jaringan
    // (R1): tidak direset total tiap video, meluruh naik satu
    // tingkat per 3 menit (PlaybackPolicy.decayedSessionCap),
    // tersimpan prefs agar jalur UI ikut. Dikunci hanya sesudah
    // format rendah benar-benar diterapkan (R3).
    internal var bufferingSinceMs = 0L
    internal val bufferingSegments =
        mutableListOf<Pair<Long, Long>>()
    internal var autoDowngradeRunnable: Runnable? = null
    internal var autoDowngradeUrl: String? = null
    internal var autoCapHeight = 0
    internal var autoCapAtMs = 0L
    internal var autoDowngradeJob: Job? = null
    internal var currentQualityLabel = ""
    // DASH tahap 2: item sekarang adaptif atau progressive,
    // fallback DASH->progressive hanya sekali per video,
    // tinggi aktual dari track terpilih untuk label UI.
    internal var currentIsDash = false
    internal var dashFallbackDone = false
    internal var actualQualityHeight = 0
    internal var lastDashVideoUrl: String? = null

    /**
     * Putaran yang menunggu bukti STATE_READY sebelum dicatat ke
     * DB personal. Stream 403/gagal tidak pernah sampai READY,
     * jadi tidak tercatat sebagai tontonan.
     */
    internal data class PendingRecord(
        val video: ResolvedVideo,
        val source: PlaySource,
        val sessionId: String
    )

    internal var pendingRecord: PendingRecord? = null

    internal fun isAutoQuality(): Boolean =
        getSharedPreferences("stube_player", MODE_PRIVATE)
            .getBoolean("quality_auto", true)


    /** Cap sesi yang masih berlaku sesudah peluruhan waktu. */
    internal fun sessionCapNow(): Int =
        PlaybackPolicy.decayedSessionCap(
            autoCapHeight,
            System.currentTimeMillis() - autoCapAtMs
        )







    internal fun cancelRetry() {
        retryRunnable?.let { handler.removeCallbacks(it) }
        retryRunnable = null
        retryPending = false
        recoveryStatus = null
    }

    internal fun cancelPrefetchCheck() {
        prefetchCheckRunnable?.let { handler.removeCallbacks(it) }
        prefetchCheckRunnable = null
    }

    internal val syncQueueCommand = SessionCommand(
        MediaItems.ACTION_SYNC_QUEUE, Bundle.EMPTY
    )
    internal val setLiveModeCommand = SessionCommand(
        MediaItems.ACTION_SET_LIVE_MODE, Bundle.EMPTY
    )

    /**
     * Player yang dilihat sesi/controller: ExoPlayer satu item
     * (stream ter-resolve) + antrean halaman milik service.
     * Perintah standar next/prev/stop diterjemahkan ke antrean;
     * sisanya diteruskan apa adanya ke ExoPlayer.
     */
    internal inner class QueuePlayer(
        delegate: ExoPlayer
    ) : ForwardingPlayer(delegate) {
        // ForwardingPlayer tidak memberi tahu listener bila
        // perintah tersedia berubah karena antrean service
        // berubah; listener dilacak sendiri dan diberi tahu
        // eksplisit lewat notifyCommandsChanged().
        internal val listeners = mutableSetOf<Player.Listener>()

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

        // Coba lagi sesudah error final stream ditolak:
        // prepare() dari controller dicegat di sini dan masuk
        // tangga re-resolve segar dengan jatah direset, BUKAN
        // prepare ulang URL 403 yang sama. Tanpa cegatan ini
        // prepare mengubah state dari IDLE ke BUFFERING sebelum
        // onPlayWhenReadyChanged sempat mengenali retry manual.
        override fun prepare() {
            val player = exo
            // Item baru dari UI (URL beda dari antrean) bukan
            // retry: prepare-nya diteruskan apa adanya.
            val itemUrl = player?.currentMediaItem
                ?.mediaMetadata?.extras
                ?.getString(MediaItems.EXTRA_PAGE_URL)
            val action = if (player == null || stopping) {
                PlaybackPolicy.ManualRetryAction.PREPARE
            } else {
                PlaybackPolicy.manualRetryAction(
                    recoveryActive = retryPending ||
                        recoveryJob?.isActive == true,
                    hasFinalError = finalError != null,
                    rejectedHttp = lastRejectedHttp,
                    sameItem = queue.current != null &&
                        itemUrl == queue.current?.url
                )
            }
            when (action) {
                PlaybackPolicy.ManualRetryAction
                    .IGNORE_RECOVERY_RUNNING -> {
                    // Coba lagi di tengah pemulihan: diabaikan,
                    // tangga tidak direset, prepare tidak diulang.
                    Log.i(
                        "STubeResolver",
                        "Coba lagi diabaikan, pemulihan jalan " +
                            "attempts=$resolveAttempts " +
                            "status=$recoveryStatus"
                    )
                }
                PlaybackPolicy.ManualRetryAction
                    .START_FRESH_LADDER -> {
                    errorRetries = 0
                    resolveAttempts = 0
                    finalError = null
                    Log.i(
                        "STubeResolver",
                        "Coba lagi manual, tangga dari awal " +
                            "http=$lastRejectedHttp"
                    )
                    startRecovery(player!!)
                }
                PlaybackPolicy.ManualRetryAction.PREPARE ->
                    super.prepare()
            }
        }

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

    internal fun mediaAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

    /**
     * Terapkan mode live ke ExoPlayer yang hidup. Mengganti
     * audio attributes saat memutar bisa celah audio sesaat
     * (audio track dibuat ulang, perilaku Media3) — hanya
     * saat toggle diganti user, bukan tiap transisi.
     * Becoming-noisy tetap nyala di kedua mode: headset
     * dicabut = pause demi keamanan telinga, bukan urusan
     * aplikasi lain/mic.
     */
    internal fun applyLiveMode(enabled: Boolean) {
        liveMode = enabled
        val player = exo ?: return
        player.setAudioAttributes(
            mediaAudioAttributes(),
            PipPolicy.handleAudioFocus(enabled)
        )
        if (enabled && player.volume < 1f) {
            // Sisa duck dari mode normal tidak boleh nyangkut.
            player.volume = 1f
        }
        Log.i(
            "STubePlayback",
            "mode live=$enabled handleAudioFocus=" +
                PipPolicy.handleAudioFocus(enabled)
        )
    }

    override fun onCreate() {
        super.onCreate()
        LocalDb.init(this)
        liveMode = getSharedPreferences(
            "stube_player", MODE_PRIVATE
        ).getBoolean("live_mode", false)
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
            // DefaultTrackSelector eksplisit: Auto adaptif +
            // cap/manual maksimum lewat TrackSelectionParameters
            // maxVideoSize, ganti kualitas DASH tanpa
            // setMediaItem/buffer reset.
            .setTrackSelector(DefaultTrackSelector(this))
            .setHandleAudioBecomingNoisy(true)
            // WAKE_MODE_NETWORK menahan wake lock CPU+WiFi selama
            // memutar (izin WAKE_LOCK di manifest). Tanpa ini
            // stream macet saat latar belakang/layar mati.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // Audio focus: mode normal ditangani ExoPlayer
            // (duck transient-can-duck, pause transient/
            // permanen, resume hanya sesudah transient).
            // Mode live: handleAudioFocus=false — aplikasi
            // lain/mic tidak mem-pause STube permanen dan
            // STube tidak merebut fokus (PipPolicy).
            .setAudioAttributes(
                mediaAudioAttributes(),
                PipPolicy.handleAudioFocus(liveMode)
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
