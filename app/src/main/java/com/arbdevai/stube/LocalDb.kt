package com.arbdevai.stube

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import java.util.Calendar

/**
 * Database lokal STube (keputusan user 2026-12-23: lokal + Firebase,
 * lokal = sumber kebenaran, load cepat, offline jalan; Firebase =
 * lapisan sync async antar HP, menyusul saat project-nya ada).
 *
 * SQLite bawaan Android lewat SQLiteOpenHelper, tanpa dependensi
 * baru (Room/KSP tidak ditambah demi risiko CI + ukuran APK).
 * Semua method harus dipanggil dari thread IO; pemanggil yang
 * mengatur dispatcher. Gagal DB tidak pernah boleh menjatuhkan
 * player/UI: semua operasi dibungkus try/catch dan hanya di-log
 * (tanpa query, tanpa email, tanpa cookie).
 *
 * Catatan API 29 (minSdk STube): SQLite 3.22, sintaks UPSERT
 * INSERT ... ON CONFLICT DO UPDATE TIDAK ada (butuh 3.24, pelajaran
 * Sboard v1.0.45). Pola di sini selalu baca-dulu-lalu-tulis dengan
 * insertWithOnConflict(CONFLICT_REPLACE).
 *
 * Kolom dirty + updated_at disiapkan untuk sync Firebase: baris
 * berubah ditandai dirty=1, mesin sync (Bagian 2) yang mengosongkan
 * setelah terkirim. Tanpa Firebase kolom ini tidak berpengaruh.
 */
data class WatchRecord(
    val videoId: String,
    val url: String,
    val title: String,
    val uploader: String,
    val thumbnail: String?,
    val durationSec: Long,
    val lastPositionMs: Long,
    val totalWatchedSec: Long,
    val playCount: Int,
    val completedCount: Int,
    val skipCount: Int,
    val lastWatchedAt: Long,
    val updatedAt: Long,
    val dirty: Boolean,
    // Sinyal lengkap v0.8.0 (default agar konstruktor lama/sync tetap jalan).
    val lastSource: String = PlaySource.MANUAL.key,
    val manualPlays: Int = 0,
    val autoplayPlays: Int = 0,
    val searchPlays: Int = 0,
    val historyPlays: Int = 0,
    val webPlays: Int = 0,
    val replayCount: Int = 0,
    val lastSkipSec: Long = -1,
    val lastHour: Int = -1,
    val lastSessionId: String = "",
    // Alamat channel (v3); null di riwayat lama.
    val uploaderUrl: String? = null,
    val uploaderAvatar: String? = null
) {
    /** 0..1 porsi durasi yang sudah ditonton pada posisi terakhir. */
    val progressFraction: Float
        get() = if (durationSec > 0) {
            (lastPositionMs / 1000f / durationSec).coerceIn(0f, 1f)
        } else {
            0f
        }

    /** Layak ditawarkan "lanjutkan": sudah jalan, belum hampir habis. */
    val resumable: Boolean
        get() = durationSec > 60 &&
            lastPositionMs > 10_000 &&
            lastPositionMs < (durationSec - 15) * 1000
}

data class SearchRecord(
    val query: String,
    val count: Int,
    val lastAt: Long,
    val updatedAt: Long,
    val dirty: Boolean
)

/** Sumber putar: pilihan manual jauh lebih kuat dari autoplay. */
enum class PlaySource(val key: String, val weightFactor: Double) {
    MANUAL("manual", 1.0),
    SEARCH("search", 1.0),
    HISTORY("history", 0.8),
    WEB("web", 0.8),
    AUTOPLAY("autoplay", 0.25);

    companion object {
        fun fromKey(key: String): PlaySource =
            entries.firstOrNull { it.key == key } ?: MANUAL
    }
}

data class ImpressionRecord(
    val videoId: String,
    val title: String,
    val uploader: String,
    val impressionCount: Int,
    val clickCount: Int,
    val lastImpressionAt: Long
)

data class NotInterestedRecord(
    val videoId: String,
    val title: String,
    val uploader: String,
    val createdAt: Long
)

