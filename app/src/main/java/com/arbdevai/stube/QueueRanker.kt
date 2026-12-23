package com.arbdevai.stube

import kotlin.math.ln
import kotlin.math.min

/**
 * Ranker antrean "Berikutnya" campuran (v0.9.0, rancangan
 * user+Pablo+roxmax). MURNI: tanpa Android, tanpa player, tanpa
 * jaringan. Masuk kolam kandidat + konteks sesi, keluar urutan
 * tampil + reserve. Adapter ke player ada di MainActivity dan
 * sengaja tipis, supaya ranker ini bisa di-unit-test di JVM dan
 * tidak perlu ditulis ulang saat media service berubah.
 *
 * Satu kolam kandidat dinilai SATU ranker (bukan selang-seling
 * mekanis): related video sekarang + personal Untukmu (DB lokal)
 * + trending (cache). Kedekatan dengan video sekarang bobot
 * terbesar, kecocokan selera personal berikutnya, bonus trending
 * kecil. Chip Nyambung/Campuran/Untukmu mengubah bobotnya.
 *
 * Aturan keras daftar tampil:
 * - varian lagu yang sedang diputar: tidak di 5 posisi pertama,
 *   maks 1 di seluruh antrean;
 * - maks 2 per channel, maks 2 per artis, maks 2 per topik
 *   (inti judul mirip);
 * - sudah ditonton dan "Tidak tertarik" dibuang. Tidak tertarik
 *   TIDAK PERNAH dilonggarkan, termasuk di reserve dan saat
 *   pelonggaran bertingkat.
 *
 * Antrean tampil pendek dan bersih; reserve tersembunyi untuk
 * autoplay. Pelonggaran bertingkat HANYA mengisi reserve saat
 * terdesak, berurutan: (1) batas channel, (2) batas artis/topik,
 * (3) varian lagu. Daftar tampil tidak pernah diam-diam diisi
 * hasil pelonggaran.
 */
enum class QueueMode(
    val key: String,
    val label: String,
    val weights: QueueWeights
) {
    // Nyambung paling ketat genre, Campuran genre-nyambung tetap
    // dominan, Untukmu personal boleh lebih besar tapi ketidak-
    // cocokan genre tetap dihukum agar tidak absurd (koreksi HP
    // user 2026-12-23 17:02: pop punk -> antrean DJ funkot).
    CONNECTED(
        "nyambung", "Nyambung",
        QueueWeights(
            related = 6.0, closeness = 5.0, personal = 1.5,
            trending = 0.3, genreMismatch = 14.0,
            personalOnlyGate = 7.0
        )
    ),
    MIXED(
        "campuran", "Campuran",
        QueueWeights(
            related = 5.0, closeness = 4.0, personal = 3.5,
            trending = 0.8, genreMismatch = 9.0,
            personalOnlyGate = 4.0
        )
    ),
    FOR_YOU(
        "untukmu", "Untukmu",
        QueueWeights(
            related = 2.0, closeness = 1.5, personal = 6.0,
            trending = 0.8, genreMismatch = 4.5,
            personalOnlyGate = 1.0
        )
    );

    companion object {
        fun fromKey(key: String?): QueueMode =
            entries.firstOrNull { it.key == key } ?: MIXED
    }
}

data class QueueWeights(
    val related: Double,
    val closeness: Double,
    val personal: Double,
    val trending: Double,
    /** Hukuman kandidat berpenanda genre kuat yang tidak cocok konteks. */
    val genreMismatch: Double,
    /** Gerbang kandidat personal-saja tanpa bukti related/daftar. */
    val personalOnlyGate: Double
)

object QueueLimits {
    /** Antrean tampil: pendek, bersih, yang dilihat user. */
    const val DISPLAY_SIZE = 12

    /** Reserve tersembunyi sesudah daftar tampil, untuk autoplay. */
    const val RESERVE_SIZE = 20

    /** Posisi teratas yang dibekukan begitu tampil (rerank ekor saja). */
    const val FROZEN_TOP = 2

