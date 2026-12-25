package com.arbdevai.stube

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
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
    // Status pemulihan berjalan dari service ("Memulihkan
    // stream… langkah 2/4"); null = tidak ada pemulihan.
    val recoveryStatus: String? = null,
    val url: String = "",
    val viewCount: Long = 0,
    val isLive: Boolean = false,
    val uploaderAvatar: String? = null,
    val uploaderUrl: String? = null,
    val description: String? = null,
    val likeCount: Long = -1,
    val uploadDateMs: Long = -1,
    val ended: Boolean = false,
    val playbackSpeed: Float = 1f,
    // Kebenaran antrean dari service (session extras), bukan
    // tebakan daftar UI: tombol next/prev mengikuti ini.
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    // Izin notifikasi ditolak user (Android 13+): pemutaran tetap
    // jalan, tapi panel media/notifikasi mungkin tidak tampil.
    // Ditampilkan jujur di player, bukan disembunyikan.
    val notificationPermissionDenied: Boolean = false,
    /** Mode kualitas Auto (tersimpan antar sesi). */
    val qualityAuto: Boolean = true,
    // DASH adaptif aktif: ganti kualitas = cap selector,
    // bukan setMediaItem. quality = pilihan/cap user,
    // actualQualityHeight = yang benar-benar diputar
    // (label pill), bisa di bawah manual maksimum.
    val isDash: Boolean = false,
    val actualQualityHeight: Int = 0,
    // Mode live/background musik: handleAudioFocus mati di
    // service, berdampingan TikTok live tanpa di-pause dan
    // tanpa merebut fokus/mic. Persist stube_player.
    val liveMode: Boolean = false,
    // Niat putar (buffering pun true): kelayakan auto-PiP.
    val playWhenReady: Boolean = false,
    // Ukuran video asli untuk rasio aspek PiP (0 = belum tahu).
    val videoWidth: Int = 0,
    val videoHeight: Int = 0
)

/**
 * Sisi UI pemutaran. Nilainya yang dibuktikan: memegang siklus
 * hidup MediaController (connect/disconnect/resync sesudah
 * activity dibuat ulang), menerjemahkan keadaan controller +
 * metadata + session extras jadi StateFlow untuk Compose, dan
 * menyimpan NIAT terakhir user sebagai state selama controller
 * belum terhubung. Player + sesi + antrean dimiliki
 * PlaybackService; objek ini tidak memiliki player dan tidak
 * pernah dipanggil service (komunikasi hanya MediaController).
 */
object PlayerController {
    internal var appContext: Context? = null
    internal var controller: MediaController? = null
    internal var controllerFuture: ListenableFuture<MediaController>? =
        null
    internal var expectedDisconnect = false
    internal var resolved: ResolvedVideo? = null

    // Preferensi kualitas tersimpan antar sesi: Auto atau
    // manual tinggi tertentu. Manual dihormati persis; Auto
    // memilih dari kecepatan resolve nyata, maks 720p (jangan
    // 1080p di jaringan packet-loss HP user).
    internal var qualityAutoPref = true
    internal var qualityHeightPref = 720
    // Cap sesi jaringan Auto (ditulis service saat penurunan
    // terbukti diterapkan, meluruh per PlaybackPolicy).
    internal var autoSessionCapHeight = 0
    internal var autoSessionCapAtMs = 0L

    internal fun loadQualityPref(context: Context) {
        val prefs = context.getSharedPreferences(
            "stube_player", Context.MODE_PRIVATE
        )
        qualityAutoPref = prefs.getBoolean("quality_auto", true)
        qualityHeightPref = prefs.getInt("quality_height", 720)
        autoSessionCapHeight =
            prefs.getInt("auto_session_cap", 0)
        autoSessionCapAtMs =
            prefs.getLong("auto_session_cap_at", 0L)
    }

    internal fun saveQualityPref(context: Context) {
        context.getSharedPreferences(
            "stube_player", Context.MODE_PRIVATE
        ).edit()
            .putBoolean("quality_auto", qualityAutoPref)
            .putInt("quality_height", qualityHeightPref)
            .apply()
    }

    internal fun qualityCap(extractionMs: Long): Int =
        if (!qualityAutoPref) {
            qualityHeightPref
        } else {
            // Satu rumus dengan service/setAutoQuality: cap
            // resolve dibatasi cap sesi meluruh.
            PlaybackPolicy.autoCapForResolve(
                extractionMs,
                PlaybackPolicy.decayedSessionCap(
                    autoSessionCapHeight,
                    System.currentTimeMillis() -
                        autoSessionCapAtMs
                )
            )
        }

