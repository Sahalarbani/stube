package com.arbdevai.stube

import android.os.Bundle
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/**
 * Pengkodean MediaItem + Bundle antara UI (MediaController) dan
 * PlaybackService. Satu-satunya jalur komunikasi UI<->service
 * adalah MediaController/MediaSession ini — tidak ada singleton
 * same-process yang dilewati service untuk bicara ke UI.
 *
 * MediaItem yang diputar membawa URL stream video di uri, URL
 * audio terpisah + identitas halaman di extras metadata (dibaca
 * MediaSource.Factory service untuk MergingMediaSource, dan UI
 * untuk resync miniplayer dari metadata sesi).
 */
object MediaItems {
    const val EXTRA_AUDIO_URL = "stube_audio_url"
    const val EXTRA_PAGE_URL = "stube_page_url"
    const val EXTRA_THUMBNAIL = "stube_thumbnail"
    const val EXTRA_UPLOADER_AVATAR = "stube_uploader_avatar"
    const val EXTRA_UPLOADER_URL = "stube_uploader_url"
    const val EXTRA_IS_LIVE = "stube_is_live"
    const val EXTRA_VIEW_COUNT = "stube_view_count"
    const val EXTRA_EXTRACTION_MS = "stube_extraction_ms"
    const val EXTRA_DURATION_SEC = "stube_duration_sec"
    const val EXTRA_DESCRIPTION = "stube_description"
    const val EXTRA_LIKE_COUNT = "stube_like_count"
    const val EXTRA_UPLOAD_DATE_MS = "stube_upload_date_ms"
    const val EXTRA_QUALITY_HEIGHT = "stube_quality_height"
    const val EXTRA_QUALITY_LABEL = "stube_quality_label"
    const val EXTRA_START_POSITION_MS = "stube_start_position_ms"
    // DASH tahap 2: MPD segar dari metadata resolve yang sama
    // (tidak di-cache, URL kedaluwarsa) + cap tinggi adaptif.
    // Manual = KUNCI persis (koreksi bukti HP 2026-12-25:
    // manual 1080 cap saja aktual tetap 720, user menilai
    // tidak berubah). Auto = cap adaptif tanpa kunci.
    const val EXTRA_DASH_MPD = "stube_dash_mpd"
    const val EXTRA_DASH_CAP = "stube_dash_cap"
    const val EXTRA_DASH_LOCK = "stube_dash_lock"

    // Session extras service -> semua controller: keadaan yang
    // tidak bisa dibaca dari Player standar (error final vs
    // sedang retry, ada/tidak next/prev antrean service).
    const val EXTRA_SESSION_ERROR = "stube_session_error"
    const val EXTRA_SESSION_RETRYING = "stube_session_retrying"
    // Status pemulihan yang sedang jalan ("Memulihkan stream…
    // langkah 2/4") agar UI jujur, bukan spinner tanpa kata.
    const val EXTRA_SESSION_RECOVERY_STATUS =
        "stube_session_recovery_status"
    const val EXTRA_SESSION_HAS_NEXT = "stube_session_has_next"
    const val EXTRA_SESSION_HAS_PREVIOUS = "stube_session_has_previous"
    // Tinggi video AKTUAL yang sedang diputar (DASH adaptif
    // bisa di bawah cap/manual): label UI memakai ini.
    const val EXTRA_SESSION_ACTUAL_HEIGHT = "stube_actual_height"

    // Sumber + sesi putaran item dari UI, agar service mencatat
    // recordPlayStart sesudah STATE_READY dengan atribusi benar.
    const val EXTRA_PLAY_SOURCE = "stube_play_source"
    const val EXTRA_SESSION_ID = "stube_session_id"

    /**
     * Custom command sesi. Bukan duplikasi perintah
     * standar: tidak ada perintah Player standar untuk menyerahkan
     * antrean berisi halaman yang BELUM ter-resolve jadi stream
     * (setMediaItems menganggap item siap putar). Next/prev/stop/
     * play/pause/retry semuanya perintah standar Player.
     */
    const val ACTION_SYNC_QUEUE = "com.arbdevai.stube.action.SYNC_QUEUE"