    const val MAX_PER_CHANNEL = 2
    const val MAX_PER_ARTIST = 2
    const val MAX_PER_TOPIC = 2

    /** Varian lagu sekarang hanya boleh di indeks >= 5 (posisi ke-6). */
    const val VARIANT_MIN_INDEX = 5
    const val MAX_VARIANT = 1

    /**
     * Reserve ketat sebanyak ini sudah cukup untuk autoplay
     * (antrean dibangun ulang tiap video); pelonggaran hanya
     * bila reserve di bawah ini = benar-benar terdesak, bukan
     * sekadar belum penuh 20.
     */
    const val MIN_RESERVE_BEFORE_RELAX = 3

    /** Umur maks cache trending untuk antrean: 3 jam. */
    const val TRENDING_CACHE_MAX_AGE_MS = 3L * 60 * 60 * 1000
}

/**
 * Satu kandidat di kolam bersama. Rank = posisi di sumbernya
 * (0 = teratas), -1 = tidak datang dari sumber itu. Satu video
 * bisa datang dari beberapa sumber sekaligus; buktinya menumpuk
 * di skor, bukan diduplikat di daftar.
 */
data class QueueCandidate(
    val video: VideoItem,
    val relatedRank: Int = -1,
    val personalRank: Int = -1,
    val trendingRank: Int = -1,
    val listRank: Int = -1
)

/**
 * Gabungkan sumber-sumber jadi satu kolam, dedup per video ID
 * (URL bila ID tidak dikenal). Metadata terkaya menang (judul/
 * thumbnail tidak kosong), rank terbaik per sumber dipertahankan.
 */
fun buildCandidatePool(
    related: List<VideoItem> = emptyList(),
    personal: List<VideoItem> = emptyList(),
    trending: List<VideoItem> = emptyList(),
    list: List<VideoItem> = emptyList()
): List<QueueCandidate> {
    val byKey = linkedMapOf<String, QueueCandidate>()
    fun add(videos: List<VideoItem>, assign: (QueueCandidate, Int) -> QueueCandidate) {
        videos.forEachIndexed { index, video ->
            val key = videoIdOf(video.url) ?: video.url
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = assign(QueueCandidate(video), index)
            } else {
                val richer = when {
                    existing.video.title.isBlank() &&
                        video.title.isNotBlank() -> video
                    existing.video.thumbnail == null &&
                        video.thumbnail != null -> video
                    else -> existing.video
                }
                byKey[key] = assign(existing.copy(video = richer), index)
            }
        }
    }
    fun bestRank(old: Int, index: Int): Int =
        if (old < 0) index else min(old, index)
    add(related) { c, i -> c.copy(relatedRank = bestRank(c.relatedRank, i)) }
    add(personal) { c, i -> c.copy(personalRank = bestRank(c.personalRank, i)) }
    add(trending) { c, i -> c.copy(trendingRank = bestRank(c.trendingRank, i)) }
    add(list) { c, i -> c.copy(listRank = bestRank(c.listRank, i)) }
    return byKey.values.toList()
}

/**
 * Sinyal sesi ini saja (di memori, TIDAK ditulis ke DB jangka
 * panjang): skip < 15 detik = negatif kuat untuk cluster/channel
 * sesi ini; tonton > 80% = positif. Profil permanen tetap urusan
 * buildTasteProfile dari riwayat, tidak dicemari sinyal sesi.
 */
data class SessionSignals(
    val skippedCores: List<Set<String>> = emptyList(),
    val skippedChannels: Set<String> = emptySet(),
    val completedCores: List<Set<String>> = emptyList(),
    val completedChannels: Set<String> = emptySet()
) {
    fun recordSkip(video: VideoItem, watchedSec: Long): SessionSignals {
        if (watchedSec !in 1..14) return this
        val channel = video.uploader.trim().lowercase()
        return copy(
            skippedCores = (skippedCores +
                listOf(titleCoreTokens(video.title))).takeLast(20),
            skippedChannels = if (channel.isBlank()) {
                skippedChannels
            } else {
                skippedChannels + channel
            }
        )
    }

    fun recordCompletion(
        video: VideoItem,
        watchedFraction: Double
    ): SessionSignals {
        if (watchedFraction <= 0.8) return this
        val channel = video.uploader.trim().lowercase()
        return copy(
            completedCores = (completedCores +
                listOf(titleCoreTokens(video.title))).takeLast(20),
            completedChannels = if (channel.isBlank()) {
                completedChannels
            } else {
                completedChannels + channel
            }
        )
    }
}

