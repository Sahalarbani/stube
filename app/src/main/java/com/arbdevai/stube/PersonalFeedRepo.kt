package com.arbdevai.stube

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min



object PersonalFeedRepo {
    private const val TAG = "STubeFeed"

    /**
     * Muat pool kandidat personal (tampil + reserve, cap di
     * FeedVariant). [refreshCount] memutar benih: 2 jangkar
     * tetap (tontonan kuat teratas) + 2 rotasi dari benih
     * beragam berikutnya, agar refresh yang fetch ulang tidak
     * selalu menarik related dari video yang sama persis.
     * Impresi TIDAK dicatat di sini lagi: yang dicatat hanya
     * yang benar-benar tampil (MainActivity sesudah varian),
     * reserve yang belum tampil bukan impresi.
     */
    suspend fun load(
        sessionId: String = "",
        refreshCount: Int = 0,
        onPartial: ((List<VideoItem>) -> Unit)? = null
    ): List<VideoItem> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val history = LocalDb.history(200)
            val searches = LocalDb.searches(50)
            val profile = buildTasteProfile(
                history = history,
                searches = searches,
                nowMs = now,
                impressions = LocalDb.impressions(),
                notInterested = LocalDb.notInterested(),
                sessionId = sessionId,
                nowHour = java.util.Calendar.getInstance()
                    .get(java.util.Calendar.HOUR_OF_DAY)
            )

            if (profile.isCold && profile.topSearches.isEmpty()) {
                return@withContext withTimeoutOrNull(
                    FeedTimeouts.SOURCE_MS
                ) { ExtractorRepo.trending() }
                    ?: throw IllegalStateException(
                        "Jaringan lambat, trending tidak termuat"
                    )
            }

            // Benih beragam: tontonan kuat dari inti judul/channel
            // yang berbeda-beda, bukan 3 varian lagu yang sama.
            // Kumpulkan sampai 8: 2 jangkar tetap + 2 rotasi
            // bergeser tiap refresh (Rilis B).
            val seedCandidates = mutableListOf<WatchRecord>()
            for (record in history
                .filter { it.totalWatchedSec >= 30 }
                .sortedByDescending { watchWeight(it, now) }) {
                val duplicate = seedCandidates.any { seed ->
                    titleSimilarity(record.title, seed.title) >= 0.45 ||
                        (record.uploader.isNotBlank() &&
                            record.uploader.equals(
                                seed.uploader, ignoreCase = true
                            ))
                }
                if (!duplicate) seedCandidates.add(record)
                if (seedCandidates.size >= 8) break
            }
            val seeds = rotateSeeds(seedCandidates, refreshCount)
            val favoriteChannel = profile.channelWeights
                .filter { it.value > 0 }
                .maxByOrNull { it.value }?.key

