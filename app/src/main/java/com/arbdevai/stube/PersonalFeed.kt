package com.arbdevai.stube

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.math.ln
import kotlin.math.max

/**
 * Beranda personal dari perilaku lokal (keputusan user 2026-12-23:
 * database sendiri mencatat perilaku, Beranda belajar dari yang
 * benar-benar ditonton di STube — bukan trending umum, bukan
 * menunggu akun Google).
 *
 * Alur: profil selera dibangun dari watch_history + search_log
 * (channel affinity, kata judul/pencarian, completion, recency
 * decay). Kandidat diambil dari video terkait (related) 3 tontonan
 * terkuat terakhir + pencarian teratas + trending sebagai selingan.
 * Kandidat yang sudah ditonton disaring, sisanya diurut skor.
 *
 * Bagian skor murni (tanpa Android) agar bisa di-unit-test di JVM;
 * bagian ambil kandidat memakai extractor yang sudah ada.
 */
data class TasteProfile(
    val channelWeights: Map<String, Double>,
    val tokenWeights: Map<String, Double>,
    val watchedIds: Set<String>,
    val topSearches: List<String>
) {
    val isCold: Boolean get() = channelWeights.isEmpty()
}

private val StopWords = setOf(
    "yang", "dan", "di", "ke", "dari", "untuk", "dengan", "ini",
    "itu", "the", "a", "an", "of", "to", "in", "on", "official",
    "video", "music", "audio", "lyrics", "lirik", "full", "hd",
    "ft", "feat", "cover", "version", "terbaru", "2024", "2025",
    "2026"
)

/** Kata bermakna dari judul/query: huruf kecil, >= 3 huruf, bukan stopword. */
fun tasteTokens(text: String): List<String> =
    text.lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 3 && it !in StopWords }

/** Bobot satu tontonan: lama ditonton + selesai - skip cepat, meluruh umur. */
fun watchWeight(record: WatchRecord, nowMs: Long): Double {
    val ageDays = max(0.0, (nowMs - record.lastWatchedAt) / 86_400_000.0)
    // Half-life ~14 hari: selera lama tetap diingat, yang baru menang.
    val decay = Math.pow(0.5, ageDays / 14.0)
    val completion = if (record.durationSec > 0) {
        (record.totalWatchedSec.toDouble() / record.durationSec)
            .coerceIn(0.0, 2.0)
    } else {
        0.0
    }
    val base = 1.0 +
        ln(1.0 + record.totalWatchedSec / 60.0) +
        completion * 1.5 +
        record.completedCount * 1.0 +
        (record.playCount - 1).coerceAtLeast(0) * 0.5 -
        record.skipCount * 1.5
    return max(0.0, base) * decay
}

fun buildTasteProfile(
    history: List<WatchRecord>,
    searches: List<SearchRecord>,
    nowMs: Long
): TasteProfile {
    val channels = mutableMapOf<String, Double>()
    val tokens = mutableMapOf<String, Double>()
    for (record in history) {
        val weight = watchWeight(record, nowMs)
        if (weight <= 0.0) continue
        val channel = record.uploader.trim().lowercase()
        if (channel.isNotBlank()) {
            channels[channel] = (channels[channel] ?: 0.0) + weight
        }
        for (token in tasteTokens(record.title).distinct()) {
            tokens[token] = (tokens[token] ?: 0.0) + weight * 0.6
        }
    }
    val sortedSearches = searches.sortedByDescending {
        val ageDays = max(0.0, (nowMs - it.lastAt) / 86_400_000.0)
        it.count * Math.pow(0.5, ageDays / 14.0)
    }
    for (search in sortedSearches.take(20)) {
        val ageDays = max(0.0, (nowMs - search.lastAt) / 86_400_000.0)
        val weight = search.count * Math.pow(0.5, ageDays / 14.0)
        for (token in tasteTokens(search.query).distinct()) {
            tokens[token] = (tokens[token] ?: 0.0) + weight * 0.8
        }
    }
    return TasteProfile(
        channelWeights = channels,
        tokenWeights = tokens,
        watchedIds = history.map { it.videoId }.toSet(),
        topSearches = sortedSearches.take(3).map { it.query }
    )
}

/** Skor satu kandidat terhadap profil; makin besar makin cocok. */
fun candidateScore(video: VideoItem, profile: TasteProfile): Double {
    var score = 0.0
    val channel = video.uploader.trim().lowercase()
    score += (profile.channelWeights[channel] ?: 0.0) * 3.0
    for (token in tasteTokens(video.title).distinct()) {
        score += profile.tokenWeights[token] ?: 0.0
    }
    // Sedikit dorongan popularitas agar seri tidak acak total.
    if (video.viewCount > 0) score += ln(1.0 + video.viewCount) * 0.05
    if (video.isLive) score -= 1.0
    return score
}

/**
 * Urutkan kandidat: buang yang sudah ditonton + duplikat, skor
 * tertinggi dulu. [reasonFor] memberi alasan jujur per video
 * ("Sering kamu tonton: X" / "Mirip pencarianmu" / null).
 */
