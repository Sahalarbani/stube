package com.arbdevai.stube

/**
 * Logika merge sync Firebase (Bagian 2, disiapkan sebelum project
 * Firebase STube ada). Murni tanpa Android/Firebase agar bisa
 * di-unit-test sekarang dan dipakai apa adanya oleh mesin sync
 * nanti: lokal tetap sumber kebenaran, Firebase hanya mengantar
 * baris antar HP secara async.
 *
 * Aturan merge (dua HP menonton offline, lalu sync):
 * - total detik ditonton / play / selesai / skip: ambil TERBESAR
 *   (menjumlahkan akan menghitung dobel tiap sync berulang).
 * - posisi terakhir + metadata: dari baris updated_at TERBARU
 *   (HP yang terakhir dipakai menang untuk "lanjutkan di mana").
 * - last_watched_at: terbesar.
 * - dirty hasil merge: true bila hasil beda dari sisi remote,
 *   artinya masih ada yang harus diunggah.
 */
fun mergeWatch(local: WatchRecord, remote: WatchRecord): WatchRecord {
    require(local.videoId == remote.videoId) {
        "merge video berbeda: ${local.videoId} vs ${remote.videoId}"
    }
    val newer = if (local.updatedAt >= remote.updatedAt) local else remote
    val merged = WatchRecord(
        videoId = local.videoId,
        url = newer.url,
        title = newer.title,
        uploader = newer.uploader,
        thumbnail = newer.thumbnail ?: local.thumbnail ?: remote.thumbnail,
        durationSec = maxOf(local.durationSec, remote.durationSec),
        lastPositionMs = newer.lastPositionMs,
        totalWatchedSec = maxOf(
            local.totalWatchedSec, remote.totalWatchedSec
        ),
        playCount = maxOf(local.playCount, remote.playCount),
        completedCount = maxOf(
            local.completedCount, remote.completedCount
        ),
        skipCount = maxOf(local.skipCount, remote.skipCount),
        lastWatchedAt = maxOf(local.lastWatchedAt, remote.lastWatchedAt),
        updatedAt = maxOf(local.updatedAt, remote.updatedAt),
        dirty = false
    )
    return merged.copy(dirty = merged != remote.copy(dirty = false))
}

fun mergeSearch(local: SearchRecord, remote: SearchRecord): SearchRecord {
    require(local.query == remote.query) {
        "merge pencarian berbeda"
    }
    val merged = SearchRecord(
        query = local.query,
        count = maxOf(local.count, remote.count),
        lastAt = maxOf(local.lastAt, remote.lastAt),
        updatedAt = maxOf(local.updatedAt, remote.updatedAt),
        dirty = false
    )
    return merged.copy(dirty = merged != remote.copy(dirty = false))
}

/**
 * Bentuk payload RTDB per baris (skema di docs/FIREBASE-SYNC.md):
 * users/<uid>/watch/<videoId> dan users/<uid>/search/<queryKey>.
 * Kunci query di-encode karena RTDB melarang . $ # [ ] / di kunci.
 */
fun WatchRecord.toSyncMap(): Map<String, Any?> = mapOf(
    "url" to url,
    "title" to title,
    "uploader" to uploader,
    "thumbnail" to thumbnail,
    "durationSec" to durationSec,
    "lastPositionMs" to lastPositionMs,
    "totalWatchedSec" to totalWatchedSec,
    "playCount" to playCount,
    "completedCount" to completedCount,
    "skipCount" to skipCount,
    "lastWatchedAt" to lastWatchedAt,
    "updatedAt" to updatedAt
)

fun watchFromSyncMap(videoId: String, map: Map<String, Any?>): WatchRecord? {
    fun long(key: String): Long = (map[key] as? Number)?.toLong() ?: 0L
    fun int(key: String): Int = (map[key] as? Number)?.toInt() ?: 0
    val url = map["url"] as? String ?: return null
    val title = map["title"] as? String ?: return null
    return WatchRecord(
        videoId = videoId,
        url = url,
        title = title,
        uploader = map["uploader"] as? String ?: "",
        thumbnail = map["thumbnail"] as? String,
        durationSec = long("durationSec"),
        lastPositionMs = long("lastPositionMs"),
        totalWatchedSec = long("totalWatchedSec"),
        playCount = int("playCount"),
        completedCount = int("completedCount"),
        skipCount = int("skipCount"),
        lastWatchedAt = long("lastWatchedAt"),
        updatedAt = long("updatedAt"),
        dirty = false
    )
}

fun SearchRecord.toSyncMap(): Map<String, Any?> = mapOf(
    "query" to query,
    "count" to count,
    "lastAt" to lastAt,
    "updatedAt" to updatedAt
)

fun searchFromSyncMap(map: Map<String, Any?>): SearchRecord? {
    val query = map["query"] as? String ?: return null
    return SearchRecord(
        query = query,
        count = (map["count"] as? Number)?.toInt() ?: 0,
        lastAt = (map["lastAt"] as? Number)?.toLong() ?: 0L,
        updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: 0L,
        dirty = false
    )
}

/** Kunci RTDB aman untuk query pencarian (base64url tanpa padding). */
fun syncQueryKey(query: String): String =
    java.util.Base64.getUrlEncoder().withoutPadding()
        .encodeToString(query.toByteArray(Charsets.UTF_8))
