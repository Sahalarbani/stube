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

/**
 * Beranda personal dari perilaku lokal (keputusan user 2026-12-23).
 *
 * v0.8.0 sinyal lengkap + anti-bosan. Bukti kegagalan v0.7.x:
 * screenshot user, saran + Berikutnya penuh varian judul sama
 * ("DJ SALAHKAH KITA..." semua). Akar: profil kecil didominasi satu
 * lagu, skor kata judul menjumlah tanpa cap, dedup hanya videoId,
 * tanpa penalti kemiripan/batas channel, autoplay dicatat sama
 * kuat dengan pilihan manual (lingkaran umpan balik).
 *
 * Perbaikan konsep (tanpa Rust: masalahnya data+rumus, bukan
 * compute; menyusun 100 kandidat itu milidetik di Kotlin):
 * - sumber putar berbobot: manual/pencarian penuh, autoplay kecil;
 * - cap bobot per video, per kata, per channel;
 * - dua ingatan: profil jangka panjang + minat sesi ini (kecil);
 * - sinyal negatif: skip persis, impresi tanpa ketuk, tidak tertarik;
 * - penyusunan gaya MMR: penalti kemiripan judul/channel terhadap
 *   yang sudah terpilih, dedup inti judul maks 2 varian, batas
 *   per channel, selingan eksplorasi tiap 4.
 *
 * Bagian skor murni (tanpa Android) agar bisa di-unit-test di JVM.
 */
data class TasteProfile(
    val channelWeights: Map<String, Double>,
    val tokenWeights: Map<String, Double>,
    val watchedIds: Set<String>,
    val topSearches: List<String>,
    val excludedIds: Set<String> = emptySet(),
    val impressionPenalties: Map<String, Double> = emptyMap(),
    val sessionTokenWeights: Map<String, Double> = emptyMap(),
    val sessionChannelWeights: Map<String, Double> = emptyMap()
) {
    val isCold: Boolean get() = channelWeights.isEmpty()
}

private val StopWords = setOf(
    "yang", "dan", "di", "ke", "dari", "untuk", "dengan", "ini",
    "itu", "the", "a", "an", "of", "to", "in", "on", "official",
    "video", "music", "audio", "lyrics", "lirik", "full", "hd",
    "ft", "feat", "cover", "version", "versi", "terbaru",
    "2024", "2025", "2026",
    // Kata genre/format: bukan identitas lagu, jangan jadi selera
    // yang menggelembungkan semua varian DJ/remix/viral.
    "dj", "remix", "viral", "tiktok", "tik", "tok", "sound",
    "fyp", "funkot", "breakbeat", "bootleg", "slow", "bass",
    "jedag", "jedug", "fullbass", "horeg", "terbaru"
)

/** Kata bermakna dari judul/query: huruf kecil, >= 3 huruf, bukan stopword. */
private val TokenSplitRegex = Regex("[^a-z0-9]+")

fun tasteTokens(text: String): List<String> =
    text.lowercase()
        .split(TokenSplitRegex)
        .filter { it.length >= 3 && it !in StopWords }

/** Inti judul untuk dedup varian lagu yang sama. */
fun titleCoreTokens(title: String): Set<String> {
    val tokens = tasteTokens(title).toMutableSet()
    // Varian penulisan terpisah ("SALAH KAH KITA") adalah inti
    // yang sama dengan "SALAHKAH KITA"; gabungkan agar dedup kena.
    if ("salah" in tokens && "kah" in tokens) {
        tokens.remove("salah")
        tokens.remove("kah")
        tokens.add("salahkah")
    }
    return tokens
}

/**
 * Kemiripan inti judul 0..1 (containment: irisan / inti terkecil).
 * "DJ SALAHKAH KITA SOUND VIRAL" vs "DJ FUNKOT SALAHKAH KITA ..."
 * berbagi inti {salahkah, kita} -> kemiripan tinggi.
 */
