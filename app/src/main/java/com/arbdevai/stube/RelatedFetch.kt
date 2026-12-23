package com.arbdevai.stube

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Related cepat v0.9.9. Akar lambat lama: resolve() dan
 * related() sama-sama memanggil StreamInfo.getInfo untuk URL
 * yang sama, jadi klik video memicu DUA fetch berat yang
 * berebut jaringan packet-loss user (log HP 2026-12-23
 * 19:00-19:01: related timeout beruntun, antrean lengkap
 * ~44 dtk). Sekarang related video sekarang diambil dari
 * StreamInfo yang sama dengan resolve (tanpa fetch kedua),
 * hasil related di-cache per video, fetch terpisah hanya
 * cadangan dengan timeout attempt pendek + retry SEKALI,
 * dan gagal total jatuh ke pencarian benih artis/judul yang
 * tetap lewat ranker + gerbang keras yang sama.
 */
object RelatedLimits {
    /** Satu attempt fetch related terpisah maksimal. */
    const val ATTEMPT_MS = 8_000L

    /** Jeda sebelum retry satu-satunya. */
    const val RETRY_GAP_MS = 800L

    /** Menunggu related dari resolve yang sedang jalan. */
    const val RESOLVE_WAIT_MS = 10_000L

    /** Tenggat total antrean dari klik (vonis roxmax). */
    const val TOTAL_DEADLINE_MS = 20_000L

    /**
     * Pencarian benih mulai sejajar bila resolve belum
     * selesai sesudah jeda ini, bukan menunggu semua
     * attempt habis (terburuk lama 15+8+0,8+8=~32 dtk).
     */
    const val SEARCH_START_DELAY_MS = 4_000L

    /** Fallback pencarian benih maksimal. */
    const val SEARCH_FALLBACK_MS = 8_000L

    /** Umur cache related per video. */
    const val CACHE_TTL_MS = 30 * 60_000L

    /** Jumlah video di cache related (memori saja). */
    const val CACHE_MAX = 24
}

/**
 * Cache related per video di memori proses. Diisi resolve()
 * (StreamInfo yang sama) dan fetch related yang berhasil,
 * jadi autoplay/next/retry untuk video yang baru diputar
 * tidak fetch ulang. Memori saja disengaja: related basi
 * lintas sesi tidak berharga dan prefs tidak dibebani kunci
 * per video tanpa batas.
 */
object RelatedCache {
    private val entries =
        LinkedHashMap<String, Pair<Long, List<VideoItem>>>()

    @Synchronized
    fun get(
        url: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<VideoItem>? {
        val (at, items) = entries[url] ?: return null
        if (nowMs - at > RelatedLimits.CACHE_TTL_MS) {
            entries.remove(url)
            return null
        }
        // Segarkan urutan LRU.
        entries.remove(url)
        entries[url] = at to items
        return items
    }

    @Synchronized
    fun put(
        url: String,
        items: List<VideoItem>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (items.isEmpty()) return
        entries.remove(url)
        entries[url] = nowMs to items
        while (entries.size > RelatedLimits.CACHE_MAX) {
            entries.remove(entries.keys.first())
        }
    }

    @Synchronized
    fun clear() = entries.clear()
}

enum class RelatedSource { CACHE, RESOLVE, NETWORK, SEARCH, FAILED }

data class RelatedOutcome(
    val items: List<VideoItem>,
    val source: RelatedSource,
    val attempts: Int
)

/**
 * Fetch related terpisah: cache dulu, lalu attempt pendek,
 * retry SEKALI sesudah jeda. Tidak pernah menumpuk timeout
 * 25 dtk beruntun. Hasil sukses masuk cache. Gagal/kosong =
 * [RelatedSource.FAILED] dengan items kosong, pemanggil yang
 * memutuskan fallback; CancellationException diteruskan.
 */
suspend fun fetchRelatedFast(
    url: String,
    attemptMs: Long = RelatedLimits.ATTEMPT_MS,
    gapMs: Long = RelatedLimits.RETRY_GAP_MS,
    deadlineAtMs: Long = Long.MAX_VALUE,
    fetch: suspend (String) -> List<VideoItem>
): RelatedOutcome {
    RelatedCache.get(url)?.let {
        return RelatedOutcome(it, RelatedSource.CACHE, 0)
    }
    var attempts = 0
    while (attempts < 2) {
        val remainingMs = deadlineAtMs - System.currentTimeMillis()
        if (remainingMs <= 0) break
        attempts++
        val items = try {
            withTimeoutOrNull(minOf(attemptMs, remainingMs)) {
                fetch(url)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (!items.isNullOrEmpty()) {
            RelatedCache.put(url, items)
            return RelatedOutcome(items, RelatedSource.NETWORK, attempts)
        }
        // Retry hanya bila tenggat total masih menyisakan
        // jeda + attempt berarti; tidak menumpuk melewati 20 dtk.
        if (attempts < 2 &&
            deadlineAtMs - System.currentTimeMillis() > gapMs + 1_000L
        ) {
            delay(gapMs)
        } else if (attempts < 2) {
            break
        }
    }
    return RelatedOutcome(emptyList(), RelatedSource.FAILED, attempts)
}

/**
 * Query benih fallback saat related gagal total: artis +
 * inti judul (sebelum kurung/hubung kedua), dibersihkan dari
 * penanda genre agar hasil pencarian tetap nyambung konteks.
 * Null bila tidak ada bahan query sama sekali.
 */
fun searchSeedQuery(title: String, uploader: String): String? {
    val core = title
        .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
        .split(" - ", " | ", " – ")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .let { parts ->
            // "Artis - Judul" / "Judul - Artis": uploader
            // ditambah terpisah di bawah, jadi ambil bagian
            // inti terpanjang yang bukan nama uploader
            // (banding tanpa tanda baca).
            fun norm(t: String) =
                t.lowercase().replace(Regex("[^a-z0-9]"), "")
            val up = norm(uploader)
            parts.filter {
                up.isEmpty() || (norm(it) != up &&
                    !norm(it).contains(up) &&
                    !up.contains(norm(it)))
            }.maxByOrNull { it.length }
                ?: parts.maxByOrNull { it.length } ?: ""
        }
    val cleanCore = core.replace(
        Regex("(?i)^(dj|funkot|remix|bootleg)\\s+"), ""
    )
    val query = listOf(uploader.trim(), cleanCore)
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .joinToString(" ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(80)
        .trim()
    return query.ifEmpty { null }
}
