package com.arbdevai.stube

/**
 * Refresh varian Beranda (Rilis B, plan roxmax 2026-12-23).
 * MURNI: tanpa Android/jaringan/DB, supaya bisa di-unit-test.
 *
 * Masalah lama: pull-to-refresh fetch ulang lalu daftar yang
 * sama persis tampil lagi (atau lompat acak). Perbaikan:
 * - kolam kandidat (pool) lebih besar dari yang tampil
 *   (reserve), refresh 1-2 cukup rank ulang pool lokal instan;
 * - fetch baru hanya bila pool belum-tampil menipis atau umur
 *   pool lewat TTL ([FeedVariantState.needsFetch]);
 * - penalti baru-tampil: ~20 teratas sebelumnya tidak masuk
 *   10 teratas berikutnya selama pool cukup, meluruh dalam
 *   2-3 refresh / ~30 menit;
 * - jitter deterministik pita skor: hash(videoId +
 *   refreshCount + sessionSeed), hanya menggeser dalam pita
 *   beberapa peringkat, inti relevansi tidak dibuang;
 * - slot eksplorasi 2 dari 12 pertama diisi kandidat reserve;
 * - sudah ditonton / tidak-tertarik dibuang keras.
 *
 * Urutan pool masuk = urutan relevansi sumber (personal/
 * trending/kategori). refreshCount 0 = tampil pertama apa
 * adanya (relevansi murni, tanpa jitter/penalti/eksplorasi).
 */
object FeedVariantLimits {
    /** Yang tampil sekali muat; sisanya reserve di pool. */
    const val DISPLAY_SIZE = 20

    /** Pool disimpan maksimal segini (tampil + reserve). */
    const val POOL_SIZE = 80

    /** Teratas sebelumnya yang kena penalti baru-tampil. */
    const val SHOWN_TOP = 20

    /** Zona teratas yang dilindungi dari yang baru tampil. */
    const val PROTECTED_TOP = 10

    /** Reserve belum-tampil di bawah ini = pool menipis, fetch. */
    const val MIN_UNSEEN_RESERVE = 8

    /** Umur pool maksimal sebelum fetch baru (30 menit). */
    const val POOL_TTL_MS = 30L * 60 * 1000

    /** Penalti awal baru-tampil, dalam satuan peringkat. */
    const val SHOWN_PENALTY = 12.0

    /** Lebar pita jitter: geser maksimal ± segini peringkat. */
    const val JITTER_BAND = 3.0

    /** Indeks slot eksplorasi dalam 12 pertama (2 slot). */
    val EXPLORATION_SLOTS = listOf(5, 11)
}

/**
 * Keadaan varian satu kunci feed (personal/trending/kategori).
 * [shownAges]: videoId -> berapa refresh lalu ia terakhir ada
 * di [FeedVariantLimits.SHOWN_TOP] teratas (0 = tampilan
 * terakhir). [shownAtMs]: kapan terakhir tampil di zona itu,
 * untuk peluruhan waktu. Keduanya kecil (<= ~60 entri).
 */
data class FeedVariantState(
    val pool: List<VideoItem> = emptyList(),
    val refreshCount: Int = 0,
    val fetchedAtMs: Long = 0L,
    val shownAges: Map<String, Int> = emptyMap(),
    val shownAtMs: Map<String, Long> = emptyMap(),
    /** 10 teratas tampilan terakhir, untuk log overlap. */
    val prevTopIds: List<String> = emptyList(),
    val needsFetch: Boolean = true
) {
    /** Pool lokal masih layak dipakai refresh tanpa jaringan? */
    fun canRefreshLocally(nowMs: Long): Boolean =
        pool.isNotEmpty() && !needsFetch &&
            fetchedAtMs > 0L &&
            nowMs - fetchedAtMs <= FeedVariantLimits.POOL_TTL_MS
}

data class FeedVariantResult(
    val display: List<VideoItem>,
    /** Sisa pool terurut sesudah display: ditambah saat scroll
     * mendekati bawah, agar tampil 20 bukan regresi scroll
     * (sebelumnya Beranda bisa di-scroll puluhan item). */
    val reserve: List<VideoItem> = emptyList(),
    val state: FeedVariantState,
    /** Irisan 10 teratas baru vs sebelumnya (log/test). */
    val overlapTop10: Int
)