fun rankCandidates(
    candidates: List<VideoItem>,
    profile: TasteProfile,
    reasonFor: (VideoItem) -> String?
): List<VideoItem> {
    val seen = mutableSetOf<String>()
    return candidates
        .filter { video ->
            val id = videoIdOf(video.url)
            id != null && id !in profile.watchedIds && seen.add(id)
        }
        .map { it to candidateScore(it, profile) }
        .sortedByDescending { it.second }
        .map { (video, _) -> video.copy(reason = reasonFor(video)) }
}

/**
 * Selingi daftar personal dengan trending (tiap posisi ke-6) agar
 * Beranda tidak jadi gelembung sempit dan tetap ada yang baru.
 * Trending yang sudah ditonton/duplikat tetap disaring.
 */
fun interleaveTrending(
    personal: List<VideoItem>,
    trending: List<VideoItem>,
    profile: TasteProfile,
    every: Int = 6
): List<VideoItem> {
    if (personal.isEmpty()) return trending
    val usedIds = personal.mapNotNull { videoIdOf(it.url) }.toMutableSet()
    val fresh = trending.filter { video ->
        val id = videoIdOf(video.url)
        id != null && id !in profile.watchedIds && usedIds.add(id)
    }.map { it.copy(reason = "Sedang ramai") }
    if (fresh.isEmpty()) return personal
    val result = mutableListOf<VideoItem>()
    var trendingIndex = 0
    personal.forEachIndexed { index, video ->
        result.add(video)
        if ((index + 1) % every == 0 && trendingIndex < fresh.size) {
            result.add(fresh[trendingIndex++])
        }
    }
    return result
}

object PersonalFeedRepo {
    private const val TAG = "STubeFeed"

    /**
     * Susun Beranda personal. Cold start (belum ada tontonan):
     * pencarian teratas bila ada, dicampur trending; benar-benar
     * kosong = trending apa adanya (jujur, belum kenal user).
     * Kegagalan satu sumber tidak menjatuhkan sumber lain; hanya
     * bila semua gagal exception dilempar ke UI.
     */
    suspend fun load(): List<VideoItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val history = LocalDb.history(200)
        val searches = LocalDb.searches(50)
        val profile = buildTasteProfile(history, searches, now)

        if (profile.isCold && profile.topSearches.isEmpty()) {
            return@withContext ExtractorRepo.trending()
        }

        // Benih related: 3 tontonan berbobot tertinggi yang cukup
        // lama ditonton (bukan skip), agar related-nya relevan.
        val seeds = history
            .filter { it.totalWatchedSec >= 30 }
            .sortedByDescending { watchWeight(it, now) }
            .take(3)

        coroutineScope {
            val relatedJobs = seeds.map { seed ->
                async {
                    try {
                        seed to ExtractorRepo.related(seed.url)
                    } catch (e: Exception) {
                        Log.w(TAG, "related gagal: ${e.message}")
                        seed to emptyList()
                    }
                }
            }
            val searchJobs = profile.topSearches.take(2).map { query ->
                async {
                    try {
                        query to ExtractorRepo.search(query)
                    } catch (e: Exception) {
                        Log.w(TAG, "search benih gagal: ${e.message}")
                        query to emptyList()
                    }
                }
            }
            val trendingJob = async {
                try {
                    ExtractorRepo.trending()
                } catch (e: Exception) {
                    Log.w(TAG, "trending gagal: ${e.message}")
                    emptyList()
                }
            }

            val seedChannelByVideoId = mutableMapOf<String, String>()
            val candidates = mutableListOf<VideoItem>()
            for ((seed, related) in relatedJobs.map { it.await() }) {
                for (video in related) {
                    videoIdOf(video.url)?.let { id ->
                        if (id !in seedChannelByVideoId) {
                            seedChannelByVideoId[id] = seed.uploader
                        }
                    }
                    candidates.add(video)
                }
            }
            val searchVideoIds = mutableSetOf<String>()
            for ((_, results) in searchJobs.map { it.await() }) {
                for (video in results) {
                    videoIdOf(video.url)?.let { searchVideoIds.add(it) }
                    candidates.add(video)
                }
            }
            val trending = trendingJob.await()

            if (candidates.isEmpty() && trending.isEmpty()) {
                throw IllegalStateException(
                    "Tidak ada video yang bisa dimuat"
                )
            }

            val ranked = rankCandidates(candidates, profile) { video ->
                val id = videoIdOf(video.url)
                val channelWeight = profile.channelWeights[
                    video.uploader.trim().lowercase()
                ] ?: 0.0
                when {
                    channelWeight >= 2.0 && video.uploader.isNotBlank() ->
                        "Sering kamu tonton: ${video.uploader}"
                    id != null && id in searchVideoIds ->
                        "Mirip pencarianmu"
                    id != null && seedChannelByVideoId[id] != null ->
                        "Karena kamu nonton ${seedChannelByVideoId[id]}"
                    else -> null
                }
            }
            interleaveTrending(ranked, trending, profile)
        }
    }
}
