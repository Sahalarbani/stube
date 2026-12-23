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
    val listRank: Int = -1,
    /**
     * Fallback pencarian benih (related gagal): BUKAN bukti
     * related. relatedRank tetap -1, tidak ada bonus skor
     * sumber; hanya kedekatan judul/channel biasa yang
     * menentukan, gerbang keras provisional tetap berlaku.
     */
    val searchRank: Int = -1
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
    list: List<VideoItem> = emptyList(),
    search: List<VideoItem> = emptyList()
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
    // Pencarian benih TIDAK mengisi relatedRank: pintu
    // belakang bukti related ditutup (vonis roxmax v0.9.9).
    add(search) { c, i -> c.copy(searchRank = bestRank(c.searchRank, i)) }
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
    val manualOrder: List<VideoItem>? = null,
    /**
     * Related belum tiba (provisional). Mode Nyambung memakai
     * GERBANG KERAS: hanya kandidat berbukti kuat yang boleh
     * tampil/disinkronkan ke service; sisanya ditahan di
     * heldReserve dan TIDAK ikut playbackOrder, jadi
     * autoplay/next sebelum related tidak memutar tebakan asing.
     */
    val provisional: Boolean = false
)

data class QueueResult(
    val display: List<VideoItem>,
    val reserve: List<VideoItem>,
    /** Tingkat pelonggaran tertinggi yang benar-benar dipakai reserve. */
    val reserveRelaxation: Int = 0,
    /**
     * Kandidat provisional Nyambung yang DITAHAN gerbang keras:
     * tidak tampil, tidak disinkronkan, tidak diputar autoplay/
     * next. Hanya penanda untuk UI/log/test sampai related tiba
     * dan antrean disusun ulang penuh.
     */
    val heldReserve: List<VideoItem> = emptyList()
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
    val shared = coreA.intersect(coreB)
    if (shared.size < 2 || coreSimilarity(coreA, coreB) < 0.6) {
        return false
    }
    // Format hubung bisa artis-judul ATAU judul-artis
    // ("500 Miles - Peter, Paul and Mary"): mengasumsikan artis
    // selalu sebelum hubung membuat lagu BERBEDA format terbalik
    // ("Leaving on a Jet Plane - Peter, Paul and Mary") terbaca
    // varian hanya dari kata artis bersama. Bila kedua judul
    // berhubung, varian wajib berbagi kata di KEDUA segmen —
    // lurus (judul+artis) atau silang (format berlawanan).
    // Berbagi satu segmen saja = lagu beda artis sama, atau
    // judul sama artis beda yang kemiripannya memang rendah.
    fun segments(t: String): Pair<Set<String>, Set<String>>? {
        val parts = t.split(" - ", limit = 2)
        if (parts.size < 2) return null
        return tasteTokens(parts[0]).toSet() to
            tasteTokens(parts[1]).toSet()
    }
    val segA = segments(title)
    val segB = segments(currentTitle)
    if (segA != null && segB != null) {
        val straight = segA.first.intersect(segB.first)
            .isNotEmpty() &&
            segA.second.intersect(segB.second).isNotEmpty()
        val crossed = segA.first.intersect(segB.second)
            .isNotEmpty() &&
            segA.second.intersect(segB.first).isNotEmpty()
        return straight || crossed
    }
    // Salah satu/keduanya tanpa hubung ("DJ SAMPAI MENUTUP
    // MATA FUNKOT" vs "... - ACHA SEPTRIASA"): tidak ada
    // segmen artis yang bisa dibedakan, >=2 kata inti bersama
    // + kemiripan >=0,6 adalah varian (kasus DJ viral).
    // Perlindungan lagu beda artis sama berlaku format
    // berhubung di kedua judul di atas.
    return true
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
 * Kata generik judul: berbagi kata ini BUKAN bukti kedekatan
 * (hampir semua playlist akustik berbagi "acoustic love songs").
 * Bukti gerbang keras provisional harus kata bermakna/artis.
 */
private val GenericTitleTokens = setOf(
    "love", "song", "songs", "playlist", "acoustic", "relaxing",
    "peaceful", "chill", "study", "best", "hour", "hours", "mix",
    "collection", "hits", "top", "new", "live", "music", "video",
    "audio", "lyrics", "lirik", "official", "full", "album",
    "greatest", "popular", "trending", "viral", "cover", "version"
)

/**
 * Hukuman ketimpangan durasi MULUS berbasis rasio log, bukan
 * tebing ambang: lagu 3 menit -> 15 menit kena besar, video
 * 601 detik -> 19 menit tetap kena sebanding rasionya, dan
 * durasi sepadan hampir tidak kena. Durasi tak diketahui = 0
 * di skor (gerbang keras provisional menanganinya terpisah:
 * tanpa bukti durasi sepadan kandidat ditahan).
 */
fun durationMismatchPenalty(
    currentSec: Long,
    candidateSec: Long,
    mode: QueueMode
): Double {
    if (currentSec <= 0 || candidateSec <= 0) return 0.0
    val ratio = maxOf(currentSec, candidateSec).toDouble() /
        minOf(currentSec, candidateSec).toDouble()
    val coefficient = when (mode) {
        QueueMode.CONNECTED -> 4.5
        QueueMode.MIXED -> 2.5
        QueueMode.FOR_YOU -> 0.8
    }
    return min(coefficient * 3.0, coefficient * ln(ratio))
}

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
        val baseScore: Double,
        /** Lolos gerbang keras provisional Nyambung. */
        val hardGatePass: Boolean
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
    val provisionalConnected = context.provisional &&
        context.mode == QueueMode.CONNECTED

    fun scoreOf(candidate: QueueCandidate, core: Set<String>, variant: Boolean): Pair<Double, Boolean> {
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
        // Durasi timpang: hukuman rasio mulus (lihat
        // durationMismatchPenalty), bukan tebing ambang yang
        // bisa dilewati 601 detik / 19 menit / 15 menit.
        score -= durationMismatchPenalty(
            context.current.durationSec, video.durationSec,
            context.mode
        )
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
        return score to foreignMarkers.isNotEmpty()
    }

    fun entryOf(candidate: QueueCandidate, order: Int): Entry {
        val core = titleCoreTokens(candidate.video.title)
        val part = partNumber(candidate.video.title)
        val variant = isVariantOf(
            candidate.video.title, context.current.title
        )
        val (score, hasForeignMarker) =
            scoreOf(candidate, core, variant)
        // GERBANG KERAS provisional Nyambung (bukan hukuman skor
        // yang bisa kalah personal/trending): lolos hanya bila
        // SEMUA terbukti — (a) bukti related ATAU kedekatan
        // bermakna tinggi (kata generik tidak dihitung, artis/
        // channel sama + 1 kata bermakna cukup), (b) durasi
        // diketahui dan sepadan (rasio <= 2,5), (c) tanpa
        // penanda konteks asing, (d) bukan varian lagu sekarang.
        val meaningfulShared = core.intersect(currentCore)
            .count { it !in GenericTitleTokens }
        val sameChannel = candidate.video.uploader.isNotBlank() &&
            candidate.video.uploader.trim().lowercase() ==
            currentChannel
        val sameArtist = artistKey(candidate.video).isNotBlank() &&
            artistKey(candidate.video) == artistKey(context.current)
        val strongEvidence = candidate.relatedRank >= 0 ||
            meaningfulShared >= 2 ||
            ((sameChannel || sameArtist) && meaningfulShared >= 1)
        val currentDur = context.current.durationSec
        val candidateDur = candidate.video.durationSec
        val durationComparable = currentDur > 0 &&
            candidateDur > 0 &&
            maxOf(currentDur, candidateDur).toDouble() /
            minOf(currentDur, candidateDur).toDouble() <= 2.5
        val hardGatePass = strongEvidence && durationComparable &&
            !hasForeignMarker && !variant
        return Entry(
            video = candidate.video,
            order = order,
            core = core,
            channel = candidate.video.uploader.trim().lowercase(),
            artist = artistKey(candidate.video),
            variant = variant,
            part = part,
            baseScore = score,
            hardGatePass = hardGatePass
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
            // Provisional Nyambung: teratas beku pun tidak boleh
            // menyelundupkan kandidat asing ke posisi putar;
            // yang gagal gerbang tetap di pool dan ditahan.
            if (provisionalConnected && !fromPool.hardGatePass) {
                continue
            }
            pool.remove(fromPool)
            selected.add(fromPool)
        } else {
            val entry = entryOf(QueueCandidate(video), -1)
            if (provisionalConnected && !entry.hardGatePass) {
                pool.add(entry)
            } else {
                selected.add(entry)
            }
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
    fun fill(target: Int, level: Int, hardGateOnly: Boolean = false): Int {
        var taken = 0
        while (selected.size < target && pool.isNotEmpty()) {
            var best: Entry? = null
            var bestScore = Double.NEGATIVE_INFINITY
            for (entry in pool) {
                if (hardGateOnly && !entry.hardGatePass) continue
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
    // Provisional Nyambung: HANYA lolos gerbang keras yang
    // tampil; tidak ada yang lolos = tampil kosong (UI jujur
    // "menunggu related"), bukan tebakan asing posisi 1.
    fill(
        QueueLimits.DISPLAY_SIZE, level = 0,
        hardGateOnly = provisionalConnected
    )
    val displayCount = selected.size
    if (provisionalConnected) {
        // Sisanya DITAHAN: bukan reserve putar, tidak masuk
        // playbackOrder, tidak disinkronkan ke service. Urut
        // skor hanya untuk log/test; related tiba = susun ulang.
        // Hanya yang GAGAL gerbang yang "ditahan": kandidat
        // lolos gerbang tapi tidak terpilih (batas channel/
        // artis/topik) bukan ditahan dan tidak boleh menggelem-
        // bungkan notice/log heldReserve.
        val held = pool.filter { !it.hardGatePass }
            .sortedByDescending { it.baseScore }
            .take(QueueLimits.RESERVE_SIZE)
            .map { it.video }
        return QueueResult(
            display = selected.map { it.video },
            reserve = emptyList(),
            reserveRelaxation = 0,
            heldReserve = held
        )
    }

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