data class QueueContext(
    val current: VideoItem,
    val profile: TasteProfile,
    val mode: QueueMode = QueueMode.MIXED,
    val session: SessionSignals = SessionSignals(),
    /** 1-2 teratas yang sudah tampil: dibekukan, rerank ekor saja. */
    val frozenTop: List<VideoItem> = emptyList(),
    /**
     * Antrean manual/playlist pilihan user: TIDAK di-rerank.
     * Urutan apa adanya; hanya video sekarang, duplikat, dan
     * "Tidak tertarik" yang dibuang.
     */
    val manualOrder: List<VideoItem>? = null
)

data class QueueResult(
    val display: List<VideoItem>,
    val reserve: List<VideoItem>,
    /** Tingkat pelonggaran tertinggi yang benar-benar dipakai reserve. */
    val reserveRelaxation: Int = 0
) {
    /** Urutan putar autoplay: tampil dulu, reserve sesudahnya. */
    val playbackOrder: List<VideoItem> get() = display + reserve

    /** Berikutnya untuk autoplay; reserve dipakai saat tampil habis. */
    fun nextUp(): VideoItem? = display.firstOrNull() ?: reserve.firstOrNull()
}

private val PartNumberRegex = Regex(
    """(?i)\b(?:part|bagian|episode|ep|vol|volume|chapter|bab)\s*\.?\s*(\d{1,3})\b|#(\d{1,3})\b"""
)

/** Nomor part/episode di judul ("Part 2", "Episode 12", "#3"), bila ada. */
fun partNumber(title: String): Int? {
    val match = PartNumberRegex.find(title) ?: return null
    return (match.groupValues[1].ifBlank { match.groupValues[2] })
        .toIntOrNull()
}

/**
 * Kemiripan inti judul dengan koreksi part: "Part 1" vs "Part 2"
 * adalah video BERBEDA, bukan varian lagu yang sama, walau inti
 * judulnya identik. Tanpa koreksi ini dedup varian menelan seri.
 */
fun effectiveSimilarity(
    coreA: Set<String>,
    titleA: String,
    coreB: Set<String>,
    titleB: String
): Double {
    val partA = partNumber(titleA)
    val partB = partNumber(titleB)
    if (partA != null && partB != null && partA != partB) return 0.3
    return coreSimilarity(coreA, coreB)
}

/**
 * Varian lagu yang sama dengan [currentTitle]: berbagi minimal
 * 2 kata inti judul lagu dan kemiripan inti >= 0,6 (genre/format
 * sudah jadi stopword, jadi DJ/FUNKOT/BOOTLEG varian tetap
 * kena). Syarat 2 kata bersama penting: lagu BERBEDA dari artis
 * sama ("Dewa 19 - Pupus" vs "Dewa 19 - Kangen") berbagi 1 kata
 * artis dengan kemiripan 0,5 dan BUKAN varian (bukti CI
 * 51304311100). Part berbeda juga bukan varian.
 */
fun isVariantOf(title: String, currentTitle: String): Boolean {
    if (title.isBlank() || currentTitle.isBlank()) return false
    val partA = partNumber(title)
    val partB = partNumber(currentTitle)
    if (partA != null && partB != null && partA != partB) return false
    val coreA = titleCoreTokens(title)
    val coreB = titleCoreTokens(currentTitle)
    if (coreA.isEmpty() || coreB.isEmpty()) return false
    val shared = coreA.intersect(coreB).size
    return shared >= 2 && coreSimilarity(coreA, coreB) >= 0.6
}