    /**
     * Niat terakhir user sebagai STATE, bukan slot lambda satu
     * aksi (aksi lama hilang diam-diam bila aksi baru datang
     * sebelum terhubung). Setiap perintah memperbarui niat ini;
     * saat controller terhubung niat diterapkan berurutan:
     * putar item -> sinkron antrean -> play/pause -> seek.
     */
    internal data class PlayRequest(
        val video: ResolvedVideo,
        val quality: QualityOption,
        val dashCapHeight: Int = 0,
        val dashLockHeight: Int = 0,
        val startPositionMs: Long,
        val source: PlaySource = PlaySource.MANUAL,
        val sessionId: String = ""
    )

    internal var desiredPlay: PlayRequest? = null
    internal var desiredQueue: MediaItems.QueueSync? = null
    internal var desiredPlayWhenReady: Boolean? = null
    internal var desiredSeekMs: Long? = null
    // Ketuk next/prev sebelum terhubung disimpan sebagai antrean
    // kronologis (true = next): ketuk dua kali tidak hilang dan
    // urutan next->prev tidak tertukar. Dibatasi agar ketukan
    // panik tidak jadi lompatan tak berujung.
    internal val pendingNav = ArrayDeque<Boolean>()

    internal val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state
    // Posisi terpisah dari state root: update 2x/detik hanya
    // menggerakkan seek bar/miniplayer, bukan recompose
    // seluruh app (bukti gfxinfo janky 69% 2026-12-26).
    internal val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs

    // Player untuk PlayerView = MediaController yang terhubung
    // (null sebelum terhubung/sesudah dilepas).
    internal val _player = MutableStateFlow<Player?>(null)
    val playerFlow: StateFlow<Player?> = _player

