package com.arbdevai.stube

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import java.util.Calendar


/**
 * Impresi Beranda personal: kartu yang ditampilkan tapi tidak
 * diketuk berulang = sinyal bosan. Dicatat sekali per muat
 * daftar (bukan per frame), maks 30 kartu, di-prune berkala.
 */
internal fun LocalDb.recordImpressions(videos: List<VideoItem>) {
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

internal fun LocalDb.recordImpressionClick(url: String) {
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

internal fun LocalDb.impressions(): List<ImpressionRecord> {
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
internal fun LocalDb.recordNotInterested(video: VideoItem) {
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

internal fun LocalDb.notInterested(): List<NotInterestedRecord> {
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

internal fun LocalDb.recordSearch(rawQuery: String) {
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
internal fun LocalDb.history(limit: Int = 100): List<WatchRecord> {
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

internal fun LocalDb.searches(limit: Int = 50): List<SearchRecord> {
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

internal fun LocalDb.deleteHistoryItem(videoId: String) {
    val database = db() ?: return
    try {
        database.delete(
            "watch_history", "video_id = ?", arrayOf(videoId)
        )
    } catch (e: Exception) {
        Log.w(TAG, "deleteHistoryItem gagal: ${e.message}")
    }
}

internal fun LocalDb.clearHistory() {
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
internal fun LocalDb.isFollowed(channelUrl: String): Boolean {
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
internal fun LocalDb.toggleFollow(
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

internal fun LocalDb.trimHistory(database: SQLiteDatabase) {
    database.execSQL(
        "DELETE FROM watch_history WHERE video_id NOT IN " +
            "(SELECT video_id FROM watch_history " +
            "ORDER BY last_watched_at DESC LIMIT $MAX_HISTORY)"
    )
}