fun titleSimilarity(a: String, b: String): Double =
    coreSimilarity(titleCoreTokens(a), titleCoreTokens(b))

fun coreSimilarity(coreA: Set<String>, coreB: Set<String>): Double {
    if (coreA.isEmpty() || coreB.isEmpty()) return 0.0
    val shared = coreA.intersect(coreB).size
    return shared.toDouble() / min(coreA.size, coreB.size)
}

/** Faktor sumber: komposisi putaran manual vs autoplay dsb. */
fun sourceFactor(record: WatchRecord): Double {
    val counted = record.manualPlays + record.autoplayPlays +
        record.searchPlays + record.historyPlays + record.webPlays
    if (counted <= 0) {
        return PlaySource.fromKey(record.lastSource).weightFactor
    }
    val weighted = record.manualPlays * PlaySource.MANUAL.weightFactor +
        record.searchPlays * PlaySource.SEARCH.weightFactor +
        record.historyPlays * PlaySource.HISTORY.weightFactor +
        record.webPlays * PlaySource.WEB.weightFactor +
        record.autoplayPlays * PlaySource.AUTOPLAY.weightFactor
    return (weighted / counted).coerceIn(0.1, 1.0)
}

/**
 * Bobot satu tontonan, di-cap agar satu lagu tidak menguasai
 * profil. Skip persis: makin cepat ditinggal makin negatif.
 */
fun watchWeight(record: WatchRecord, nowMs: Long): Double {
    val ageDays = max(0.0, (nowMs - record.lastWatchedAt) / 86_400_000.0)
    val decay = Math.pow(0.5, ageDays / 14.0)
    val completion = if (record.durationSec > 0) {
        (record.totalWatchedSec.toDouble() / record.durationSec)
            .coerceIn(0.0, 2.0)
    } else {
        0.0
    }
    val skipPenalty = when {
        record.skipCount <= 0 -> 0.0
        record.lastSkipSec in 0..4 -> 2.0
        record.lastSkipSec in 5..14 -> 1.2
        record.lastSkipSec in 15..39 -> 0.5
        else -> 1.2
    } * min(record.skipCount, 3)
    val base = 1.0 +
        ln(1.0 + record.totalWatchedSec / 60.0) +
        completion * 1.5 +
        min(record.completedCount, 3) * 1.0 +
        min(record.replayCount, 3) * 1.0 +
        (record.playCount - 1).coerceIn(0, 3) * 0.5 -
        skipPenalty
    // Cap keras per video + faktor sumber (autoplay kecil).
    return max(0.0, base).coerceAtMost(4.0) *
        sourceFactor(record) * decay
}