    internal val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
        }

        override fun onPlayWhenReadyChanged(
            playWhenReady: Boolean,
            reason: Int
        ) {
            _state.value = _state.value.copy(
                playWhenReady = playWhenReady
            )
        }

        override fun onVideoSizeChanged(
            videoSize: androidx.media3.common.VideoSize
        ) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _state.value = _state.value.copy(
                    videoWidth = videoSize.width,
                    videoHeight = videoSize.height
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val current = controller
            // Stop dari notifikasi/panel saat UI terbuka: item
            // dikosongkan service, UI ikut bersih, bukan
            // miniplayer hantu yang tidak bisa diputar.
            if (playbackState == Player.STATE_IDLE &&
                current != null && current.mediaItemCount == 0 &&
                desiredPlay == null &&
                _state.value.mode != PlayerMode.NONE
            ) {
                Log.i("STubePlayback", "sesi berhenti, UI direset")
                resetUiState()
                return
            }
            _state.value = _state.value.copy(
                buffering = playbackState == Player.STATE_BUFFERING,
                durationMs = current?.let { knownDurationMs(it) }
                    ?: _state.value.durationMs,
                isLive = _state.value.isLive ||
                    (current?.isCurrentMediaItemLive == true),
                ended = playbackState == Player.STATE_ENDED
            )
        }

        override fun onMediaItemTransition(
            mediaItem: MediaItem?,
            reason: Int
        ) {
            // Transisi dari antrean service (next/prev/autoplay
            // panel/headset/latar): UI mengikuti metadata item
            // baru, bukan mengira video lama masih jalan.
            val current = controller ?: return
            val item = mediaItem ?: current.currentMediaItem
                ?: return
            val entry = MediaItems.queueEntryOf(item)
            if (entry.url.isBlank()) return
            if (entry.url == _state.value.url) {
                // Item sama, format berubah (pemulihan resolver,
                // mis. turun kualitas/audio saja): kualitas UI
                // mengikuti, bukan tertinggal format lama.
                _state.value = _state.value.copy(
                    description = entry.description
                        ?: _state.value.description,
                    likeCount = if (entry.likeCount >= 0) {
                        entry.likeCount
                    } else _state.value.likeCount,
                    uploadDateMs = if (entry.uploadDateMs > 0) {
                        entry.uploadDateMs
                    } else _state.value.uploadDateMs,
                    quality = qualityOf(item),
                    isDash = isDashItem(item),
                    buffering = current.playbackState ==
                        Player.STATE_BUFFERING
                )
                return
            }
            val extras = item.mediaMetadata.extras
            resolved = null
            _state.value = _state.value.copy(
                title = entry.title,
                uploader = entry.uploader,
                thumbnail = entry.thumbnail,
                qualities = emptyList(),
                quality = qualityOf(item),
                isDash = isDashItem(item),
                actualQualityHeight = 0,
                extractionMs =
                    extras?.getLong(MediaItems.EXTRA_EXTRACTION_MS)
                        ?: 0,
                positionMs = 0,
                durationMs = knownDurationMs(current),
                buffering = current.playbackState ==
                    Player.STATE_BUFFERING,
                error = null,
                url = entry.url,
                viewCount = entry.viewCount,
                isLive = entry.isLive ||
                    current.isCurrentMediaItemLive,
                uploaderAvatar = entry.uploaderAvatar,
                uploaderUrl = entry.uploaderUrl,
                description = entry.description,
                likeCount = entry.likeCount,
                uploadDateMs = entry.uploadDateMs,
                ended = false
            )
            Log.i(
                "STubePlayback",
                "UI mengikuti transisi antrean service"
            )
        }

        override fun onTimelineChanged(
            timeline: Timeline,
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
            // Retry vs error final diputuskan service dan
            // disampaikan lewat session extras; di sini hanya
            // dicatat agar tidak senyap.
            Log.w(
                "STubePlayback",
                "controller error ${error.errorCodeName}"
            )
        }
    }

    internal fun isDashItem(item: MediaItem): Boolean =
        !item.mediaMetadata.extras
            ?.getString(MediaItems.EXTRA_DASH_MPD)
            .isNullOrBlank()

    internal fun qualityOf(item: MediaItem): QualityOption? {
        val extras = item.mediaMetadata.extras ?: return null
        val height = extras.getInt(
            MediaItems.EXTRA_QUALITY_HEIGHT, 0
        )
        val label = extras.getString(
            MediaItems.EXTRA_QUALITY_LABEL
        )
        if (height <= 0) {
            // Audio-only pemulihan: jujur di UI sebagai
            // "Audio", bukan kualitas hilang tanpa penjelasan.
            return if (label == "Audio") QualityOption(
                height = 0,
                videoUrl = item.localConfiguration?.uri
                    ?.toString() ?: "",
                audioUrl = null,
                label = "Audio"
            ) else null
        }
        return QualityOption(
            height = height,
            videoUrl = item.localConfiguration?.uri?.toString()
                ?: "",
            audioUrl = extras.getString(MediaItems.EXTRA_AUDIO_URL),
            label = label ?: "${height}p"
        )
    }

    internal fun resetUiState() {
        resolved = null
        desiredPlay = null
        desiredQueue = null
        desiredPlayWhenReady = null
        desiredSeekMs = null
        pendingNav.clear()
        _state.value = PlayerUiState(
            playbackSpeed = _state.value.playbackSpeed,
            notificationPermissionDenied =
                _state.value.notificationPermissionDenied,
            liveMode = _state.value.liveMode
        )
    }








    // Live / belum siap: duration == C.TIME_UNSET. Jangan dipaksa
    // 0 lalu ditampilkan 0:00; UI memakai isLive untuk badge LIVE.
    internal fun knownDurationMs(player: Player): Long =
        if (player.duration == C.TIME_UNSET) {
            0
        } else {
            player.duration.coerceAtLeast(0)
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

    /**
     * Pause eksplisit, BUKAN toggle: fallback web hanya
     * mematikan musik native sesudah halaman web tampil,
     * klik berulang tidak membalik play/pause (bukti HP
     * 2026-12-26 02:18 toggle tiap klik Putar lewat web).
     */
    fun pauseIfPlaying() {
        val connected = controller
        val playing = connected?.playWhenReady
            ?: desiredPlayWhenReady
            ?: _state.value.isPlaying
        if (!playing) return
        desiredPlayWhenReady = false
        if (connected != null) {
            desiredPlayWhenReady = null
            connected.playWhenReady = false
        }
    }

    fun togglePlayPause() {
        if (_state.value.ended) {
            replay()
            return
        }
        val target = !(controller?.playWhenReady
            ?: desiredPlayWhenReady
            ?: _state.value.isPlaying)
        desiredPlayWhenReady = target
        val connected = controller
        if (connected != null) {
            desiredPlayWhenReady = null
            connected.playWhenReady = target
        } else {
            appContext?.let { connect(it) }
        }
    }

    fun replay() {
        _state.value = _state.value.copy(ended = false, error = null)
        desiredSeekMs = 0
        desiredPlayWhenReady = true
        controller?.let { flushIntent(it) }
            ?: appContext?.let { connect(it) }
    }

    /**
     * Retry manual = perintah standar prepare + play. Service
     * mengenali prepare sesudah error final dan mereset jatah
     * retry-nya; tidak perlu custom command.
     */
    fun retry() {
        // Pemulihan sedang jalan: Coba lagi tidak mereset
        // tangga (service juga mengabaikan prepare-nya).
        if (_state.value.recoveryStatus != null &&
            _state.value.error == null
        ) {
            Log.i(
                "STubeResolver",
                "Coba lagi UI diabaikan, pemulihan jalan: " +
                    _state.value.recoveryStatus
            )
            return
        }
        _state.value = _state.value.copy(
            error = null, buffering = true
        )
        val connected = controller
        if (connected != null) {
            connected.prepare()
            connected.playWhenReady = true
        } else {
            desiredPlayWhenReady = true
            appContext?.let { connect(it) }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _state.value = _state.value.copy(playbackSpeed = speed)
        controller?.setPlaybackSpeed(speed)
    }

    fun seekBy(deltaMs: Long) {
        val duration = _state.value.durationMs
        if (duration <= 0) return
        val base = controller?.currentPosition
            ?: desiredSeekMs
            ?: _state.value.positionMs
        seekTo((base + deltaMs).coerceIn(0, duration))
    }

    fun seekTo(positionMs: Long) {
        desiredSeekMs = positionMs
        controller?.let { flushIntent(it) }
            ?: appContext?.let { connect(it) }
        val duration = _state.value.durationMs
        if (duration <= 0 || positionMs < duration) {
            _state.value = _state.value.copy(ended = false)
        }
    }

    fun refreshPosition() {
        val connected = controller ?: return
        if (_state.value.mode == PlayerMode.NONE) return
        _positionMs.value =
            connected.currentPosition.coerceAtLeast(0)
        val duration = knownDurationMs(connected)
        val live = _state.value.isLive ||
            connected.isCurrentMediaItemLive
        if (duration != _state.value.durationMs ||
            connected.isPlaying != _state.value.isPlaying ||
            live != _state.value.isLive
        ) {
            _state.value = _state.value.copy(
                durationMs = duration,
                isPlaying = connected.isPlaying,
                isLive = live
            )
        }
    }

    /**
     * Toggle mode live/background musik. Persist + kirim ke
     * service (custom command, hanya package sendiri);
     * controller belum terhubung = connect, nilai terkirim
     * saat terhubung dari pref/state.
     */
    fun setLiveMode(context: Context, enabled: Boolean) {
        context.getSharedPreferences(
            "stube_player", Context.MODE_PRIVATE
        ).edit().putBoolean("live_mode", enabled).apply()
        _state.value = _state.value.copy(liveMode = enabled)
        val connected = controller
        if (connected != null) {
            sendLiveMode(connected, enabled)
        } else {
            connect(context)
        }
        Log.i("STubePlayback", "toggle mode live=$enabled")
    }

    internal fun sendLiveMode(
        connected: MediaController,
        enabled: Boolean
    ) {
        val future = connected.sendCustomCommand(
            SessionCommand(
                MediaItems.ACTION_SET_LIVE_MODE, Bundle.EMPTY
            ),
            Bundle().apply {
                putBoolean(MediaItems.EXTRA_LIVE_MODE, enabled)
            }
        )
        future.addListener({
            val ok = try {
                future.get().resultCode ==
                    SessionResult.RESULT_SUCCESS
            } catch (e: Exception) {
                false
            }
            Log.i(
                "STubePlayback",
                "mode live terkirim=$ok nilai=$enabled"
            )
        }, ContextCompat.getMainExecutor(
            appContext ?: return
        ))
    }

    /**
     * Stop dari UI (tutup miniplayer): perintah standar stop ke
     * service (dia yang menghentikan player, melepas sesi, dan
     * menurunkan foreground), lalu lepas controller. Belum
     * terhubung = stopService langsung, niat dibersihkan.
     */
    fun stop(context: Context) {
        resetUiState()
        val connected = controller
        if (connected != null) {
            connected.stop()
            disconnect()
        } else {
            context.stopService(
                Intent(context, PlaybackService::class.java)
            )
        }
        Log.i("STubePlayback", "stop dari UI")
    }
}
