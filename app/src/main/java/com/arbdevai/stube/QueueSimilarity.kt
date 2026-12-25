package com.arbdevai.stube

import kotlin.math.ln
import kotlin.math.min



internal val PartNumberRegex = Regex(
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

internal val ContextTokenSplit = Regex("[^a-z0-9]+")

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

internal fun rankDecay(rank: Int): Double =
    if (rank < 0) 0.0 else 10.0 / (10.0 + rank)

/**
 * Kata generik judul: berbagi kata ini BUKAN bukti kedekatan
 * (hampir semua playlist akustik berbagi "acoustic love songs").
 * Bukti gerbang keras provisional harus kata bermakna/artis.
 */
internal val GenericTitleTokens = setOf(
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