// Regex dikompilasi SEKALI. Versi lama membangun 3 Regex baru di
// tiap panggilan; di jalur ranking antrean (ratusan kandidat)
// itu ikut menyumbang ANR klik v0.8.0.
private val VideoIdPatterns = listOf(
    Regex("[?&]v=([A-Za-z0-9_-]{6,})"),
    Regex("/(?:shorts|live|embed)/([A-Za-z0-9_-]{6,})"),
    Regex("youtu\\.be/([A-Za-z0-9_-]{6,})")
)

/** ID video dari URL watch/shorts/live/youtu.be; null bila tidak dikenal. */
fun videoIdOf(url: String): String? {
    for (pattern in VideoIdPatterns) {
        pattern.find(url)?.let { return it.groupValues[1] }
    }
    return null
}

object LocalDb {
    private const val DB_NAME = "stube.db"
    private const val DB_VERSION = 3
    private const val TAG = "STubeDb"
    private const val MAX_HISTORY = 500
    private const val MAX_SEARCHES = 200
    private const val MAX_IMPRESSIONS = 500
    private const val MAX_EVENTS = 1000

    @Volatile
    private var helper: SQLiteOpenHelper? = null

    fun init(context: Context) {
        if (helper == null) {
            synchronized(this) {
                if (helper == null) {
                    helper = object : SQLiteOpenHelper(
                        context.applicationContext, DB_NAME, null, DB_VERSION
                    ) {
                        override fun onCreate(db: SQLiteDatabase) {
                            createV1Tables(db)
                            migrateToV2(db)
                            migrateToV3(db)
                        }

                        override fun onUpgrade(
                            db: SQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int
                        ) {
                            // Migrasi nyata, JANGAN drop: history user
                            // bukan sampah. v1 -> v2 hanya menambah
                            // kolom sinyal + tabel baru.
                            if (oldVersion < 2) migrateToV2(db)
                            if (oldVersion < 3) migrateToV3(db)
                        }

                        override fun onDowngrade(
                            db: SQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int
                        ) {
                            // Skema aditif (kolom/tabel baru saja):
                            // kode lama aman membacanya. Kosong
                            // disengaja: versi ini jadi titik
                            // turun aman bila DB naik versi lagi
                            // (yang menjalankan onDowngrade adalah
                            // APK tujuan turun). Ini TIDAK
                            // melindungi turun ke APK lama yang
                            // belum punya onDowngrade.
                        }
                    }
                }
            }
        }
    }


    private fun createV1Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS watch_history (
                video_id TEXT PRIMARY KEY,
                url TEXT NOT NULL,
                title TEXT NOT NULL,
                uploader TEXT NOT NULL,
                thumbnail TEXT,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                last_position_ms INTEGER NOT NULL DEFAULT 0,
                total_watched_sec INTEGER NOT NULL DEFAULT 0,
                play_count INTEGER NOT NULL DEFAULT 0,
                completed_count INTEGER NOT NULL DEFAULT 0,
                skip_count INTEGER NOT NULL DEFAULT 0,
                last_watched_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_watch_last " +
                "ON watch_history(last_watched_at DESC)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_log (
                query TEXT PRIMARY KEY,
                count INTEGER NOT NULL DEFAULT 0,
                last_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
    }

