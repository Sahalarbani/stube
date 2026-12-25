package com.arbdevai.stube

import android.content.Context
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Batas waktu pemuatan daftar (hotfix v0.8.1/v0.8.2, bug
 * skeleton abadi 2026-12-23): jaringan merayap tidak pernah
 * memicu readTimeout, jadi tanpa batas total loading tidak
 * pernah selesai. Nilai v0.8.1 (8/10/12 dtk) terbukti TERLALU
 * PENDEK di HP user (WiFi packet loss, indikator 0-6 kB/d;
 * muat lama butuh jauh lebih lama tapi berhasil) sehingga
 * skeleton abadi bertukar error cepat. v0.8.2: batas longgar
 * 25/30/35 dtk + cache tampil segera + hasil parsial + indikator
 * detik berjalan, jadi menunggu tidak terasa mati.
 */
object FeedTimeouts {
    /** Satu sumber extractor (related/search/trending) maksimal. */
    const val SOURCE_MS = 25_000L

    /** Seluruh pemuatan personal maksimal sebelum hasil parsial. */
    const val PERSONAL_TOTAL_MS = 30_000L

    /** Seluruh pemuatan daftar di UI maksimal (skeleton berhenti). */
    const val UI_TOTAL_MS = 35_000L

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
    enough: (List<T>) -> Boolean = { false },
    onProgress: ((List<T>) -> Unit)? = null
): List<T> {
    val deadline = System.currentTimeMillis() + deadlineMs
    var lastReported = -1
    while (true) {
        val done = jobs.filter { it.isCompleted && !it.isCancelled }
            .mapNotNull { runCatching { it.await() }.getOrNull() }
        if (done.isNotEmpty() && done.size != lastReported) {
            lastReported = done.size
            onProgress?.invoke(done)
        }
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
    // Tulis JSON di thread latar berurutan, bukan main
    // thread (freeze UI 2026-12-26). Hasil parse di-cache
    // memori agar load berulang tidak parse ulang.
    private val writer = Executors.newSingleThreadExecutor()
    private val memory = mutableMapOf<String, List<VideoItem>>()
    private const val PREFS = "stube_feed_cache"
    private const val MAX_ITEMS = 40

    fun save(
        context: Context,
        key: String,
        videos: List<VideoItem>,
        maxItems: Int = MAX_ITEMS
    ) {
        if (videos.isEmpty()) return
        synchronized(memory) {
            memory[key] = videos.take(maxItems)
        }
        val appContext = context.applicationContext
        writer.execute { saveNow(appContext, key, videos, maxItems) }
    }

    private fun saveNow(
        context: Context,
        key: String,
        videos: List<VideoItem>,
        maxItems: Int
    ) {
        runCatching {
            val array = JSONArray()
            for (video in videos.take(maxItems)) {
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
                        .put(
                            "uploaderUrl",
                            video.uploaderUrl ?: JSONObject.NULL
                        )
                )
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(key, array.toString())
                // Stempel umur: cache trending antrean hanya dipakai
                // bila umurnya di bawah batas (QueueLimits, 3 jam).
                .putLong(key + "_at", System.currentTimeMillis())
                .apply()
        }
    }

    /** Umur cache dalam ms; null bila belum pernah disimpan. */
    fun ageMs(context: Context, key: String): Long? {
        val at = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(key + "_at", 0L)
        return if (at <= 0L) {
            null
        } else {
            System.currentTimeMillis() - at
        }
    }

    fun load(context: Context, key: String): List<VideoItem> {
        synchronized(memory) { memory[key]?.let { return it } }
        val loaded = loadNow(context, key)
        if (loaded.isNotEmpty()) {
            synchronized(memory) { memory[key] = loaded }
        }
        return loaded
    }

    private fun loadNow(
        context: Context,
        key: String
    ): List<VideoItem> =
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
                            reason = item.nullableString("reason"),
                            uploaderUrl =
                                item.nullableString("uploaderUrl")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

    /**
     * Simpan keadaan varian refresh (Rilis B): pool reserve di
     * kunci "<key>#pool", meta rotasi (refreshCount, umur pool,
     * umur tampil, 10 teratas) di "<key>#variant". Hanya
     * dipanggil sesudah varian SUKSES disusun; kegagalan fetch
     * tidak menimpa cache (cache jujur).
     */
    fun saveVariant(
        context: Context,
        key: String,
        state: FeedVariantState
    ) {
        save(
            context, key + "#pool", state.pool,
            maxItems = FeedVariantLimits.POOL_SIZE
        )
        val appContext = context.applicationContext
        writer.execute { saveVariantNow(appContext, key, state) }
    }

    private fun saveVariantNow(
        context: Context,
        key: String,
        state: FeedVariantState
    ) {
        runCatching {
            val ages = JSONObject()
            for ((id, age) in state.shownAges) ages.put(id, age)
            val shownAt = JSONObject()
            for ((id, at) in state.shownAtMs) shownAt.put(id, at)
            val meta = JSONObject()
                .put("refreshCount", state.refreshCount)
                .put("fetchedAtMs", state.fetchedAtMs)
                .put("needsFetch", state.needsFetch)
                .put("shownAges", ages)
                .put("shownAtMs", shownAt)
                .put(
                    "prevTopIds",
                    JSONArray(state.prevTopIds)
                )
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(key + "#variant", meta.toString())
                .apply()
        }
    }

    /** Keadaan varian tersimpan; null bila belum pernah ada. */
    fun loadVariant(
        context: Context,
        key: String
    ): FeedVariantState? = runCatching {
        val raw = context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key + "#variant", null) ?: return null
        val meta = JSONObject(raw)
        val agesJson = meta.optJSONObject("shownAges")
        val ages = mutableMapOf<String, Int>()
        agesJson?.keys()?.forEach { id ->
            ages[id] = agesJson.optInt(id)
        }
        val shownJson = meta.optJSONObject("shownAtMs")
        val shownAt = mutableMapOf<String, Long>()
        shownJson?.keys()?.forEach { id ->
            shownAt[id] = shownJson.optLong(id)
        }
        val prevJson = meta.optJSONArray("prevTopIds")
        val prevTop = buildList {
            if (prevJson != null) {
                for (i in 0 until prevJson.length()) {
                    add(prevJson.optString(i))
                }
            }
        }.filter { it.isNotBlank() }
        FeedVariantState(
            pool = load(context, key + "#pool"),
            refreshCount = meta.optInt("refreshCount"),
            fetchedAtMs = meta.optLong("fetchedAtMs"),
            shownAges = ages,
            shownAtMs = shownAt,
            prevTopIds = prevTop,
            needsFetch = meta.optBoolean("needsFetch", true)
        )
    }.getOrNull()
}

private fun JSONObject.nullableString(key: String): String? =
    if (isNull(key)) null else optString(key).ifBlank { null }

/**
 * Pull-to-refresh mempertahankan sumber yang sedang tampil:
 * hasil pencarian di-refresh sebagai pencarian yang sama,
 * bukan lompat ke kategori Beranda. Null = refresh kategori.
 */
fun refreshSearchQuery(isSearch: Boolean, query: String): String? =
    query.trim().takeIf { isSearch && it.isNotEmpty() }
