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
internal val VideoIdPatterns = listOf(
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
    internal const val DB_NAME = "stube.db"
    internal const val DB_VERSION = 3
    internal const val TAG = "STubeDb"
    internal const val MAX_HISTORY = 500
    internal const val MAX_SEARCHES = 200
    internal const val MAX_IMPRESSIONS = 500
    internal const val MAX_EVENTS = 1000

    @Volatile
    internal var helper: SQLiteOpenHelper? = null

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





    internal fun db(): SQLiteDatabase? = try {
        helper?.writableDatabase
    } catch (e: Exception) {
        Log.w(TAG, "db tidak terbuka: ${e.message}")
        null
    }






















}
