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
private class STubeMediaSourceFactory(
    httpFactory: DefaultHttpDataSource.Factory
) : MediaSource.Factory {
    private val progressive =
        ProgressiveMediaSource.Factory(httpFactory)
    private val dash = DashMediaSource.Factory(httpFactory)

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
private const val MAX_AUTOPLAY_SKIP = 5

class PlaybackService : MediaSessionService() {
    private var exo: ExoPlayer? = null
    // Mode live/background musik (persist stube_player):
    // handleAudioFocus mati, STube tidak di-pause aplikasi
    // lain dan tidak merebut fokus/mic (TikTok live).
    private var liveMode = false
    private var session: MediaSession? = null
    private val queue = PlaybackQueue()
    private val scope = CoroutineScope(
        Dispatchers.Main + SupervisorJob()
    )
    private val handler = Handler(Looper.getMainLooper())

    private var errorRetries = 0
    private var retryPending = false
    // Status pemulihan berjalan untuk UI (session extras):
    // null = tidak ada pemulihan. Diisi startRecovery/retry
    // transient, dibersihkan READY/error final/stop/item baru.
    private var recoveryStatus: String? = null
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
    // Tangga resolver anti-403 (ResolverPolicy): percobaan untuk
    // video sekarang, direset saat READY/ganti video/stop/retry
    // manual. recoveryGeneration membatalkan pemulihan basi
    // (next/stop/ganti video di tengah re-resolve).
    private var resolveAttempts = 0
    private var recoveryJob: Job? = null
    private var recoveryGeneration = 0
    private var lastRejectedHttp: Int? = null
    private var currentQualityHeight = 0
    private var applyingRecovery = false
    // Posisi tujuan item (resume) sebagai cadangan pemulihan:
    // 403 awal sebelum resume diterapkan membuat
    // currentPosition nol, posisi user tidak boleh hilang.
    private var intendedPositionMs = 0L
    // Auto turun kualitas saat buffering berkepanjangan.
    // bufferingSinceMs awal episode berjalan; segmen buffering
    // selesai diakumulasi dalam jendela 60 dtk (R2: pendek
    // berulang tetap memicu). autoCapHeight = cap SESI jaringan
    // (R1): tidak direset total tiap video, meluruh naik satu
    // tingkat per 3 menit (PlaybackPolicy.decayedSessionCap),
    // tersimpan prefs agar jalur UI ikut. Dikunci hanya sesudah
    // format rendah benar-benar diterapkan (R3).
    private var bufferingSinceMs = 0L
    private val bufferingSegments =
        mutableListOf<Pair<Long, Long>>()
    private var autoDowngradeRunnable: Runnable? = null
    private var autoDowngradeUrl: String? = null
    private var autoCapHeight = 0
    private var autoCapAtMs = 0L
    private var autoDowngradeJob: Job? = null
    private var currentQualityLabel = ""
    // DASH tahap 2: item sekarang adaptif atau progressive,
    // fallback DASH->progressive hanya sekali per video,
    // tinggi aktual dari track terpilih untuk label UI.
    private var currentIsDash = false
    private var dashFallbackDone = false
    private var actualQualityHeight = 0
    private var lastDashVideoUrl: String? = null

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

    private fun isAutoQuality(): Boolean =
        getSharedPreferences("stube_player", MODE_PRIVATE)
            .getBoolean("quality_auto", true)

    private fun cancelAutoDowngrade() {
        autoDowngradeRunnable?.let { handler.removeCallbacks(it) }
        autoDowngradeRunnable = null
        autoDowngradeUrl = null
    }

    /** Cap sesi yang masih berlaku sesudah peluruhan waktu. */
    private fun sessionCapNow(): Int =
        PlaybackPolicy.decayedSessionCap(
            autoCapHeight,
            System.currentTimeMillis() - autoCapAtMs
        )

    private fun loadSessionCap() {
        val prefs = getSharedPreferences(
            "stube_player", MODE_PRIVATE
        )
        autoCapHeight = prefs.getInt("auto_session_cap", 0)
        autoCapAtMs = prefs.getLong("auto_session_cap_at", 0L)
    }

    private fun saveSessionCap() {
        getSharedPreferences("stube_player", MODE_PRIVATE)
            .edit()
            .putInt("auto_session_cap", autoCapHeight)
            .putLong("auto_session_cap_at", autoCapAtMs)
            .apply()
    }

    /**
     * Video baru (UI maupun commit transisi antrean service,
     * R1): akumulasi buffering video lama dibuang, timer/job
     * penurunan lama dibatalkan, cap sesi TIDAK dibuang total
     * melainkan meluruh menurut umur — jaringan yang terbukti
     * hanya sanggup 360p tidak dipaksa 720p lagi di video
     * berikutnya sampai cap meluruh.
     */
    private fun onNewVideoForAuto() {
        bufferingSinceMs = 0L
        bufferingSegments.clear()
        cancelAutoDowngrade()
        autoDowngradeJob?.cancel()
        autoDowngradeJob = null
        loadSessionCap()
    }

    /**
     * Akumulasi buffering >= 10 dtk dalam jendela 60 dtk di
     * mode Auto: turun satu tingkat kualitas NYATA (re-resolve
     * segar, posisi segar dipertahankan), bukan hanya cap awal.
     * R4 tukar-tambah sadar: ganti format membuang buffer lama
     * dan buffering ulang sesaat, ditukar bitrate rendah yang
     * sanggup jaringan; ambang 10 dtk + satu tingkat per
     * akumulasi adalah mitigasinya. Manual tidak disentuh.
     * Timer terjadwal episode sama TIDAK di-restart (R2).
     */
    private fun scheduleAutoDowngrade(player: ExoPlayer) {
        val url = queue.current?.url ?: return
        if (autoDowngradeRunnable != null &&
            autoDowngradeUrl == url
        ) {
            return
        }
        cancelAutoDowngrade()
        val now = System.currentTimeMillis()
        val accumulated = PlaybackPolicy.accumulatedBufferingMs(
            bufferingSegments, bufferingSinceMs, now
        )
        val delayMs = (PlaybackPolicy
            .AUTO_DOWNGRADE_BUFFERING_MS - accumulated)
            .coerceAtLeast(0L)
        val runnable = Runnable {
            autoDowngradeRunnable = null
            autoDowngradeUrl = null
            if (stopping || queue.current?.url != url ||
                player.playbackState != Player.STATE_BUFFERING ||
                !player.playWhenReady || !isAutoQuality()
            ) {
                return@Runnable
            }
            val bufferingMs = PlaybackPolicy
                .accumulatedBufferingMs(
                    bufferingSegments, bufferingSinceMs,
                    System.currentTimeMillis()
                )
            if (bufferingMs <
                PlaybackPolicy.AUTO_DOWNGRADE_BUFFERING_MS
            ) {
                // Segmen lama keluar jendela: jadwalkan sisa,
                // bukan menyerah diam-diam.
                scheduleAutoDowngrade(player)
                return@Runnable
            }
            val cap = PlaybackPolicy.autoDowngradeCap(
                currentQualityHeight, bufferingMs
            )
            if (cap == null) {
                // R5: alasan tidak turun ter-log. Audio memang
                // tidak turun; video tanpa tinggi kualitas
                // adalah extras hilang, bukan diam.
                if (currentQualityHeight == 0 &&
                    currentQualityLabel != "Audio"
                ) {
                    Log.w(
                        "STubeResolver",
                        "auto tidak turun: tinggi kualitas " +
                            "tidak diketahui label=" +
                            currentQualityLabel +
                            " buffering=" + bufferingMs + "ms"
                    )
                }
                return@Runnable
            }
            // Guard monoton terhadap cap sesi yang masih
            // berlaku: penurunan ke cap yang sama/lebih tinggi
            // dari yang sudah terbukti tidak ada gunanya.
            val sessionCap = sessionCapNow()
            if (sessionCap in 1..cap &&
                currentQualityHeight <= sessionCap
            ) {
                return@Runnable
            }
            Log.w(
                "STubeResolver",
                "auto turun kualitas buffering=" +
                    bufferingMs + "ms dari=" +
                    currentQualityHeight + "p ke<=" + cap + "p"
            )
            if (currentIsDash) {
                // DASH: turun cap selector saja, segment
                // berikutnya kualitas rendah, buffer TIDAK
                // dibuang, tanpa re-resolve/setMediaItem.
                // Cap sesi dikunci sekarang (format rendah
                // benar-benar diterapkan ke selector).
                applyTrackCap(player, cap)
                autoCapHeight = cap
                autoCapAtMs = System.currentTimeMillis()
                saveSessionCap()
                bufferingSegments.clear()
                bufferingSinceMs = 0L
                Log.i(
                    "STubeDash",
                    "auto turun cap DASH ke<=" + cap +
                        "p tanpa buffer reset"
                )
                return@Runnable
            }
            autoDowngradeJob?.cancel()
            autoDowngradeJob = scope.launch {
                try {
                    val fresh = ExtractorRepo.resolve(url)
                    // Periksa ULANG sesudah resolve: pause user
                    // selama resolve tidak boleh diputar paksa,
                    // buffering yang sudah pulih tidak diganggu,
                    // manual di tengah resolve membatalkan.
                    if (stopping || queue.current?.url != url ||
                        !isAutoQuality() ||
                        !player.playWhenReady ||
                        player.playbackState !=
                            Player.STATE_BUFFERING
                    ) {
                        Log.i(
                            "STubeResolver",
                            "auto turun dibatalkan sesudah " +
                                "resolve playWhenReady=" +
                                player.playWhenReady +
                                " state=" + player.playbackState
                        )
                        return@launch
                    }
                    val quality = PlaybackPolicy.pickQuality(
                        fresh.qualities, cap
                    )
                    if (quality == null ||
                        (quality.height >=
                            currentQualityHeight &&
                            currentQualityHeight > 0)
                    ) {
                        // R3: tidak ada format rendah nyata =
                        // cap TIDAK dikunci, episode berikut
                        // boleh mencoba lagi.
                        Log.w(
                            "STubeResolver",
                            "auto turun batal: format <=" +
                                cap + "p tidak tersedia, " +
                                "cap sesi tidak dikunci"
                        )
                        bufferingSegments.clear()
                        bufferingSinceMs =
                            System.currentTimeMillis()
                        return@launch
                    }
                    // Posisi SEGAR saat menerapkan: stream bisa
                    // pulih jalan selama resolve, posisi tangkap
                    // lama akan memundurkan putaran.
                    val positionMs = player.currentPosition
                        .takeIf { it > 0 } ?: intendedPositionMs
                    player.setMediaItem(
                        MediaItems.buildMediaItem(
                            fresh, quality,
                            pendingRecord?.source
                                ?: PlaySource.MANUAL,
                            pendingRecord?.sessionId ?: "",
                            positionMs,
                            useDash = false
                        ),
                        if (queue.current?.isLive == true) {
                            C.TIME_UNSET
                        } else {
                            positionMs
                        }
                    )
                    player.prepare()
                    // playWhenReady sudah terbukti true di
                    // pemeriksaan ulang; tidak dipaksa ulang.
                    // R3: cap sesi dikunci HANYA sekarang,
                    // sesudah format rendah diterapkan.
                    autoCapHeight = cap
                    autoCapAtMs = System.currentTimeMillis()
                    saveSessionCap()
                    bufferingSegments.clear()
                    bufferingSinceMs = 0L
                    Log.i(
                        "STubeResolver",
                        "auto kualitas diterapkan " +
                            quality.label + " posisi=" +
                            positionMs + "ms capSesi=" + cap + "p"
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // R3: resolve gagal = cap sesi lama utuh,
                    // tidak terkunci oleh percobaan gagal.
                    Log.w(
                        "STubeResolver",
                        "auto turun kualitas gagal: " +
                            e.message +
                            " cap sesi tidak dikunci"
                    )
                    bufferingSegments.clear()
                    bufferingSinceMs =
                        System.currentTimeMillis()
                }
            }
        }
        autoDowngradeRunnable = runnable
        autoDowngradeUrl = url
        handler.postDelayed(runnable, delayMs)
    }

    /**
     * Cap adaptif DASH: maksimum, bukan kunci. Lebar longgar
     * (10000) agar hanya tinggi yang membatasi; rep di bawah
     * cap tetap dipilih selector saat jaringan seret.
     * Progressive: constraint dibersihkan agar track tunggal
     * tidak dinyatakan tidak didukung.
     */
    private fun applyTrackCap(
        player: ExoPlayer,
        capHeight: Int,
        lockHeight: Int = 0
    ) {
        player.trackSelectionParameters =
            player.trackSelectionParameters.buildUpon().apply {
                clearVideoSizeConstraints()
                if (lockHeight > 0) {
                    // Manual kunci persis rep pilihan.
                    setMinVideoSize(0, lockHeight)
                    setMaxVideoSize(10_000, lockHeight)
                } else if (capHeight > 0) {
                    setMaxVideoSize(10_000, capHeight)
                }
            }.build()
        Log.i(
            "STubeDash",
            "cap track selector=${capHeight}p " +
                "kunci=${lockHeight}p"
        )
    }

    private fun refreshQualityPref() {
        val prefs = getSharedPreferences(
            "stube_player", MODE_PRIVATE
        )
        preferredQualityHeight =
            if (prefs.getBoolean("quality_auto", true)) {
                720
            } else {
                prefs.getInt("quality_height", 720)
            }
    }

    private fun cancelRetry() {
        retryRunnable?.let { handler.removeCallbacks(it) }
        retryRunnable = null
        retryPending = false
        recoveryStatus = null
    }

    private fun cancelPrefetchCheck() {
        prefetchCheckRunnable?.let { handler.removeCallbacks(it) }
        prefetchCheckRunnable = null
    }

    private val syncQueueCommand = SessionCommand(
        MediaItems.ACTION_SYNC_QUEUE, Bundle.EMPTY
    )
    private val setLiveModeCommand = SessionCommand(
        MediaItems.ACTION_SET_LIVE_MODE, Bundle.EMPTY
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

    private fun mediaAudioAttributes(): AudioAttributes =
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
    private fun applyLiveMode(enabled: Boolean) {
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

    private fun playerListener(player: ExoPlayer): Player.Listener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING) {
                    if (bufferingSinceMs == 0L) {
                        bufferingSinceMs =
                            System.currentTimeMillis()
                    }
                    scheduleAutoDowngrade(player)
                }
                if (playbackState == Player.STATE_READY) {
                    if (bufferingSinceMs > 0L) {
                        Log.i(
                            "STubePlayback",
                            "buffering selesai durasi=" +
                                (System.currentTimeMillis() -
                                    bufferingSinceMs) +
                                "ms kualitas=" +
                                currentQualityHeight + "p auto=" +
                                isAutoQuality()
                        )
                        // Segmen selesai masuk akumulasi
                        // jendela 60 dtk (R2), tidak dibuang.
                        bufferingSegments.add(
                            bufferingSinceMs to
                                System.currentTimeMillis()
                        )
                        bufferingSinceMs = 0L
                    }
                    cancelAutoDowngrade()
                    errorRetries = 0
                    // Stream terbukti jalan: jatah tangga resolver
                    // penuh lagi untuk penolakan berikutnya.
                    if (resolveAttempts > 0) {
                        Log.i(
                            "STubeResolver",
                            "pulih sesudah $resolveAttempts langkah"
                        )
                    }
                    resolveAttempts = 0
                    lastRejectedHttp = null
                    applyingRecovery = false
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
                    if (finalError != null ||
                        recoveryStatus != null
                    ) {
                        finalError = null
                        recoveryStatus = null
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
                // Alasan selalu ter-log: pause UI vs audio
                // focus/noisy/remote dibedakan dari data HP.
                Log.i(
                    "STubePlayback",
                    "playWhenReady=$playWhenReady reason=$reason " +
                        PlaybackPolicy
                            .playWhenReadyReasonName(reason) +
                        " state=${player.playbackState} " +
                        "retryPending=$retryPending " +
                        "recoveryActive=" +
                        "${recoveryJob?.isActive == true}"
                )
                if (!playWhenReady && bufferingSinceMs > 0L) {
                    bufferingSegments.add(
                        bufferingSinceMs to
                            System.currentTimeMillis()
                    )
                    bufferingSinceMs = 0L
                    cancelAutoDowngrade()
                }
                // Pause UI biasa TIDAK membatalkan retry/
                // pemulihan (v0.10.1, bukti HP v0.10.0: pause
                // di tengah tangga membunuh pemulihan jadi
                // error final "percobaan ulang dibatalkan").
                // Pemulihan lanjut memperbaiki stream; prepare
                // menghormati playWhenReady=false jadi tidak
                // memutar sendiri. Pembatal hanya stop/next/
                // ganti video.
                if (playWhenReady && finalError != null &&
                    recoveryJob?.isActive != true && !retryPending &&
                    player.playbackState == Player.STATE_IDLE &&
                    player.mediaItemCount > 0 && !stopping
                ) {
                    // Retry manual user (play/prepare sesudah
                    // error final): jatah direset. Stream yang
                    // ditolak TIDAK di-prepare ulang dengan URL
                    // basi yang sama — tangga resolver mulai dari
                    // re-resolve segar.
                    errorRetries = 0
                    finalError = null
                    publishSessionExtras()
                    if (lastRejectedHttp != null &&
                        queue.current != null
                    ) {
                        resolveAttempts = 0
                        Log.i(
                            "STubeResolver",
                            "retry manual, tangga dari awal " +
                                "http=$lastRejectedHttp"
                        )
                        startRecovery(player)
                    } else {
                        player.prepare()
                        Log.i(
                            "STubePlayback",
                            "retry manual, jatah direset"
                        )
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                // Label kualitas AKTUAL DASH: tinggi track video
                // terpilih, bisa di bawah cap/manual. Juga
                // currentQualityHeight untuk logika Auto turun.
                var height = 0
                for (group in tracks.groups) {
                    if (group.type != C.TRACK_TYPE_VIDEO) continue
                    for (i in 0 until group.length) {
                        if (group.isTrackSelected(i)) {
                            height = group.getTrackFormat(i).height
                        }
                    }
                }
                if (height > 0 && height != actualQualityHeight) {
                    actualQualityHeight = height
                    if (currentIsDash) {
                        currentQualityHeight = height
                        currentQualityLabel = "${height}p"
                    }
                    Log.i(
                        "STubeDash",
                        "kualitas aktual=${height}p " +
                            "dash=$currentIsDash"
                    )
                    publishSessionExtras()
                }
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                errorRetries = 0
                retryPending = false
                // Item hasil pemulihan: status tetap sampai
                // READY/error; item lain dibersihkan di bawah
                // saat terbukti video baru.
                if (mediaItem == null) return
                val entry = MediaItems.queueEntryOf(mediaItem)
                val height = mediaItem.mediaMetadata.extras
                    ?.getInt(MediaItems.EXTRA_QUALITY_HEIGHT, 0) ?: 0
                currentQualityHeight = height
                currentQualityLabel = mediaItem.mediaMetadata
                    .extras?.getString(
                        MediaItems.EXTRA_QUALITY_LABEL
                    ) ?: ""
                intendedPositionMs = mediaItem.mediaMetadata.extras
                    ?.getLong(MediaItems.EXTRA_START_POSITION_MS, 0)
                    ?: 0
                val dashCap = mediaItem.mediaMetadata.extras
                    ?.getInt(MediaItems.EXTRA_DASH_CAP, 0) ?: 0
                val dashLock = mediaItem.mediaMetadata.extras
                    ?.getInt(MediaItems.EXTRA_DASH_LOCK, 0) ?: 0
                val itemIsDash = !mediaItem.mediaMetadata.extras
                    ?.getString(MediaItems.EXTRA_DASH_MPD)
                    .isNullOrBlank()
                if (PlaybackPolicy.shouldResetDashFallback(
                        lastDashVideoUrl, entry.url, itemIsDash
                    )
                ) {
                    // URL berubah atau item DASH baru eksplisit
                    // (putar ulang video sama): jatah fallback
                    // sekali penuh lagi. Item progressive hasil
                    // fallback URL sama tidak mereset. Bukan
                    // queue.current: transisi antrean commit
                    // duluan sebelum setMediaItem.
                    lastDashVideoUrl = entry.url
                    dashFallbackDone = false
                    actualQualityHeight = 0
                }
                currentIsDash = itemIsDash
                // Cap ditegakkan selector (manual maksimum /
                // Auto cap); progressive constraint bersih.
                applyTrackCap(
                    player,
                    if (itemIsDash) dashCap else 0,
                    if (itemIsDash) dashLock else 0
                )
                // Preferensi kualitas milik prefs user (Auto/
                // manual tersimpan), TIDAK ditimpa item yang
                // sedang diputar maupun langkah pemulihan.
                refreshQualityPref()
                applyingRecovery = false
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
                    // Video benar-benar baru: jatah tangga penuh,
                    // pemulihan video lama dibatalkan.
                    resolveAttempts = 0
                    lastRejectedHttp = null
                    retryPending = false
                    recoveryStatus = null
                    recoveryGeneration++
                    recoveryJob?.cancel()
                    recoveryJob = null
                    onNewVideoForAuto()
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
                // retryPending mati di error berikutnya (atau
                // READY), bukan sesudah prepare pemulihan.
                retryPending = false
                recoveryStatus = null
                applyingRecovery = false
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
                if (ResolverPolicy.isRejectedStream(httpStatus)) {
                    // 403/404/410: URL basi/ditolak. Jangan ulang
                    // URL sama, jangan mati total — tangga
                    // re-resolve segar terbatas (ResolverPolicy).
                    lastRejectedHttp = httpStatus
                    if (ResolverPolicy.nextStep(resolveAttempts) != null && queue.current != null
                    ) {
                        startRecovery(player)
                    } else {
                        cancelRetry()
                        finalError = "Stream ditolak/kedaluwarsa " +
                            "(HTTP $httpStatus) dan pemulihan " +
                            "gagal $resolveAttempts kali. " +
                            "Coba lagi untuk memuat ulang."
                        publishSessionExtras()
                        Log.w(
                            "STubeResolver",
                            "tangga habis http=$httpStatus " +
                                "attempts=$resolveAttempts"
                        )
                    }
                    return
                }
                if (PlaybackPolicy.shouldFallbackFromDash(
                        currentIsDash, dashFallbackDone,
                        error.errorCode, httpStatus
                    ) && queue.current != null
                ) {
                    // DASH gagal non-transient: fallback
                    // progressive SEKALI, posisi dipertahankan,
                    // tangga resolver (progressive) yang
                    // membatasi berikutnya, tidak loop ke DASH.
                    dashFallbackDone = true
                    currentIsDash = false
                    Log.w(
                        "STubeDash",
                        "fallback progressive sekali " +
                            "error=${error.errorCodeName} " +
                            "http=$httpStatus"
                    )
                    startRecovery(player)
                    return
                }
                if (PlaybackPolicy.shouldRetryError(
                        error.errorCode, httpStatus,
                        errorRetries
                    )
                ) {
                    errorRetries++
                    retryPending = true
                    recoveryStatus = "Jaringan terganggu, " +
                        "mencoba lagi… " +
                        "($errorRetries/" +
                        "${PlaybackPolicy.MAX_ERROR_RETRIES})"
                    publishSessionExtras()
                    val delay = PlaybackPolicy.retryDelayMs(
                        errorRetries
                    )
                    // Runnable disimpan agar pause/stop/next
                    // membatalkannya eksplisit tanpa membunuh
                    // callback lain (prefetch).
                    val runnable = Runnable {
                        retryRunnable = null
                        if (!stopping && exo === player) {
                            // Pause tidak membatalkan: prepare
                            // saat pause hanya memuat buffer.
                            // retryPending/status tetap sampai
                            // READY/error berikut (jujur di UI).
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

    /**
     * Satu langkah tangga resolver: re-resolve SEGAR video
     * sekarang, pilih format sesuai langkah, putar dari posisi
     * terakhir dengan preferensi kualitas user tetap utuh.
     * Langkah yang formatnya tidak tersedia lanjut ke langkah
     * berikutnya memakai hasil segar yang sama (tetap terhitung
     * percobaan, anti-loop). Gagal re-resolve = error final
     * jujur, bukan diam. Tiap langkah ter-log STubeResolver.
     */
    /**
     * Bersihkan latch pemulihan (retryPending + status) pada
     * return dini startRecovery, HANYA bila generasi ini masih
     * pemiliknya. Generasi basi karena pemulihan yang lebih
     * baru sudah mengambil alih tidak boleh menghapus status
     * pemilik baru; jalur pembatal (transisi/stop/item baru)
     * membersihkan latch-nya sendiri. Tanpa ini return basi
     * (generation/stopping/URL berubah) meninggalkan
     * retryPending menyala selamanya: UI menampilkan
     * memulihkan dan Coba lagi diabaikan sebagai
     * IGNORE_RECOVERY_RUNNING walau tidak ada yang jalan.
     */
    private fun clearRecoveryLatchIfOwner(generation: Int) {
        if (!PlaybackPolicy.shouldClearRecoveryLatch(
                generation, recoveryGeneration
            )
        ) {
            return
        }
        retryPending = false
        recoveryStatus = null
        publishSessionExtras()
    }

    private fun startRecovery(player: ExoPlayer) {
        val entry = queue.current ?: return
        // Tangga resolver selalu progressive (useDash=false
        // bawaan buildMediaItem): fallback DASH terpakai,
        // tidak kembali ke DASH dalam video ini.
        if (currentIsDash) {
            dashFallbackDone = true
            currentIsDash = false
        }
        val generation = ++recoveryGeneration
        val positionMs = player.currentPosition
            .coerceAtLeast(0)
            .takeIf { it > 0 } ?: intendedPositionMs
        val failedHeight = currentQualityHeight
        retryPending = true
        recoveryStatus = "Memulihkan stream…"
        finalError = null
        publishSessionExtras()
        recoveryJob?.cancel()
        recoveryJob = scope.launch {
            try {
                var step = ResolverPolicy.nextStep(resolveAttempts)
                var resolved: ResolvedVideo? = null
                while (step != null) {
                    // Jeda singkat antar re-resolve anti
                    // rate-limit, membesar per langkah tapi
                    // tidak terasa lambat.
                    if (resolveAttempts > 0) {
                        delay(
                            (400L * resolveAttempts)
                                .coerceAtMost(1_200L)
                        )
                    }
                    resolveAttempts++
                    recoveryStatus = "Memulihkan stream… " +
                        "langkah $resolveAttempts/" +
                        ResolverPolicy.MAX_RESOLVE_ATTEMPTS
                    publishSessionExtras()
                    Log.i(
                        "STubeResolver",
                        "langkah $resolveAttempts/" +
                            "${ResolverPolicy.MAX_RESOLVE_ATTEMPTS} " +
                            "$step http=$lastRejectedHttp " +
                            "posisi=${positionMs}ms " +
                            "gagal=${failedHeight}p " +
                            "preferensi=${preferredQualityHeight}p"
                    )
                    val fresh = resolved ?: run {
                        val startedAt = System.currentTimeMillis()
                        ExtractorRepo.resolve(entry.url).also {
                            resolved = it
                            Log.i(
                                "STubeResolver",
                                "re-resolve " +
                                    (System.currentTimeMillis() -
                                        startedAt) + "ms"
                            )
                        }
                    }
                    if (generation != recoveryGeneration ||
                        stopping || queue.current?.url != entry.url
                    ) {
                        Log.i(
                            "STubeResolver",
                            "pemulihan basi dibatalkan"
                        )
                        clearRecoveryLatchIfOwner(generation)
                        return@launch
                    }
                    val quality = ResolverPolicy.pickForStep(
                        step, fresh, preferredQualityHeight,
                        failedHeight
                    )
                    if (quality == null) {
                        Log.i(
                            "STubeResolver",
                            "$step tidak tersedia, lanjut tangga"
                        )
                        step = ResolverPolicy.nextStep(resolveAttempts)
                        continue
                    }
                    // Pencatatan putaran: pendingRecord yang
                    // belum READY tetap berlaku (video sama);
                    // yang sudah tercatat tidak dicatat ulang.
                    pendingRecord?.let {
                        if (it.video.url == entry.url) {
                            pendingRecord =
                                it.copy(video = fresh)
                        }
                    }
                    applyingRecovery = true
                    player.setMediaItem(
                        MediaItems.buildMediaItem(
                            fresh, quality,
                            pendingRecord?.source
                                ?: PlaySource.MANUAL,
                            pendingRecord?.sessionId ?: "",
                            positionMs,
                            // Eksplisit: semua langkah termasuk
                            // FRESH_SAME progressive, tidak
                            // kembali ke DASH (anti-loop).
                            useDash = PlaybackPolicy
                                .recoveryUseDash(step)
                        ),
                        // Live: posisi default tepi siaran, bukan
                        // posisi lama yang sudah lewat jendela.
                        if (entry.isLive) C.TIME_UNSET
                        else positionMs
                    )
                    player.prepare()
                    // retryPending tetap menyala sampai READY
                    // atau error berikutnya: UI jujur menampilkan
                    // memuat selama stream pemulihan buffering.
                    publishSessionExtras()
                    Log.i(
                        "STubeResolver",
                        "$step diterapkan ${quality.label} " +
                            "dari posisi ${positionMs}ms"
                    )
                    return@launch
                }
                retryPending = false
                recoveryStatus = null
                finalError = "Stream ditolak/kedaluwarsa (HTTP " +
                    "$lastRejectedHttp) dan semua format " +
                    "pemulihan tidak tersedia. Coba lagi."
                publishSessionExtras()
                Log.w(
                    "STubeResolver",
                    "tangga habis tanpa format tersedia"
                )
            } catch (e: CancellationException) {
                clearRecoveryLatchIfOwner(generation)
                throw e
            } catch (e: Exception) {
                if (generation != recoveryGeneration || stopping) {
                    clearRecoveryLatchIfOwner(generation)
                    return@launch
                }
                retryPending = false
                recoveryStatus = null
                finalError = "Pemulihan stream gagal: " +
                    (e.message ?: "sebab tidak diketahui") +
                    ". Coba lagi."
                publishSessionExtras()
                Log.w(
                    "STubeResolver",
                    "re-resolve gagal: ${e.message}"
                )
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
                            .add(setLiveModeCommand)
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
                    MediaItems.ACTION_SET_LIVE_MODE &&
                    controller.packageName == packageName
                ) {
                    applyLiveMode(
                        args.getBoolean(
                            MediaItems.EXTRA_LIVE_MODE, false
                        )
                    )
                    return Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS)
                    )
                }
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
            recoveryStatus?.let {
                putString(
                    MediaItems.EXTRA_SESSION_RECOVERY_STATUS, it
                )
            }
            putBoolean(
                MediaItems.EXTRA_SESSION_HAS_NEXT, queue.hasNext
            )
            putBoolean(
                MediaItems.EXTRA_SESSION_HAS_PREVIOUS,
                queue.hasPrevious
            )
            putInt(
                MediaItems.EXTRA_SESSION_ACTUAL_HEIGHT,
                actualQualityHeight
            )
        }
        session?.let {
            it.setSessionExtras(extras)
            it.setMediaButtonPreferences(mediaButtons())
        }
        queuePlayer?.notifyCommandsChanged()
    }

    private fun playNext(source: PlaySource, skipped: Int = 0) {
        val next = queue.peekNext()
        if (next == null) {
            Log.i(
                "STubePlayback",
                "next: antrean kosong, tidak ada yang diputar"
            )
            return
        }
        resolveAndPlay(
            next, source,
            commit = { queue.commitNext() },
            onPermanentFailure = { failure ->
                // Autoplay tidak boleh berhenti mati di video
                // UNPLAYABLE/privat/dihapus: buang entri itu dan
                // lanjut entri berikutnya, terbatas agar antrean
                // busuk semua tidak jadi loop resolve tanpa ujung.
                // Next manual tetap error jujur di tempat.
                if (source == PlaySource.AUTOPLAY &&
                    skipped < MAX_AUTOPLAY_SKIP &&
                    queue.dropNext(next.url)
                ) {
                    Log.i(
                        "STubePlayback",
                        "autoplay melewati video tidak " +
                            "tersedia url=${next.url} " +
                            "dilewati=${skipped + 1}"
                    )
                    publishSessionExtras()
                    playNext(source, skipped + 1)
                    true
                } else {
                    if (source == PlaySource.AUTOPLAY) {
                        queue.dropNext(next.url)
                    }
                    false
                }
            }
        )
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
        resolveAndPlay(
            previous, PlaySource.MANUAL,
            commit = { queue.commitPrevious() }
        )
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
        commit: () -> QueueEntry?,
        onPermanentFailure: (VideoOpenFailure) -> Boolean =
            { false }
    ) {
        if (stopping) return
        val generation = ++transitionGeneration
        cancelRetry()
        // Transisi antrean membatalkan pemulihan video lama dan
        // memberi video baru jatah tangga penuh.
        recoveryGeneration++
        recoveryJob?.cancel()
        recoveryJob = null
        resolveAttempts = 0
        lastRejectedHttp = null
        applyingRecovery = false
        intendedPositionMs = 0
        finalError = null
        recoveryStatus = null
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
                // R1: cap sesi jaringan yang masih berlaku
                // membatasi kualitas awal transisi antrean
                // Auto; manual memakai preferensi persis.
                val capHeight = if (isAutoQuality()) {
                    loadSessionCap()
                    // Rumus sama dengan UI/setAutoQuality:
                    // cap resolve dibatasi cap sesi meluruh,
                    // bukan preferred 720 mentah.
                    PlaybackPolicy.autoCapForResolve(
                        resolved.extractionMs, sessionCapNow()
                    )
                } else {
                    preferredQualityHeight
                }
                val quality = PlaybackPolicy.pickQuality(
                    resolved.qualities, capHeight
                )
                if (quality == null) {
                    val failure = VideoOpenError.classify(
                        "Tidak ada stream yang bisa diputar"
                    )
                    if (onPermanentFailure(failure)) {
                        return@launch
                    }
                    finalError = failure.message
                    publishSessionExtras()
                    return@launch
                }
                val player = exo ?: return@launch
                commit()
                // R1: commit transisi antrean = video baru
                // untuk Auto (dulu reset hanya jalur UI,
                // cap lama menolak penurunan sah autoplay).
                onNewVideoForAuto()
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
                        resolved, quality, source,
                        useDash = resolved.adaptive != null &&
                            !resolved.isLive,
                        dashCapHeight = capHeight,
                        dashLockHeight = if (isAutoQuality()) 0
                        else quality.height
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
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != transitionGeneration || stopping) {
                    return@launch
                }
                val failure = VideoOpenError.classify(e.message)
                Log.w(
                    "STubePlayback",
                    "resolve antrean gagal url=${entry.url} " +
                        "permanen=${failure.permanent}: " +
                        "${e.message}"
                )
                if (failure.permanent &&
                    onPermanentFailure(failure)
                ) {
                    return@launch
                }
                finalError = failure.message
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
                    } catch (e: CancellationException) {
                        throw e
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
        recoveryGeneration++
        recoveryJob?.cancel()
        recoveryJob = null
        resolveAttempts = 0
        lastRejectedHttp = null
        applyingRecovery = false
        intendedPositionMs = 0
        cancelRetry()
        cancelPrefetchCheck()
        resolveJob?.cancel()
        prefetchJob?.cancel()
        prefetchUrl = null
        finalError = null
        pendingRecord = null
        currentIsDash = false
        dashFallbackDone = false
        actualQualityHeight = 0
        lastDashVideoUrl = null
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