    /** v2: kolom sinyal lengkap + impresi + tidak-tertarik + event. */
    private fun migrateToV2(db: SQLiteDatabase) {
        val columns = listOf(
            "last_source TEXT NOT NULL DEFAULT 'manual'",
            "manual_plays INTEGER NOT NULL DEFAULT 0",
            "autoplay_plays INTEGER NOT NULL DEFAULT 0",
            "search_plays INTEGER NOT NULL DEFAULT 0",
            "history_plays INTEGER NOT NULL DEFAULT 0",
            "web_plays INTEGER NOT NULL DEFAULT 0",
            "replay_count INTEGER NOT NULL DEFAULT 0",
            "last_skip_sec INTEGER NOT NULL DEFAULT -1",
            "last_hour INTEGER NOT NULL DEFAULT -1",
            "last_session_id TEXT NOT NULL DEFAULT ''"
        )
        for (column in columns) {
            try {
                db.execSQL("ALTER TABLE watch_history ADD COLUMN $column")
            } catch (e: Exception) {
                // Kolom sudah ada (instalasi baru lewat onCreate).
                Log.w(TAG, "migrasi kolom dilewati: ${e.message}")
            }
        }
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS impressions (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL DEFAULT '',
                uploader TEXT NOT NULL DEFAULT '',
                impression_count INTEGER NOT NULL DEFAULT 0,
                click_count INTEGER NOT NULL DEFAULT 0,
                last_impression_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS not_interested (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL DEFAULT '',
                uploader TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS watch_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                video_id TEXT NOT NULL,
                session_id TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL DEFAULT 'manual',
                started_at INTEGER NOT NULL DEFAULT 0,
                hour INTEGER NOT NULL DEFAULT -1,
                watched_sec INTEGER NOT NULL DEFAULT 0,
                completed INTEGER NOT NULL DEFAULT 0,
                skip_at_sec INTEGER NOT NULL DEFAULT -1
            )
            """.trimIndent()
        )
    }

    /**
     * v3 halaman channel: alamat+avatar channel di riwayat
     * (nullable, riwayat lama tetap hidup) + tabel Ikuti lokal.
     * Ikuti lokal BUKAN subscribe akun YouTube; hanya tersimpan
     * di HP ini (label UI wajib jujur soal itu).
     */
    private fun migrateToV3(db: SQLiteDatabase) {
        for (column in listOf(
            "uploader_url TEXT",
            "uploader_avatar TEXT"
        )) {
            try {
                db.execSQL("ALTER TABLE watch_history ADD COLUMN $column")
            } catch (e: Exception) {
                Log.w(TAG, "migrasi v3 dilewati: ${e.message}")
            }
        }
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS followed_channels (
                channel_url TEXT PRIMARY KEY,
                name TEXT NOT NULL DEFAULT '',
                avatar TEXT,
                followed_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    private fun db(): SQLiteDatabase? = try {
        helper?.writableDatabase
    } catch (e: Exception) {
        Log.w(TAG, "db tidak terbuka: ${e.message}")
        null
    }

    private fun cursorToRecord(
        cursor: android.database.Cursor
    ): WatchRecord {
        fun str(name: String): String {
            val i = cursor.getColumnIndex(name)
            return if (i >= 0) cursor.getString(i) ?: "" else ""
        }
        fun lng(name: String): Long {
            val i = cursor.getColumnIndex(name)
            return if (i >= 0) cursor.getLong(i) else 0L
        }
        fun int(name: String): Int {
            val i = cursor.getColumnIndex(name)
            return if (i >= 0) cursor.getInt(i) else 0
        }
        val thumbIndex = cursor.getColumnIndex("thumbnail")
        return WatchRecord(
            videoId = str("video_id"),
            url = str("url"),
            title = str("title"),
            uploader = str("uploader"),
            thumbnail = if (thumbIndex >= 0) {
                cursor.getString(thumbIndex)
            } else {
                null
            },
            durationSec = lng("duration_sec"),
            lastPositionMs = lng("last_position_ms"),
            totalWatchedSec = lng("total_watched_sec"),
            playCount = int("play_count"),
            completedCount = int("completed_count"),
            skipCount = int("skip_count"),
            lastWatchedAt = lng("last_watched_at"),
            updatedAt = lng("updated_at"),
            dirty = int("dirty") != 0,
            lastSource = str("last_source").ifBlank { "manual" },
            manualPlays = int("manual_plays"),
            autoplayPlays = int("autoplay_plays"),
            searchPlays = int("search_plays"),
            historyPlays = int("history_plays"),
            webPlays = int("web_plays"),
            replayCount = int("replay_count"),
            lastSkipSec = if (cursor.getColumnIndex("last_skip_sec") >= 0) {
                lng("last_skip_sec")
            } else {
                -1L
            },
            lastHour = if (cursor.getColumnIndex("last_hour") >= 0) {
                int("last_hour")
            } else {
                -1
            },
            lastSessionId = str("last_session_id"),
            uploaderUrl = str("uploader_url").ifBlank { null },
            uploaderAvatar = str("uploader_avatar").ifBlank { null }
        )
    }

    private fun readRecord(db: SQLiteDatabase, videoId: String): WatchRecord? {
        db.query(
            "watch_history", null, "video_id = ?",
            arrayOf(videoId), null, null, null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return cursorToRecord(cursor)
        }
    }

    private fun writeRecord(db: SQLiteDatabase, record: WatchRecord) {
        val values = ContentValues().apply {
            put("video_id", record.videoId)
            put("url", record.url)
            put("title", record.title)
            put("uploader", record.uploader)
            put("thumbnail", record.thumbnail)
            put("duration_sec", record.durationSec)
            put("last_position_ms", record.lastPositionMs)
            put("total_watched_sec", record.totalWatchedSec)
            put("play_count", record.playCount)
            put("completed_count", record.completedCount)
            put("skip_count", record.skipCount)
            put("last_watched_at", record.lastWatchedAt)
            put("updated_at", record.updatedAt)
            put("dirty", if (record.dirty) 1 else 0)
            put("last_source", record.lastSource)
            put("manual_plays", record.manualPlays)
            put("autoplay_plays", record.autoplayPlays)
            put("search_plays", record.searchPlays)
            put("history_plays", record.historyPlays)
            put("web_plays", record.webPlays)
            put("replay_count", record.replayCount)
            put("last_skip_sec", record.lastSkipSec)
            put("last_hour", record.lastHour)
            put("last_session_id", record.lastSessionId)
            put("uploader_url", record.uploaderUrl)
            put("uploader_avatar", record.uploaderAvatar)
        }
        db.insertWithOnConflict(
            "watch_history", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    /**
     * Posisi resume tersimpan, BACA SAJA tanpa mencatat putaran.
     * Pencatatan putaran (recordPlayStart) hanya sesudah player
     * STATE_READY: stream 403/gagal tidak boleh tercatat sebagai
     * tontonan dan mencemari profil personal.
     */
    fun resumePositionMs(url: String, isLive: Boolean): Long {
        if (isLive) return 0
        val videoId = videoIdOf(url) ?: return 0
        val database = db() ?: return 0
        return try {
            val old = readRecord(database, videoId)
            if (old != null && old.resumable) {
                old.lastPositionMs
            } else {
                0L
            }
        } catch (e: Exception) {
            Log.w(TAG, "resumePositionMs gagal: ${e.message}")
            0
        }
    }

    /**
     * Video TERBUKTI mulai diputar (STATE_READY): catat metadata
     * + play_count naik.
     * Posisi terakhir lama dipertahankan (untuk resume), kecuali
     * video sebelumnya sudah selesai -> mulai dari awal lagi.
     * Mengembalikan posisi resume (ms) yang layak dipakai, 0 bila
     * mulai dari awal.
     */
    fun recordPlayStart(
        video: ResolvedVideo,
        source: PlaySource = PlaySource.MANUAL,
        sessionId: String = ""
    ): Long {
        val videoId = videoIdOf(video.url) ?: return 0
        val database = db() ?: return 0
        return try {
            val now = System.currentTimeMillis()
            val old = readRecord(database, videoId)
            val resume = if (old != null && old.resumable &&
                !video.isLive
            ) {
                old.lastPositionMs
            } else {
                0L
            }
            writeRecord(
                database,
                WatchRecord(
                    videoId = videoId,
                    url = video.url,
                    title = video.title,
                    uploader = video.uploader,
                    thumbnail = video.thumbnail ?: old?.thumbnail,
                    durationSec = if (video.durationSec > 0) {
                        video.durationSec
                    } else {
                        old?.durationSec ?: 0
                    },
                    lastPositionMs = resume,
                    totalWatchedSec = old?.totalWatchedSec ?: 0,
                    playCount = (old?.playCount ?: 0) + 1,
                    completedCount = old?.completedCount ?: 0,
                    skipCount = old?.skipCount ?: 0,
                    lastWatchedAt = now,
                    updatedAt = now,
                    dirty = true,
                    lastSource = source.key,
                    manualPlays = (old?.manualPlays ?: 0) +
                        if (source == PlaySource.MANUAL) 1 else 0,
                    autoplayPlays = (old?.autoplayPlays ?: 0) +
                        if (source == PlaySource.AUTOPLAY) 1 else 0,
                    searchPlays = (old?.searchPlays ?: 0) +
                        if (source == PlaySource.SEARCH) 1 else 0,
                    historyPlays = (old?.historyPlays ?: 0) +
                        if (source == PlaySource.HISTORY) 1 else 0,
                    webPlays = (old?.webPlays ?: 0) +
                        if (source == PlaySource.WEB) 1 else 0,
                    // Putar lagi setelah pernah selesai = replay,
                    // sinyal kepuasan terkuat.
                    replayCount = (old?.replayCount ?: 0) +
                        if (old != null && old.completedCount > 0 &&
                            resume == 0L
                        ) {
                            1
                        } else {
                            0
                        },
                    lastSkipSec = old?.lastSkipSec ?: -1,
                    lastHour = Calendar.getInstance()
                        .get(Calendar.HOUR_OF_DAY),
                    lastSessionId = sessionId,
                    uploaderUrl = video.uploaderUrl ?: old?.uploaderUrl,
                    uploaderAvatar = video.uploaderAvatar
                        ?: old?.uploaderAvatar
                )
            )
            trimHistory(database)
            resume
        } catch (e: Exception) {
            Log.w(TAG, "recordPlayStart gagal: ${e.message}")
            0
        }
    }

    /**
     * Progres berkala selama memutar: posisi terakhir + tambahan
     * detik yang benar-benar ditonton pada sesi ini (delta, bukan
     * posisi, agar seek tidak menggelembungkan total tonton).
     */
    fun recordProgress(
        url: String,
        positionMs: Long,
        watchedDeltaSec: Long
    ) {
        val videoId = videoIdOf(url) ?: return
        val database = db() ?: return
        try {
            val old = readRecord(database, videoId) ?: return
            val now = System.currentTimeMillis()
            writeRecord(
                database,
                old.copy(
                    // positionMs < 0 = posisi tidak diketahui
                    // (player sudah berganti/ditutup): pertahankan
                    // posisi lama, jangan di-nol-kan.
                    lastPositionMs = if (positionMs >= 0) {
                        positionMs
                    } else {
                        old.lastPositionMs
                    },
                    totalWatchedSec = old.totalWatchedSec +
                        watchedDeltaSec.coerceAtLeast(0),
                    lastWatchedAt = now,
                    updatedAt = now,
                    dirty = true
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordProgress gagal: ${e.message}")
        }
    }

    /** Video habis diputar sampai akhir. */
    fun recordCompleted(url: String) {
        val videoId = videoIdOf(url) ?: return
        val database = db() ?: return
        try {
            val old = readRecord(database, videoId) ?: return
            val now = System.currentTimeMillis()
            writeRecord(
                database,
                old.copy(
                    lastPositionMs = 0,
                    completedCount = old.completedCount + 1,
                    lastWatchedAt = now,
                    updatedAt = now,
                    dirty = true
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordCompleted gagal: ${e.message}")
        }
    }

    /**
     * Ditinggal sebelum selesai: catat detik persis saat ditinggal.
     * Skip detik ke-3 ("nggak mau") jauh lebih negatif dari detik
     * ke-40 ("kurang cocok"); rumus selera yang membedakan.
     */
    fun recordSkip(url: String, watchedSec: Long) {
        val videoId = videoIdOf(url) ?: return
        val database = db() ?: return
        try {
            val old = readRecord(database, videoId) ?: return
            val now = System.currentTimeMillis()
            writeRecord(
                database,
                old.copy(
                    skipCount = old.skipCount + 1,
                    lastSkipSec = watchedSec.coerceAtLeast(0),
                    updatedAt = now,
                    dirty = true
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordSkip gagal: ${e.message}")
        }
    }

    /** Satu putaran selesai dicatat sebagai event (sesi/jam/sumber). */
    fun recordPlayEvent(
        url: String,
        sessionId: String,
        source: PlaySource,
        startedAt: Long,
        watchedSec: Long,
        completed: Boolean,
        skipAtSec: Long
    ) {
        val videoId = videoIdOf(url) ?: return
        val database = db() ?: return
        try {
            val values = ContentValues().apply {
                put("video_id", videoId)
                put("session_id", sessionId)
                put("source", source.key)
                put("started_at", startedAt)
                put(
                    "hour",
                    Calendar.getInstance().apply {
                        timeInMillis = startedAt
                    }.get(Calendar.HOUR_OF_DAY)
                )
                put("watched_sec", watchedSec.coerceAtLeast(0))
                put("completed", if (completed) 1 else 0)
                put("skip_at_sec", skipAtSec)
            }
            database.insert("watch_events", null, values)
            database.execSQL(
                "DELETE FROM watch_events WHERE id NOT IN " +
                    "(SELECT id FROM watch_events " +
                    "ORDER BY id DESC LIMIT $MAX_EVENTS)"
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordPlayEvent gagal: ${e.message}")
        }
    }

    /**
     * Impresi Beranda personal: kartu yang ditampilkan tapi tidak
     * diketuk berulang = sinyal bosan. Dicatat sekali per muat
     * daftar (bukan per frame), maks 30 kartu, di-prune berkala.
     */
    fun recordImpressions(videos: List<VideoItem>) {
        val database = db() ?: return
        try {
            val now = System.currentTimeMillis()
            for (video in videos.take(30)) {
                val videoId = videoIdOf(video.url) ?: continue
                var count = 1
                var clicks = 0
                database.query(
                    "impressions",
                    arrayOf("impression_count", "click_count"),
                    "video_id = ?", arrayOf(videoId), null, null, null
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        count = cursor.getInt(0) + 1
                        clicks = cursor.getInt(1)
                    }
                }
                val values = ContentValues().apply {
                    put("video_id", videoId)
                    put("title", video.title)
                    put("uploader", video.uploader)
                    put("impression_count", count)
                    put("click_count", clicks)
                    put("last_impression_at", now)
                }
                database.insertWithOnConflict(
                    "impressions", null, values,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            database.execSQL(
                "DELETE FROM impressions WHERE video_id NOT IN " +
                    "(SELECT video_id FROM impressions " +
                    "ORDER BY last_impression_at DESC " +
                    "LIMIT $MAX_IMPRESSIONS)"
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordImpressions gagal: ${e.message}")
        }
    }

    fun recordImpressionClick(url: String) {
        val videoId = videoIdOf(url) ?: return
        val database = db() ?: return
        try {
            database.execSQL(
                "UPDATE impressions SET click_count = click_count + 1 " +
                    "WHERE video_id = ?",
                arrayOf(videoId)
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordImpressionClick gagal: ${e.message}")
        }
    }

    fun impressions(): List<ImpressionRecord> {
        val database = db() ?: return emptyList()
        return try {
            val result = mutableListOf<ImpressionRecord>()
            database.query(
                "impressions", null, null, null, null, null,
                "last_impression_at DESC", MAX_IMPRESSIONS.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        ImpressionRecord(
                            videoId = cursor.getString(0) ?: "",
                            title = cursor.getString(1) ?: "",
                            uploader = cursor.getString(2) ?: "",
                            impressionCount = cursor.getInt(3),
                            clickCount = cursor.getInt(4),
                            lastImpressionAt = cursor.getLong(5)
                        )
                    )
                }
            }
            result
        } catch (e: Exception) {
            Log.w(TAG, "impressions gagal: ${e.message}")
            emptyList()
        }
    }

    /** "Tidak tertarik" eksplisit: video + topiknya diturunkan kuat. */
    fun recordNotInterested(video: VideoItem) {
        val videoId = videoIdOf(video.url) ?: return
        val database = db() ?: return
        try {
            val values = ContentValues().apply {
                put("video_id", videoId)
                put("title", video.title)
                put("uploader", video.uploader)
                put("created_at", System.currentTimeMillis())
            }
            database.insertWithOnConflict(
                "not_interested", null, values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordNotInterested gagal: ${e.message}")
        }
    }

    fun notInterested(): List<NotInterestedRecord> {
        val database = db() ?: return emptyList()
        return try {
            val result = mutableListOf<NotInterestedRecord>()
            database.query(
                "not_interested", null, null, null, null, null,
                "created_at DESC", "200"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        NotInterestedRecord(
                            videoId = cursor.getString(0) ?: "",
                            title = cursor.getString(1) ?: "",
                            uploader = cursor.getString(2) ?: "",
                            createdAt = cursor.getLong(3)
                        )
                    )
                }
            }
            result
        } catch (e: Exception) {
            Log.w(TAG, "notInterested gagal: ${e.message}")
            emptyList()
        }
    }

    fun recordSearch(rawQuery: String) {
        val query = rawQuery.trim().lowercase()
        if (query.isBlank()) return
        val database = db() ?: return
        try {
            val now = System.currentTimeMillis()
            var count = 1
            database.query(
                "search_log", arrayOf("count"), "query = ?",
                arrayOf(query), null, null, null
            ).use { cursor ->
                if (cursor.moveToFirst()) count = cursor.getInt(0) + 1
            }
            val values = ContentValues().apply {
                put("query", query)
                put("count", count)
                put("last_at", now)
                put("updated_at", now)
                put("dirty", 1)
            }
            database.insertWithOnConflict(
                "search_log", null, values, SQLiteDatabase.CONFLICT_REPLACE
            )
            database.execSQL(
                "DELETE FROM search_log WHERE query NOT IN " +
                    "(SELECT query FROM search_log " +
                    "ORDER BY last_at DESC LIMIT $MAX_SEARCHES)"
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordSearch gagal: ${e.message}")
        }
    }

    /** Riwayat terbaru dulu. */
    fun history(limit: Int = 100): List<WatchRecord> {
        val database = db() ?: return emptyList()
        return try {
            val result = mutableListOf<WatchRecord>()
            database.query(
                "watch_history", null, null, null, null, null,
                "last_watched_at DESC", limit.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(cursorToRecord(cursor))
                }
            }
            result
        } catch (e: Exception) {
            Log.w(TAG, "history gagal: ${e.message}")
            emptyList()
        }
    }

    fun searches(limit: Int = 50): List<SearchRecord> {
        val database = db() ?: return emptyList()
        return try {
            val result = mutableListOf<SearchRecord>()
            database.query(
                "search_log", null, null, null, null, null,
                "last_at DESC", limit.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        SearchRecord(
                            query = cursor.getString(0),
                            count = cursor.getInt(1),
                            lastAt = cursor.getLong(2),
                            updatedAt = cursor.getLong(3),
                            dirty = cursor.getInt(4) != 0
                        )
                    )
                }
            }
            result
        } catch (e: Exception) {
            Log.w(TAG, "searches gagal: ${e.message}")
            emptyList()
        }
    }

    fun deleteHistoryItem(videoId: String) {
        val database = db() ?: return
        try {
            database.delete(
                "watch_history", "video_id = ?", arrayOf(videoId)
            )
        } catch (e: Exception) {
            Log.w(TAG, "deleteHistoryItem gagal: ${e.message}")
        }
    }

    fun clearHistory() {
        val database = db() ?: return
        try {
            database.delete("watch_history", null, null)
            database.delete("search_log", null, null)
            database.delete("watch_events", null, null)
            database.delete("impressions", null, null)
            database.delete("not_interested", null, null)
        } catch (e: Exception) {
            Log.w(TAG, "clearHistory gagal: ${e.message}")
        }
    }

    /** Ikuti lokal: channel ini diikuti di HP ini? */
    fun isFollowed(channelUrl: String): Boolean {
        val database = db() ?: return false
        return try {
            database.query(
                "followed_channels", arrayOf("channel_url"),
                "channel_url = ?", arrayOf(channelUrl),
                null, null, null
            ).use { it.moveToFirst() }
        } catch (e: Exception) {
            Log.w(TAG, "isFollowed gagal: ${e.message}")
            false
        }
    }

    /** Toggle Ikuti lokal; mengembalikan keadaan sesudahnya. */
    fun toggleFollow(
        channelUrl: String,
        name: String,
        avatar: String?
    ): Boolean {
        val database = db() ?: return false
        return try {
            if (isFollowed(channelUrl)) {
                database.delete(
                    "followed_channels", "channel_url = ?",
                    arrayOf(channelUrl)
                )
                false
            } else {
                val values = ContentValues().apply {
                    put("channel_url", channelUrl)
                    put("name", name)
                    put("avatar", avatar)
                    put(
                        "followed_at",
                        System.currentTimeMillis()
                    )
                }
                database.insertWithOnConflict(
                    "followed_channels", null, values,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                true
            }
        } catch (e: Exception) {
            Log.w(TAG, "toggleFollow gagal: ${e.message}")
            isFollowed(channelUrl)
        }
    }

    private fun trimHistory(database: SQLiteDatabase) {
        database.execSQL(
            "DELETE FROM watch_history WHERE video_id NOT IN " +
                "(SELECT video_id FROM watch_history " +
                "ORDER BY last_watched_at DESC LIMIT $MAX_HISTORY)"
        )
    }
}