    /**
     * Custom command kedua, juga bukan duplikasi standar:
     * tidak ada perintah Player standar yang sampai ke
     * ExoPlayer service untuk mengganti handleAudioFocus
     * (COMMAND_SET_AUDIO_ATTRIBUTES tidak diekspos sesi ke
     * controller untuk ini). Mode live = handleAudioFocus
     * mati agar TikTok live/mic tidak mem-pause STube dan
     * STube tidak merebut fokus. Hanya package sendiri.
     */
    const val ACTION_SET_LIVE_MODE =
        "com.arbdevai.stube.action.SET_LIVE_MODE"
    const val EXTRA_LIVE_MODE = "stube_live_mode"

    fun buildMediaItem(
        video: ResolvedVideo,
        quality: QualityOption,
        source: PlaySource = PlaySource.MANUAL,
        sessionId: String = "",
        startPositionMs: Long = 0,
        useDash: Boolean = false,
        dashCapHeight: Int = 0,
        dashLockHeight: Int = 0
    ): MediaItem {
        val extras = Bundle().apply {
            quality.audioUrl?.let { putString(EXTRA_AUDIO_URL, it) }
            putString(EXTRA_PAGE_URL, video.url)
            video.thumbnail?.let { putString(EXTRA_THUMBNAIL, it) }
            video.uploaderAvatar?.let {
                putString(EXTRA_UPLOADER_AVATAR, it)
            }
            video.uploaderUrl?.let {
                putString(EXTRA_UPLOADER_URL, it)
            }
            putBoolean(EXTRA_IS_LIVE, video.isLive)
            putLong(EXTRA_VIEW_COUNT, video.viewCount)
            putLong(EXTRA_EXTRACTION_MS, video.extractionMs)
            putLong(EXTRA_DURATION_SEC, video.durationSec)
            video.description?.let {
                putString(EXTRA_DESCRIPTION, it)
            }
            putLong(EXTRA_LIKE_COUNT, video.likeCount)
            putLong(EXTRA_UPLOAD_DATE_MS, video.uploadDateMs)
            putString(EXTRA_PLAY_SOURCE, source.key)
            putString(EXTRA_SESSION_ID, sessionId)
            putInt(EXTRA_QUALITY_HEIGHT, quality.height)
            putString(EXTRA_QUALITY_LABEL, quality.label)
            putLong(EXTRA_START_POSITION_MS, startPositionMs)
            // DASH hanya VOD eligible (adaptive != null dari
            // evaluate tahap 1; live/post-live/OTF ditolak di
            // sana dan tetap jalur progressive kini). MPD
            // memuat SEMUA rep (maxHeight=0): cap ditegakkan
            // track selector agar manual bisa naik lagi tanpa
            // setMediaItem/buffer reset.
            val meta = video.adaptive
            if (useDash && meta != null && !video.isLive) {
                val mpd = DashManifest.buildMpd(meta, 0)
                if (mpd != null) {
                    putString(EXTRA_DASH_MPD, mpd)
                    putInt(
                        EXTRA_DASH_CAP,
                        if (dashCapHeight > 0) dashCapHeight
                        else quality.height
                    )
                    // Kunci hanya ke rep yang benar-benar ada
                    // di MPD ini; pilihan di luar grup codec
                    // turun ke rep terbesar di bawahnya.
                    putInt(
                        EXTRA_DASH_LOCK,
                        PlaybackPolicy.effectiveLockHeight(
                            dashLockHeight,
                            meta.video.map { it.height }
                        )
                    )
                    Log.i(
                        "STubeDash",
                        "MPD segar cap=" +
                            (if (dashCapHeight > 0) dashCapHeight
                            else quality.height) +
                            "p reps=" +
                            meta.video.map { it.height }
                    )
                } else {
                    Log.w("STubeDash", "MPD null, progressive")
                }
            }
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

    /** Entri antrean dari MediaItem yang sedang diputar. */
    fun queueEntryOf(item: MediaItem): QueueEntry {
        val metadata = item.mediaMetadata
        val extras = metadata.extras
        return QueueEntry(
            url = extras?.getString(EXTRA_PAGE_URL) ?: item.mediaId,
            title = metadata.title?.toString() ?: "",
            uploader = metadata.artist?.toString() ?: "",
            thumbnail = extras?.getString(EXTRA_THUMBNAIL),
            durationSec = extras?.getLong(EXTRA_DURATION_SEC) ?: 0,
            viewCount = extras?.getLong(EXTRA_VIEW_COUNT) ?: 0,
            isLive = extras?.getBoolean(EXTRA_IS_LIVE) == true,
            uploaderAvatar = extras?.getString(EXTRA_UPLOADER_AVATAR),
            uploaderUrl = extras?.getString(EXTRA_UPLOADER_URL),
            description = extras?.getString(EXTRA_DESCRIPTION),
            likeCount = extras?.getLong(EXTRA_LIKE_COUNT, -1)
                ?: -1,
            uploadDateMs = extras
                ?.getLong(EXTRA_UPLOAD_DATE_MS, -1) ?: -1
        )
    }

    /**
     * Format tunggal ramping: satu ArrayList<Bundle> per entri
     * (bukan delapan array paralel yang mudah tidak sinkron).
     * Kunci pendek per entri; field kosong tidak ditulis.
     */
    fun encodeQueueSync(
        currentUrl: String,
        upcoming: List<QueueEntry>,
        autoplay: Boolean
    ): Bundle = Bundle().apply {
        putString(KEY_CURRENT_URL, currentUrl)
        putBoolean(KEY_AUTOPLAY, autoplay)
        putParcelableArrayList(
            KEY_ENTRIES,
            ArrayList(upcoming.map { entry ->
                Bundle().apply {
                    putString("u", entry.url)
                    putString("t", entry.title)
                    putString("c", entry.uploader)
                    entry.thumbnail?.let { putString("th", it) }
                    entry.uploaderAvatar?.let { putString("av", it) }
                    entry.uploaderUrl?.let { putString("cu", it) }
                    putLong("d", entry.durationSec)
                    putLong("v", entry.viewCount)
                    putBoolean("l", entry.isLive)
                }
            })
        )
    }

    data class QueueSync(
        val currentUrl: String,
        val upcoming: List<QueueEntry>,
        val autoplay: Boolean
    )

    /** Null bila Bundle tidak lengkap/rusak (jangan crash service). */
    @Suppress("DEPRECATION")
    fun decodeQueueSync(bundle: Bundle): QueueSync? {
        val currentUrl = bundle.getString(KEY_CURRENT_URL)
            ?.takeIf { it.isNotBlank() } ?: return null
        val bundles = bundle.getParcelableArrayList<Bundle>(
            KEY_ENTRIES
        ) ?: return null
        val entries = bundles.mapNotNull { entry ->
            val url = entry.getString("u")
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            QueueEntry(
                url = url,
                title = entry.getString("t") ?: "",
                uploader = entry.getString("c") ?: "",
                thumbnail = entry.getString("th"),
                durationSec = entry.getLong("d"),
                viewCount = entry.getLong("v"),
                isLive = entry.getBoolean("l"),
                uploaderAvatar = entry.getString("av"),
                uploaderUrl = entry.getString("cu")
            )
        }
        return QueueSync(
            currentUrl = currentUrl,
            upcoming = entries,
            autoplay = bundle.getBoolean(KEY_AUTOPLAY, true)
        )
    }

    private const val KEY_CURRENT_URL = "q_current_url"
    private const val KEY_AUTOPLAY = "q_autoplay"
    private const val KEY_ENTRIES = "q_entries"
}