/** Kunci artis: teks sebelum " - " di judul, atau nama channel. */
fun artistKey(video: VideoItem): String {
    val dash = video.title.indexOf(" - ")
    val raw = if (dash > 0) {
        video.title.substring(0, dash)
    } else {
        video.uploader
    }
    return tasteTokens(raw).joinToString(" ")
        .ifBlank { video.uploader.trim().lowercase() }
}

/**
 * Penanda genre/konteks kuat dari judul. Kata-kata ini sengaja
 * stopword selera (jangan jadi profil), tapi sebagai KONTEKS
 * video sekarang mereka menentukan: konteks pop punk tidak
 * boleh diseret antrean DJ funkot oleh selera personal user,
 * dan sebaliknya konteks DJ tidak diseret personal non-DJ
 * (koreksi HP user 2026-12-23 17:02, screenshot Neck Deep ->
 * DJ funkot + Mariah Carey + live ceramah).
 */
enum class ContextMarker { DJ, DANGDUT, CERAMAH, SHOLAWAT, GAME, BERITA, TALK }

private val ContextTokenSplit = Regex("[^a-z0-9]+")

fun contextMarkers(title: String): Set<ContextMarker> {
    val tokens = title.lowercase().split(ContextTokenSplit)
        .filter { it.isNotBlank() }.toSet()
    val markers = mutableSetOf<ContextMarker>()
    if (tokens.any {
            it in setOf(
                "dj", "funkot", "remix", "bootleg", "breakbeat",
                "jedag", "jedug", "jedagjedug", "horeg",
                "nightcore", "fullbass", "dugem", "sped"
            )
        } || ("bass" in tokens && tokens.any {
            it in setOf("boosted", "full", "slow")
        })
    ) {
        markers += ContextMarker.DJ
    }
    if (tokens.any {
            it in setOf("dangdut", "koplo", "campursari", "tarling")
        }
    ) {
        markers += ContextMarker.DANGDUT
    }
    if (tokens.any {
            it in setOf(
                "ceramah", "kajian", "pengajian", "khutbah",
                "tausiyah", "dakwah", "ustadz", "ustad", "habib"
            )
        }
    ) {
        markers += ContextMarker.CERAMAH
    }
    if (tokens.any {
            it in setOf("sholawat", "solawat", "hadroh", "hadrah")
        }
    ) {
        markers += ContextMarker.SHOLAWAT
    }
    if (tokens.any {
            it in setOf("gameplay", "gaming", "walkthrough")
        }
    ) {
        markers += ContextMarker.GAME
    }
    if (tokens.any { it in setOf("berita", "news") }) {
        markers += ContextMarker.BERITA
    }
    // Konten obrolan panjang (podcast/wawancara) bukan musik:
    // tanpa penanda ini podcast lolos hukuman genre dan bisa
    // nangkring posisi 1 mode Nyambung lagu (HP user
    // 2026-12-23 18:14, 500 Miles -> podcast 51 menit).
    if (tokens.any {
            it in setOf(
                "podcast", "ngobrol", "wawancara", "interview",
                "talkshow", "obrolan"
            )
        }
    ) {
        markers += ContextMarker.TALK
    }
    return markers
}

private fun rankDecay(rank: Int): Double =
    if (rank < 0) 0.0 else 10.0 / (10.0 + rank)

/**
 * Susun antrean campuran. Murni dan deterministik: input sama =
 * output sama (seri dipecah urutan kolam). Token inti/channel/
 * artis dihitung SEKALI per kandidat; tidak ada Regex berulang
 * di loop pemilihan (pelajaran ANR v0.8.0).
 */