            // Scope lepas: membatalkan coroutine tidak menghentikan
            // panggilan jaringan yang memblokir; scope terstruktur
            // akan menunggu anak selesai dan skeleton tetap abadi.
            // Thread sisa mati sendiri oleh callTimeout OkHttp.
            val sourceScope = CoroutineScope(
                Dispatchers.IO + SupervisorJob()
            )
            val loadStartedAt = System.currentTimeMillis()
            fun remainingMs(): Long = (
                FeedTimeouts.PERSONAL_TOTAL_MS -
                    (System.currentTimeMillis() - loadStartedAt)
                ).coerceAtLeast(0L)
            run {
                val relatedJobs = seeds.map { seed ->
                    sourceScope.async {
                        try {
                            seed to (withTimeoutOrNull(FeedTimeouts.SOURCE_MS) {
                                ExtractorRepo.related(seed.url)
                            } ?: emptyList())
                        } catch (e: Exception) {
                            Log.w(TAG, "related gagal: ${e.message}")
                            seed to emptyList()
                        }
                    }
                }
                // Query benih ikut rotasi: pencarian teratas
                // jangkar, satu lagi bergeser antar pencarian
                // berikutnya + channel favorit.
                val rotatingQueries = (
                    profile.topSearches.drop(1) +
                        listOfNotNull(favoriteChannel)
                    ).distinct()
                val searchQueries = (
                    profile.topSearches.take(1) +
                        rotateWindow(rotatingQueries, refreshCount, 1) +
                        listOfNotNull(favoriteChannel)
                    ).distinct().take(3)
                val searchJobs = searchQueries.map { query ->
                    sourceScope.async {
                        try {
                            query to (withTimeoutOrNull(FeedTimeouts.SOURCE_MS) {
                                ExtractorRepo.search(query)
                            } ?: emptyList())
                        } catch (e: Exception) {
                            Log.w(TAG, "search benih gagal: ${e.message}")
                            query to emptyList()
                        }
                    }
                }
                val trendingJob = sourceScope.async {
                    try {
                        withTimeoutOrNull(FeedTimeouts.SOURCE_MS) {
                            ExtractorRepo.trending()
                        } ?: emptyList()
                    } catch (e: Exception) {
                        Log.w(TAG, "trending gagal: ${e.message}")
                        emptyList()
                    }
                }

                // Hasil parsial: jangan tunggu sumber paling lambat.
                // Cukup kandidat terkumpul atau batas total lewat,
                // sisanya dibuang (hotfix skeleton abadi v0.8.1).
                val relatedResults = collectPartial(
                    relatedJobs, remainingMs(),
                    enough = { done ->
                        done.sumOf { it.second.size } >=
                            FeedTimeouts.ENOUGH_CANDIDATES
                    },
                    onProgress = { done ->
                        // Sumber pertama selesai langsung tampil;
                        // sisanya menyusul memperbarui daftar.
                        val partial = done.flatMap { it.second }
                        if (partial.isNotEmpty()) {
                            val rankedPartial = rankCandidates(
                                partial, profile
                            ) { null }
                            if (rankedPartial.isNotEmpty()) {
                                onPartial?.invoke(rankedPartial)
                            }
                        }
                    }
                )
                val searchResults = collectPartial(
                    searchJobs, remainingMs()
                )
                val seedChannelByVideoId = mutableMapOf<String, String>()
                val candidates = mutableListOf<VideoItem>()
                for ((seed, related) in relatedResults) {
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
                for ((_, results) in searchResults) {
                    for (video in results) {
                        videoIdOf(video.url)?.let { searchVideoIds.add(it) }
                        candidates.add(video)
                    }
                }
                val trending = collectPartial(
                    listOf(trendingJob), remainingMs()
                ).firstOrNull() ?: emptyList()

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
                        channelWeight >= 2.0 &&
                            video.uploader.isNotBlank() ->
                            "Sering kamu tonton: ${video.uploader}"
                        id != null && id in searchVideoIds ->
                            "Mirip pencarianmu"
                        id != null && seedChannelByVideoId[id] != null ->
                            "Karena kamu nonton ${seedChannelByVideoId[id]}"
                        else -> null
                    }
                }
                // Pool tampil+reserve; pemotongan tampilan dan
                // pencatatan impresi urusan varian di UI.
                interleaveTrending(ranked, trending, profile)
                    .take(FeedVariantLimits.POOL_SIZE)
            }
        }
}

/**
 * Jendela rotasi deterministik: [count] item mulai dari
 * offset refreshCount*count, membungkus ujung daftar.
 * Daftar kosong / count<=0 = kosong.
 */
fun <T> rotateWindow(
    items: List<T>,
    refreshCount: Int,
    count: Int
): List<T> {
    if (items.isEmpty() || count <= 0) return emptyList()
    val take = minOf(count, items.size)
    val start = ((refreshCount.coerceAtLeast(0) * count) %
        items.size + items.size) % items.size
    return List(take) { items[(start + it) % items.size] }
}

/**
 * Benih related: 2 jangkar tetap teratas + 2 rotasi dari
 * sisanya. Kandidat <=4 = semua dipakai apa adanya.
 */
fun <T> rotateSeeds(candidates: List<T>, refreshCount: Int): List<T> {
    if (candidates.size <= 4) return candidates
    return candidates.take(2) +
        rotateWindow(candidates.drop(2), refreshCount, 2)
}
