package com.arbdevai.stube

import android.content.Context
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * Batas waktu pemuatan daftar (hotfix v0.8.1, bug skeleton abadi
 * 2026-12-23): jaringan merayap tidak pernah memicu readTimeout,
 * jadi tanpa batas total loading tidak pernah selesai.
 */
object FeedTimeouts {
    /** Satu sumber extractor (related/search/trending) maksimal. */
    const val SOURCE_MS = 8_000L

    /** Seluruh pemuatan personal maksimal sebelum hasil parsial. */
    const val PERSONAL_TOTAL_MS = 10_000L

    /** Seluruh pemuatan daftar di UI maksimal (skeleton berhenti). */
    const val UI_TOTAL_MS = 12_000L

    /** Kandidat sebanyak ini sudah cukup, tidak tunggu sisanya. */
    const val ENOUGH_CANDIDATES = 24
}

/**
 * Kumpulkan hasil job yang selesai sebelum [deadlineMs]; job yang
 * masih jalan dibatalkan dan dibuang. Berhenti lebih awal bila
 * [enough] terpenuhi agar sumber paling lambat tidak menahan UI.
 */
suspend fun <T> collectPartial(
    jobs: List<Deferred<T>>,
    deadlineMs: Long,
    enough: (List<T>) -> Boolean = { false }
): List<T> {
    val deadline = System.currentTimeMillis() + deadlineMs
    while (true) {
        val done = jobs.filter { it.isCompleted && !it.isCancelled }
            .mapNotNull { runCatching { it.await() }.getOrNull() }
        if (done.size == jobs.size || enough(done) ||
            System.currentTimeMillis() >= deadline
        ) {
            jobs.forEach { if (!it.isCompleted) it.cancel() }
            return done
        }
        delay(50)
    }
}

/**
 * Cache daftar terakhir yang berhasil per kunci (personal/
 * trending/kategori/pencarian), agar jaringan lambat/gagal
 * menampilkan daftar lama berpenanda jujur, bukan skeleton abadi.
 */
object FeedCache {
    private const val PREFS = "stube_feed_cache"
    private const val MAX_ITEMS = 40

    fun save(context: Context, key: String, videos: List<VideoItem>) {
        if (videos.isEmpty()) return
        runCatching {
            val array = JSONArray()
            for (video in videos.take(MAX_ITEMS)) {
                array.put(
                    JSONObject()
                        .put("url", video.url)
                        .put("title", video.title)
                        .put("uploader", video.uploader)
                        .put("durationSec", video.durationSec)
                        .put("viewCount", video.viewCount)
                        .put("thumbnail", video.thumbnail ?: JSONObject.NULL)
                        .put("isLive", video.isLive)
                        .put(
                            "uploaderAvatar",
                            video.uploaderAvatar ?: JSONObject.NULL
                        )
                        .put("reason", video.reason ?: JSONObject.NULL)
                )
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(key, array.toString()).apply()
        }
    }

    fun load(context: Context, key: String): List<VideoItem> =
        runCatching {
            val raw = context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(key, null) ?: return emptyList()
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    add(
                        VideoItem(
                            url = item.getString("url"),
                            title = item.optString("title"),
                            uploader = item.optString("uploader"),
                            durationSec = item.optLong("durationSec"),
                            viewCount = item.optLong("viewCount"),
                            thumbnail = item.nullableString("thumbnail"),
                            isLive = item.optBoolean("isLive"),
                            uploaderAvatar =
                                item.nullableString("uploaderAvatar"),
                            reason = item.nullableString("reason")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
}

private fun JSONObject.nullableString(key: String): String? =
    if (isNull(key)) null else optString(key).ifBlank { null }
