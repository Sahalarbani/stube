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
    /** Diagnostik skor tampil+reserve(+ditahan) untuk log STubeQueue. */
    val diagnostics: List<QueueDiagnostic> = emptyList(),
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

/** Komponen skor satu kandidat; hukuman bernilai negatif/0. */
data class QueueScoreParts(
    val related: Double,
    val closeness: Double,
    val personal: Double,
    val trending: Double,
    /** Daftar dilihat + sinyal sesi + live + views. */
    val other: Double,
    val genrePenalty: Double,
    val gatePenalty: Double,
    val durationPenalty: Double,
    val leakPenalty: Double,
    val total: Double
)

data class QueueDiagnostic(
    val title: String,
    /** Sumber bukti, mis. "related#0+personal#3". */
    val source: String,
    /** "tampil#0" / "reserve#2" / "ditahan#1". */
    val position: String,
    val leakGuard: Boolean,
    val parts: QueueScoreParts
)

/**
 * Guard bocor durasi ekstrem (Rilis B, vonis roxmax 2026-12-23):
 * related tiba TANPA syarat, jadi bukti related saja tidak cukup
 * bila kandidat jauh lebih panjang dari video sekarang, tidak
 * berbagi kata bermakna apa pun, dan bukan channel yang sama.
 * Aturan umum (bukan daftar token topik tertentu): sekarang
 * <10 menit, kandidat >20 menit dan >3x sekarang. Di Nyambung
 * kandidat begini dilarang 5 pertama tampil (turun reserve/
 * bawah); di Campuran/Untukmu hanya hukuman lunak skor.
 */
fun isExtremeDurationLeak(
    current: VideoItem,
    candidate: VideoItem
): Boolean {
    val currentSec = current.durationSec
    val candidateSec = candidate.durationSec
    if (currentSec <= 0 || currentSec >= 600) return false
    if (candidateSec <= 1200 || candidateSec <= currentSec * 3) {
        return false
    }
    val currentChannel = current.uploader.trim().lowercase()
    val candidateChannel = candidate.uploader.trim().lowercase()
    if (currentChannel.isNotBlank() &&
        candidateChannel == currentChannel
    ) {
        return false
    }
    val sharedMeaningful = titleCoreTokens(candidate.title)
        .intersect(titleCoreTokens(current.title))
        .count { it !in GenericTitleTokens }
    return sharedMeaningful == 0
}

/** Hukuman lunak bocor durasi ekstrem per mode (Nyambung + larangan 5 pertama). */
fun leakPenalty(mode: QueueMode, leak: Boolean): Double =
    if (!leak) {
        0.0
    } else {
        when (mode) {
            QueueMode.CONNECTED -> -3.0
            QueueMode.MIXED -> -3.0
            QueueMode.FOR_YOU -> -1.5
        }
    }

/**
 * Baris log STubeQueue secukupnya: 5 pertama tampil + semua
 * kandidat kena guard bocor di mana pun posisinya, lengkap
 * judul + sumber + komponen skor agar bocor berikutnya bisa
 * dibuktikan dari log, bukan ditebak.
 */
fun queueDiagnosticLogLines(result: QueueResult): List<String> {
    val picked = result.diagnostics.filterIndexed { index, diag ->
        index < 5 || diag.leakGuard
    }
    return picked.map { diag ->
        val p = diag.parts
        fun f(v: Double) = "%.2f".format(v)
        "antrean ${diag.position} \"${diag.title.take(60)}\" " +
            "sumber=${diag.source} skor=${f(p.total)} " +
            "rel=${f(p.related)} dekat=${f(p.closeness)} " +
            "pers=${f(p.personal)} tren=${f(p.trending)} " +
            "lain=${f(p.other)} genre=${f(p.genrePenalty)} " +
            "gerbang=${f(p.gatePenalty)} durasi=${f(p.durationPenalty)} " +
            "bocor=${f(p.leakPenalty)} guard=${diag.leakGuard}"
    }
}