fun buildTasteProfile(
    history: List<WatchRecord>,
    searches: List<SearchRecord>,
    nowMs: Long,
    impressions: List<ImpressionRecord> = emptyList(),
    notInterested: List<NotInterestedRecord> = emptyList(),
    sessionId: String = "",
    nowHour: Int = -1
): TasteProfile {
    val channels = mutableMapOf<String, Double>()
    val tokens = mutableMapOf<String, Double>()
    val sessionChannels = mutableMapOf<String, Double>()
    val sessionTokens = mutableMapOf<String, Double>()
    for (record in history) {
        val weight = watchWeight(record, nowMs)
        if (weight <= 0.0) continue
        // Jam mirip (±2 jam) sedikit lebih relevan, bukan penentu.
        val hourBoost = if (nowHour >= 0 && record.lastHour >= 0) {
            val diff = abs(nowHour - record.lastHour)
            if (min(diff, 24 - diff) <= 2) 1.15 else 1.0
        } else {
            1.0
        }
        val w = weight * hourBoost
        val channel = record.uploader.trim().lowercase()
        if (channel.isNotBlank()) {
            channels[channel] = (channels[channel] ?: 0.0) + w
        }
        for (token in tasteTokens(record.title).distinct()) {
            tokens[token] = (tokens[token] ?: 0.0) + w * 0.6
        }
        // Minat sesi ini dipisah dan dibatasi kecil: satu lagu
        // barusan tidak boleh menguasai Beranda.
        if (sessionId.isNotBlank() && record.lastSessionId == sessionId) {
            if (channel.isNotBlank()) {
                sessionChannels[channel] =
                    (sessionChannels[channel] ?: 0.0) + w * 0.35
            }
            for (token in tasteTokens(record.title).distinct()) {
                sessionTokens[token] =
                    (sessionTokens[token] ?: 0.0) + w * 0.2
            }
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
    // "Tidak tertarik" eksplisit mengalahkan tebakan: topik turun
    // kuat, channel turun sedang, video itu sendiri dibuang.
    for (feedback in notInterested) {
        for (token in tasteTokens(feedback.title).distinct()) {
            tokens[token] = (tokens[token] ?: 0.0) - 3.0
        }
        val channel = feedback.uploader.trim().lowercase()
        if (channel.isNotBlank()) {
            channels[channel] = (channels[channel] ?: 0.0) - 2.0
        }
    }
    // Impresi tanpa ketuk berulang = bosan. Klik membatalkan.
    val penalties = mutableMapOf<String, Double>()
    for (impression in impressions) {
        val ignored = impression.impressionCount - impression.clickCount * 2
        if (ignored >= 3) {
            penalties[impression.videoId] =
                min(3.0, (ignored - 2) * 0.8)
        }
    }
    return TasteProfile(
        channelWeights = channels.mapValues {
            it.value.coerceIn(-3.0, 4.0)
        },
        tokenWeights = tokens.mapValues {
            it.value.coerceIn(-4.0, 3.0)
        },
        watchedIds = history.map { it.videoId }.toSet(),
        topSearches = sortedSearches.take(3).map { it.query },
        excludedIds = notInterested.map { it.videoId }.toSet(),
        impressionPenalties = penalties,
        sessionTokenWeights = sessionTokens.mapValues {
            it.value.coerceAtMost(1.0)
        },
        sessionChannelWeights = sessionChannels.mapValues {
            it.value.coerceAtMost(1.0)
        }
    )
}

/** Skor kandidat; kontribusi kata/channel di-cap, bukan menjumlah bebas. */
fun candidateScore(video: VideoItem, profile: TasteProfile): Double {
    val channel = video.uploader.trim().lowercase()
    var score = ((profile.channelWeights[channel] ?: 0.0) * 2.0)
        .coerceIn(-6.0, 6.0)
    var tokenScore = 0.0
    for (token in tasteTokens(video.title).distinct()) {
        tokenScore += profile.tokenWeights[token] ?: 0.0
        tokenScore += profile.sessionTokenWeights[token] ?: 0.0
    }
    score += tokenScore.coerceIn(-6.0, 3.5)
    score += ((profile.sessionChannelWeights[channel] ?: 0.0) * 1.0)
        .coerceAtMost(1.0)
    val id = videoIdOf(video.url)
    if (id != null) score -= profile.impressionPenalties[id] ?: 0.0
    if (video.viewCount > 0) score += ln(1.0 + video.viewCount) * 0.05
    if (video.isLive) score -= 1.0
    return score
}

/**
 * Penyusunan anti-bosan gaya MMR: pilih satu per satu, kandidat
 * yang judul/channel-nya mirip dengan yang sudah terpilih kena
 * penalti. Batas keras: maks 2 varian inti judul sama, maks 3
 * per channel; bila semua sisa melanggar, batas dilonggarkan
 * agar daftar tidak kosong.
 */
fun diversify(
    scored: List<Pair<VideoItem, Double>>,
    maxSameCore: Int = 2,
    maxPerChannel: Int = 3
): List<VideoItem> {
    // Token inti + channel dihitung SEKALI per video. Versi lama
    // menghitung ulang Regex.split tiap perbandingan (kuadratik)
    // di main thread saat klik -> ANR 30 dtk (bukti stack user
    // 2026-12-23 16:07, hotfix v0.8.1).
    data class Entry(
        val video: VideoItem,
        val score: Double,
        val core: Set<String>,
        val channel: String
    )
    val remaining = scored.map { (video, score) ->
        Entry(
            video, score, titleCoreTokens(video.title),
            video.uploader.trim().lowercase()
        )
    }.toMutableList()
    val selected = mutableListOf<Entry>()
    while (remaining.isNotEmpty()) {
        var bestIndex = -1
        var bestAdjusted = Double.NEGATIVE_INFINITY
        var fallbackIndex = -1
        var fallbackAdjusted = Double.NEGATIVE_INFINITY
        for ((index, entry) in remaining.withIndex()) {
            var channelCount = 0
            var sameCoreCount = 0
            var maxSimilarity = 0.0
            for (picked in selected) {
                if (entry.channel.isNotBlank() &&
                    picked.channel == entry.channel
                ) {
                    channelCount++
                }
                val similarity = coreSimilarity(entry.core, picked.core)
                if (similarity > maxSimilarity) {
                    maxSimilarity = similarity
                }
                if (similarity >= 0.45) sameCoreCount++
            }
            val adjusted = entry.score -
                maxSimilarity * 6.0 -
                channelCount * 1.5
            if (adjusted > fallbackAdjusted) {
                fallbackAdjusted = adjusted
                fallbackIndex = index
            }
            if (sameCoreCount >= maxSameCore ||
                channelCount >= maxPerChannel
            ) {
                continue
            }
            if (adjusted > bestAdjusted) {
                bestAdjusted = adjusted
                bestIndex = index
            }
        }
        val pick = if (bestIndex >= 0) bestIndex else fallbackIndex
        if (pick < 0) break
        selected.add(remaining.removeAt(pick))
    }
    return selected.map { it.video }
}

/**
 * Urutkan kandidat personal: buang sudah ditonton, tidak-tertarik,
 * duplikat ID; skor lalu susun anti-bosan.
 */
fun rankCandidates(
    candidates: List<VideoItem>,
    profile: TasteProfile,
    reasonFor: (VideoItem) -> String?
): List<VideoItem> {
    val seen = mutableSetOf<String>()
    val scored = candidates
        .filter { video ->
            val id = videoIdOf(video.url)
            id != null && id !in profile.watchedIds &&
                id !in profile.excludedIds && seen.add(id)
        }
        .map { it to candidateScore(it, profile) }
    return diversify(scored).map { video ->
        video.copy(reason = reasonFor(video))
    }
}

/**
 * Berikutnya anti-bosan: antrean bukan daftar mentah judul sama.
 * Urutan asal dipertahankan sebagai skor menurun, lalu MMR.
 */
fun diversifyQueue(videos: List<VideoItem>): List<VideoItem> {
    val seen = mutableSetOf<String>()
    val scored = videos.take(40)
        .filter { video ->
            val id = videoIdOf(video.url)
            id == null || seen.add(id)
        }
        .mapIndexed { index, video ->
            video to (videos.size - index).toDouble()
        }
    return diversify(scored)
}

/** Selingi eksplorasi/trending tiap 4 agar tidak jadi gelembung. */
fun interleaveTrending(
    personal: List<VideoItem>,
    trending: List<VideoItem>,
    profile: TasteProfile,
    every: Int = 4
): List<VideoItem> {
    if (personal.isEmpty()) return trending
    val usedIds = personal.mapNotNull { videoIdOf(it.url) }.toMutableSet()
    val fresh = trending.filter { video ->
        val id = videoIdOf(video.url)
        id != null && id !in profile.watchedIds &&
            id !in profile.excludedIds && usedIds.add(id)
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