fun rankQueue(
    candidates: List<QueueCandidate>,
    context: QueueContext
): QueueResult {
    val profile = context.profile
    val currentId = videoIdOf(context.current.url)

    fun isExcluded(video: VideoItem): Boolean {
        val id = videoIdOf(video.url)
        if (video.url == context.current.url) return true
        if (id != null && id == currentId) return true
        // Tidak tertarik: tidak pernah, di tingkat mana pun.
        if (id != null && id in profile.excludedIds) return true
        return false
    }

    // Antrean manual user tidak di-rerank, titik.
    context.manualOrder?.let { manual ->
        val seen = mutableSetOf<String>()
        val cleaned = manual.filter { video ->
            !isExcluded(video) &&
                seen.add(videoIdOf(video.url) ?: video.url)
        }
        return QueueResult(
            display = cleaned.take(QueueLimits.DISPLAY_SIZE),
            reserve = cleaned.drop(QueueLimits.DISPLAY_SIZE)
                .take(QueueLimits.RESERVE_SIZE),
            reserveRelaxation = 0
        )
    }

    data class Entry(
        val video: VideoItem,
        val order: Int,
        val core: Set<String>,
        val channel: String,
        val artist: String,
        val variant: Boolean,
        val part: Int?,
        val baseScore: Double
    )

    // Kemiripan dengan part yang sudah dihitung sekali per
    // kandidat; Regex partNumber TIDAK dipanggil di loop
    // pemilihan (pelajaran ANR v0.8.0).
    fun similarityOf(a: Entry, b: Entry): Double =
        if (a.part != null && b.part != null && a.part != b.part) {
            0.3
        } else {
            coreSimilarity(a.core, b.core)
        }

    val currentCore = titleCoreTokens(context.current.title)
    val currentMarkers = contextMarkers(context.current.title)
    val currentChannel = context.current.uploader.trim().lowercase()
    val weights = context.mode.weights
    val session = context.session

    fun scoreOf(candidate: QueueCandidate, core: Set<String>, variant: Boolean): Double {
        val video = candidate.video
        val channel = video.uploader.trim().lowercase()
        // Kedekatan video sekarang terbesar, tapi varian lagu yang
        // sama TIDAK dapat bonus kedekatan (itu justru yang dijauhi).
        val closeness = if (variant || context.current.title.isBlank()) {
            0.0
        } else {
            min(
                1.0,
                effectiveSimilarity(
                    core, video.title, currentCore, context.current.title
                ) * 0.85 + if (channel.isNotBlank() &&
                    channel == currentChannel
                ) {
                    0.3
                } else {
                    0.0
                }
            )
        }
        // Skor personal dinormalkan ke kisaran 0..1,15 agar bobot
        // chip bisa dibandingkan antar komponen.
        val personalNorm = ((candidateScore(video, profile) + 2.0) / 8.0)
            .coerceIn(0.0, 1.15)
        var score = weights.related * rankDecay(candidate.relatedRank) +
            weights.closeness * closeness +
            weights.personal * (personalNorm +
                0.25 * rankDecay(candidate.personalRank)) +
            weights.trending * rankDecay(candidate.trendingRank) +
            // Daftar yang sedang dilihat user: bonus kecil agar
            // provisional nyambung, bukan penentu.
            0.6 * rankDecay(candidate.listRank)
        // Genre/konteks: kandidat berpenanda kuat yang tidak ada
        // di konteks video sekarang dihukum keras per chip.
        // Related video sekarang dominan; selera personal DJ
        // tidak menyeret antrean saat konteks bukan DJ, dan
        // sebaliknya personal non-DJ tidak menyeret konteks DJ.
        val candidateMarkers = contextMarkers(video.title)
        val foreignMarkers = candidateMarkers - currentMarkers
        if (foreignMarkers.isNotEmpty()) {
            score -= weights.genreMismatch
        }
        val personalOnly = candidate.personalRank >= 0 &&
            candidate.relatedRank < 0 && candidate.listRank < 0
        if (personalOnly) {
            // Tanpa bukti related/daftar yang dilihat, kandidat
            // personal harus melewati gerbang konteks dulu.
            score -= weights.personalOnlyGate
            if (currentMarkers.isNotEmpty() &&
                candidateMarkers.intersect(currentMarkers).isEmpty()
            ) {
                score -= weights.genreMismatch * 0.6
            }
        }
        // Durasi timpang: video sekarang pendek (lagu) vs
        // kandidat sangat panjang = beda format konten, hukum
        // di Nyambung/Campuran walau judulnya netral.
        val currentDur = context.current.durationSec
        if (currentDur in 1..600 && video.durationSec > 1200 &&
            video.durationSec > currentDur * 3
        ) {
            score -= when (context.mode) {
                QueueMode.CONNECTED -> 10.0
                QueueMode.MIXED -> 5.0
                QueueMode.FOR_YOU -> 0.0
            }
        }
        // Mode Nyambung: kandidat tanpa bukti related dan tanpa
        // kedekatan judul/channel tidak boleh posisi atas hanya
        // karena personal/trending/daftar (provisional sebelum
        // related tiba adalah jalur bocornya).
        if (context.mode == QueueMode.CONNECTED &&
            candidate.relatedRank < 0 && closeness < 0.15
        ) {
            score -= weights.personalOnlyGate
        }
        // Sinyal sesi: skip cepat menghukum cluster/channel sesi
        // ini kuat; tonton habis memberi bonus.
        if (channel.isNotBlank() && channel in session.skippedChannels) {
            score -= 3.0
        }
        if (session.skippedCores.any {
                coreSimilarity(core, it) >= 0.45
            }
        ) {
            score -= 4.0
        }
        if (channel.isNotBlank() && channel in session.completedChannels) {
            score += 1.0
        }
        if (session.completedCores.any {
                coreSimilarity(core, it) >= 0.45
            }
        ) {
            score += 1.5
        }
        if (video.isLive) score -= 0.5
        if (video.viewCount > 0) {
            score += min(0.3, ln(1.0 + video.viewCount) * 0.02)
        }
        return score
    }

    val currentPart = partNumber(context.current.title)

    fun entryOf(candidate: QueueCandidate, order: Int): Entry {
        val core = titleCoreTokens(candidate.video.title)
        val part = partNumber(candidate.video.title)
        val variant = candidate.video.title.isNotBlank() &&
            context.current.title.isNotBlank() &&
            core.isNotEmpty() && currentCore.isNotEmpty() &&
            !(part != null && currentPart != null &&
                part != currentPart) &&
            core.intersect(currentCore).size >= 2 &&
            coreSimilarity(core, currentCore) >= 0.6
        return Entry(
            video = candidate.video,
            order = order,
            core = core,
            channel = candidate.video.uploader.trim().lowercase(),
            artist = artistKey(candidate.video),
            variant = variant,
            part = part,
            baseScore = scoreOf(candidate, core, variant)
        )
    }

    val seenIds = mutableSetOf<String>()
    val pool = candidates.mapIndexedNotNull { index, candidate ->
        val video = candidate.video
        val id = videoIdOf(video.url)
        when {
            isExcluded(video) -> null
            // Sudah ditonton dibuang; tidak ada tingkat pelonggaran
            // untuk ini (yang dilonggarkan hanya channel/artis/varian).
            id != null && id in profile.watchedIds -> null
            !seenIds.add(id ?: video.url) -> null
            else -> entryOf(candidate, index)
        }
    }.toMutableList()

    // Teratas beku: yang sudah tampil tidak berubah karena rerank
    // ekor. Tetap disaring tidak-tertarik/video sekarang, dan
    // dihitung ke batas channel/artis/varian seperti pilihan biasa.
    val selected = mutableListOf<Entry>()
    val frozenKeys = mutableSetOf<String>()
    for (video in context.frozenTop.take(QueueLimits.FROZEN_TOP)) {
        val key = videoIdOf(video.url) ?: video.url
        if (isExcluded(video) || !frozenKeys.add(key)) continue
        val fromPool = pool.firstOrNull {
            (videoIdOf(it.video.url) ?: it.video.url) == key
        }
        if (fromPool != null) {
            pool.remove(fromPool)
            selected.add(fromPool)
        } else {
            selected.add(entryOf(QueueCandidate(video), -1))
        }
    }
    val frozenCount = selected.size

    fun eligible(entry: Entry, level: Int): Boolean {
        if (entry.variant) {
            val variantCount = selected.count { it.variant }
            val maxVariant = if (level >= 3) 2 else QueueLimits.MAX_VARIANT
            if (variantCount >= maxVariant) return false
            // Tidak di 5 pertama; hanya pelonggaran terakhir
            // (reserve, terdesak) yang boleh melanggar ini.
            if (selected.size < QueueLimits.VARIANT_MIN_INDEX &&
                level < 3
            ) {
                return false
            }
        }
        if (level == 0 && entry.channel.isNotBlank() &&
            selected.count { it.channel == entry.channel } >=
            QueueLimits.MAX_PER_CHANNEL
        ) {
            return false
        }
        if (level <= 1) {
            if (entry.artist.isNotBlank() &&
                selected.count { it.artist == entry.artist } >=
                QueueLimits.MAX_PER_ARTIST
            ) {
                return false
            }
            val topicCount = selected.count { picked ->
                similarityOf(entry, picked) >= 0.55
            }
            if (topicCount >= QueueLimits.MAX_PER_TOPIC) return false
        }
        return true
    }

    fun adjusted(entry: Entry): Double {
        var maxSimilarity = 0.0
        var channelCount = 0
        var artistCount = 0
        for (picked in selected) {
            val similarity = similarityOf(entry, picked)
            if (similarity > maxSimilarity) maxSimilarity = similarity
            if (entry.channel.isNotBlank() &&
                picked.channel == entry.channel
            ) {
                channelCount++
            }
            if (entry.artist.isNotBlank() &&
                picked.artist == entry.artist
            ) {
                artistCount++
            }
        }
        return entry.baseScore - maxSimilarity * 3.0 -
            channelCount * 0.7 - artistCount * 0.5
    }

    /** Pilih sampai [target] terpilih; kembalikan jumlah yang terambil. */
    fun fill(target: Int, level: Int): Int {
        var taken = 0
        while (selected.size < target && pool.isNotEmpty()) {
            var best: Entry? = null
            var bestScore = Double.NEGATIVE_INFINITY
            for (entry in pool) {
                if (!eligible(entry, level)) continue
                val score = adjusted(entry)
                if (score > bestScore ||
                    (score == bestScore && best != null &&
                        entry.order < best.order)
                ) {
                    bestScore = score
                    best = entry
                }
            }
            val pick = best ?: break
            pool.remove(pick)
            selected.add(pick)
            taken++
        }
        return taken
    }

    // Daftar tampil: aturan keras penuh, tidak dilonggarkan.
    fill(QueueLimits.DISPLAY_SIZE, level = 0)
    val displayCount = selected.size

    // Reserve: isi ketat dulu sebanyak yang bisa. Pelonggaran
    // bertingkat HANYA saat terdesak (reserve ketat di bawah
    // batas minimum), berurutan channel -> artis/topik ->
    // varian lagu terakhir. Reserve belum penuh 20 bukan alasan
    // melonggarkan (bukti CI 51304311100: varian kedua lolos).
    val reserveTarget = displayCount + QueueLimits.RESERVE_SIZE
    fill(reserveTarget, level = 0)
    var relaxationUsed = 0
    for (level in 1..3) {
        val reserveCount = selected.size - displayCount
        if (reserveCount >= QueueLimits.MIN_RESERVE_BEFORE_RELAX ||
            selected.size >= reserveTarget || pool.isEmpty()
        ) {
            break
        }
        val taken = fill(reserveTarget, level)
        if (taken > 0 && level > relaxationUsed) relaxationUsed = level
    }

    val ordered = selected.map { it.video }
    return QueueResult(
        display = ordered.take(displayCount),
        reserve = ordered.drop(displayCount),
        reserveRelaxation = relaxationUsed
    ).also {
        // frozenCount hanya penanda internal; teratas beku selalu
        // di awal display karena selected dimulai dari mereka.
        check(frozenCount <= it.display.size)
    }
}