/** Hash deterministik stabil antar proses (FNV-1a 32-bit). */
fun variantHash(text: String): Int {
    var hash = -375076303 // 2166136261 sebagai Int bertanda
    for (ch in text) {
        hash = hash xor ch.code
        hash *= 16777619
    }
    return hash
}

/** Jitter 0..1 deterministik dari videoId+refreshCount+sesi. */
fun variantJitter(
    videoId: String,
    refreshCount: Int,
    sessionSeed: String
): Double {
    val hash = variantHash("$videoId|$refreshCount|$sessionSeed")
    return (hash.toLong() and 0x7fffffffL).toDouble() /
        2147483648.0
}

/**
 * Faktor penalti baru-tampil 0..1: penuh untuk yang tampil di
 * tampilan terakhir, meluruh per refresh (0,5 lalu 0,25 lalu
 * habis) dan ikut meluruh bila sudah >30 menit tidak tampil.
 */
fun shownPenaltyFactor(
    ageRefreshes: Int?,
    shownAtMs: Long?,
    nowMs: Long
): Double {
    if (ageRefreshes == null) return 0.0
    var factor = when (ageRefreshes) {
        0 -> 1.0
        1 -> 0.5
        2 -> 0.25
        else -> return 0.0
    }
    if (shownAtMs != null &&
        nowMs - shownAtMs > FeedVariantLimits.POOL_TTL_MS
    ) {
        factor *= 0.3
    }
    return factor
}

/**
 * Gabungkan pool segar hasil fetch dengan pool lama: urutan
 * relevansi segar menang, kandidat lama yang tidak ada di
 * hasil segar tetap jadi reserve di belakang (tidak dibuang
 * diam-diam), dedup per videoId/URL, cap [POOL_SIZE].
 */
fun mergeFeedPool(
    fresh: List<VideoItem>,
    old: List<VideoItem>
): List<VideoItem> {
    val seen = mutableSetOf<String>()
    val merged = mutableListOf<VideoItem>()
    for (video in fresh + old) {
        val key = videoIdOf(video.url) ?: video.url
        if (seen.add(key)) merged.add(video)
        if (merged.size >= FeedVariantLimits.POOL_SIZE) break
    }
    return merged
}

/**
 * Susun tampilan varian dari [pool] (urutan relevansi).
 * [previous] = keadaan sebelum refresh ini; [refreshCount]
 * nomor refresh yang sedang disusun (0 = pertama).
 * [fetchedAtMs] diisi pemanggil: waktu fetch pool ini, atau
 * waktu fetch lama bila refresh lokal tanpa jaringan.
 */
