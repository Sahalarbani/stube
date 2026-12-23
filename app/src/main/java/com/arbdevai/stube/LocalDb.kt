package com.arbdevai.stube

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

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
    val dirty: Boolean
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

/** ID video dari URL watch/shorts/live/youtu.be; null bila tidak dikenal. */
fun videoIdOf(url: String): String? {
    val patterns = listOf(
        Regex("[?&]v=([A-Za-z0-9_-]{6,})"),
        Regex("/(?:shorts|live|embed)/([A-Za-z0-9_-]{6,})"),
        Regex("youtu\\.be/([A-Za-z0-9_-]{6,})")
    )
    for (pattern in patterns) {
        pattern.find(url)?.let { return it.groupValues[1] }
    }
    return null
}

object LocalDb {
    private const val DB_NAME = "stube.db"
    private const val DB_VERSION = 1
    private const val TAG = "STubeDb"
    private const val MAX_HISTORY = 500
    private const val MAX_SEARCHES = 200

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
                            db.execSQL(
                                """
                                CREATE TABLE watch_history (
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
                                "CREATE INDEX idx_watch_last " +
                                    "ON watch_history(last_watched_at DESC)"
                            )
                            db.execSQL(
                                """
                                CREATE TABLE search_log (
                                    query TEXT PRIMARY KEY,
                                    count INTEGER NOT NULL DEFAULT 0,
                                    last_at INTEGER NOT NULL DEFAULT 0,
                                    updated_at INTEGER NOT NULL DEFAULT 0,
                                    dirty INTEGER NOT NULL DEFAULT 1
                                )
                                """.trimIndent()
                            )
                        }

                        override fun onUpgrade(
                            db: SQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int
                        ) {
                            // Belum ada migrasi; versi naik harus
                            // menambah migrasi nyata di sini, bukan
                            // drop tabel (history user bukan sampah).
                        }
                    }
                }
            }
        }
    }

    private fun db(): SQLiteDatabase? = try {
        helper?.writableDatabase
    } catch (e: Exception) {
        Log.w(TAG, "db tidak terbuka: ${e.message}")
        null
    }

    private fun readRecord(db: SQLiteDatabase, videoId: String): WatchRecord? {
        db.query(
            "watch_history", null, "video_id = ?",
            arrayOf(videoId), null, null, null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return WatchRecord(
                videoId = cursor.getString(0),
                url = cursor.getString(1),
                title = cursor.getString(2),
                uploader = cursor.getString(3),
                thumbnail = cursor.getString(4),
                durationSec = cursor.getLong(5),
                lastPositionMs = cursor.getLong(6),
                totalWatchedSec = cursor.getLong(7),
                playCount = cursor.getInt(8),
                completedCount = cursor.getInt(9),
                skipCount = cursor.getInt(10),
                lastWatchedAt = cursor.getLong(11),
                updatedAt = cursor.getLong(12),
                dirty = cursor.getInt(13) != 0
            )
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
        }
        db.insertWithOnConflict(
            "watch_history", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    /**
     * Video mulai diputar: catat metadata + play_count naik.
     * Posisi terakhir lama dipertahankan (untuk resume), kecuali
     * video sebelumnya sudah selesai -> mulai dari awal lagi.
     * Mengembalikan posisi resume (ms) yang layak dipakai, 0 bila
     * mulai dari awal.
     */
    fun recordPlayStart(video: ResolvedVideo): Long {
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
                    dirty = true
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

    /** Ditinggal sangat cepat (< 15 detik ditonton): sinyal negatif. */
    fun recordQuickSkip(url: String) {
        val videoId = videoIdOf(url) ?: return
        val database = db() ?: return
        try {
            val old = readRecord(database, videoId) ?: return
            val now = System.currentTimeMillis()
            writeRecord(
                database,
                old.copy(
                    skipCount = old.skipCount + 1,
                    updatedAt = now,
                    dirty = true
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "recordQuickSkip gagal: ${e.message}")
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
                    result.add(
                        WatchRecord(
                            videoId = cursor.getString(0),
                            url = cursor.getString(1),
                            title = cursor.getString(2),
                            uploader = cursor.getString(3),
                            thumbnail = cursor.getString(4),
                            durationSec = cursor.getLong(5),
                            lastPositionMs = cursor.getLong(6),
                            totalWatchedSec = cursor.getLong(7),
                            playCount = cursor.getInt(8),
                            completedCount = cursor.getInt(9),
                            skipCount = cursor.getInt(10),
                            lastWatchedAt = cursor.getLong(11),
                            updatedAt = cursor.getLong(12),
                            dirty = cursor.getInt(13) != 0
                        )
                    )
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
        } catch (e: Exception) {
            Log.w(TAG, "clearHistory gagal: ${e.message}")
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
