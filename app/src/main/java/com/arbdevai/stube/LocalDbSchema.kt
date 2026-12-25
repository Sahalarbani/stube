package com.arbdevai.stube

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import java.util.Calendar


internal fun LocalDb.createV1Tables(db: SQLiteDatabase) {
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
internal fun LocalDb.migrateToV2(db: SQLiteDatabase) {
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
internal fun LocalDb.migrateToV3(db: SQLiteDatabase) {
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
