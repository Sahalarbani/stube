package com.arbdevai.stube

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import java.util.Calendar


internal fun LocalDb.cursorToRecord(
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

internal fun LocalDb.readRecord(db: SQLiteDatabase, videoId: String): WatchRecord? {
    db.query(
        "watch_history", null, "video_id = ?",
        arrayOf(videoId), null, null, null
    ).use { cursor ->
        if (!cursor.moveToFirst()) return null
        return cursorToRecord(cursor)
    }
}

internal fun LocalDb.writeRecord(db: SQLiteDatabase, record: WatchRecord) {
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
internal fun LocalDb.resumePositionMs(url: String, isLive: Boolean): Long {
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
internal fun LocalDb.recordPlayStart(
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
internal fun LocalDb.recordProgress(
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
internal fun LocalDb.recordCompleted(url: String) {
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
internal fun LocalDb.recordSkip(url: String, watchedSec: Long) {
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
internal fun LocalDb.recordPlayEvent(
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