fun variantDisplay(
    pool: List<VideoItem>,
    previous: FeedVariantState,
    refreshCount: Int,
    sessionSeed: String,
    watchedIds: Set<String> = emptySet(),
    excludedIds: Set<String> = emptySet(),
    nowMs: Long,
    fetchedAtMs: Long,
    displaySize: Int = FeedVariantLimits.DISPLAY_SIZE
): FeedVariantResult {
    // Dedup + buang keras sudah ditonton / tidak-tertarik.
    val seen = mutableSetOf<String>()
    val candidates = pool.filter { video ->
        val id = videoIdOf(video.url)
        (id == null || (id !in watchedIds && id !in excludedIds)) &&
            seen.add(id ?: video.url)
    }.take(FeedVariantLimits.POOL_SIZE)

    data class Entry(
        val video: VideoItem,
        val id: String?,
        val rank: Int,
        val score: Double,
        val justShown: Boolean
    )

    val rotating = refreshCount > 0
    val entries = candidates.mapIndexed { index, video ->
        val id = videoIdOf(video.url)
        val factor = if (rotating && id != null) {
            shownPenaltyFactor(
                previous.shownAges[id],
                previous.shownAtMs[id],
                nowMs
            )
        } else {
            0.0
        }
        val jitter = if (rotating) {
            (variantJitter(
                id ?: video.url, refreshCount, sessionSeed
            ) - 0.5) * 2.0 * FeedVariantLimits.JITTER_BAND
        } else {
            0.0
        }
        Entry(
            video = video,
            id = id,
            rank = index,
            // Skor satuan peringkat: relevansi - penalti + jitter
            // pita. Jitter tidak pernah mengalahkan beda relevansi
            // besar; penalti menggeser yang baru tampil turun
            // sekitar satu layar, bukan membuangnya.
            score = -index.toDouble() -
                factor * FeedVariantLimits.SHOWN_PENALTY + jitter,
            justShown = factor >= 1.0
        )
    }

    // Yang baru tampil dilarang zona teratas SELAMA kandidat
    // lain cukup mengisi zona itu; pool tipis melonggarkan
    // sendiri (daftar tidak boleh kosong/kurang demi aturan).
    val freshEnough = entries.count { !it.justShown } >=
        FeedVariantLimits.PROTECTED_TOP
    val remaining = entries.toMutableList()
    val selected = mutableListOf<Entry>()
    while (selected.size < displaySize && remaining.isNotEmpty()) {
        val slot = selected.size
        val exploration = rotating &&
            slot in FeedVariantLimits.EXPLORATION_SLOTS
        // Slot eksplorasi: kandidat reserve (peringkat di luar
        // tampilan) terbaik; bila tidak ada, isi biasa.
        val explorationPool = if (exploration) {
            remaining.filter { it.rank >= displaySize }
        } else {
            emptyList()
        }
        val source = explorationPool.ifEmpty { remaining }
        var best: Entry? = null
        for (entry in source) {
            if (freshEnough && entry.justShown &&
                slot < FeedVariantLimits.PROTECTED_TOP
            ) {
                continue
            }
            val current = best
            if (current == null || entry.score > current.score ||
                (entry.score == current.score &&
                    entry.rank < current.rank)
            ) {
                best = entry
            }
        }
        // Slot eksplorasi kehabisan reserve yang boleh masuk
        // zona teratas: kembali ke sisa biasa yang boleh.
        // Larangan zona tidak pernah dilanggar fallback selama
        // kandidat lain cukup (freshEnough).
        val pick = best ?: remaining
            .filter {
                !(freshEnough && it.justShown &&
                    slot < FeedVariantLimits.PROTECTED_TOP)
            }
            .maxWithOrNull(
                compareBy<Entry> { it.score }.thenBy { -it.rank }
            ) ?: break
        remaining.remove(pick)
        selected.add(pick)
    }

    val display = selected.map { it.video }
    val displayIds = selected.mapNotNull { it.id }
    val topIds = displayIds.take(FeedVariantLimits.PROTECTED_TOP)
    val overlap = topIds.count { it in previous.prevTopIds }

    // Umur tampil: semua yang tercatat menua satu refresh,
    // yang masuk 20 teratas kali ini kembali 0. Entri tua
    // (>2 refresh) dibuang agar peta tetap kecil.
    val newAges = mutableMapOf<String, Int>()
    val newShownAt = mutableMapOf<String, Long>()
    for ((id, age) in previous.shownAges) {
        if (age + 1 <= 2) {
            newAges[id] = age + 1
            previous.shownAtMs[id]?.let { newShownAt[id] = it }
        }
    }
    for (id in displayIds.take(FeedVariantLimits.SHOWN_TOP)) {
        newAges[id] = 0
        newShownAt[id] = nowMs
    }

    // Pool menipis = reserve yang belum pernah tampil di zona
    // penalti tinggal sedikit, atau pool tidak lebih besar
    // dari tampilan. Umur pool dicek terpisah di
    // canRefreshLocally (TTL), di sini cukup isi pool.
    val unseenReserve = candidates.count { video ->
        val id = videoIdOf(video.url)
        id != null && id !in newAges && id !in displayIds
    }
    val needsFetch = candidates.size <= displaySize ||
        unseenReserve < FeedVariantLimits.MIN_UNSEEN_RESERVE

    val reserve = remaining
        .sortedWith(
            compareByDescending<Entry> { it.score }
                .thenBy { it.rank }
        )
        .map { it.video }
    return FeedVariantResult(
        display = display,
        reserve = reserve,
        state = FeedVariantState(
            pool = candidates,
            refreshCount = refreshCount,
            fetchedAtMs = fetchedAtMs,
            shownAges = newAges,
            shownAtMs = newShownAt,
            prevTopIds = topIds,
            needsFetch = needsFetch
        ),
        overlapTop10 = overlap
    )
}
