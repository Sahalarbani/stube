package com.arbdevai.stube

import kotlin.math.ln
import kotlin.math.min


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
        val hardGatePass: Boolean,
        val leakGuard: Boolean,
        val source: String,
        val parts: QueueScoreParts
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

    fun scoreOf(
        candidate: QueueCandidate,
        core: Set<String>,
        variant: Boolean,
        leak: Boolean
    ): Triple<Double, Boolean, QueueScoreParts> {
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
        val relatedPart = weights.related *
            rankDecay(candidate.relatedRank)
        val closenessPart = weights.closeness * closeness
        val personalPart = weights.personal * (personalNorm +
            0.25 * rankDecay(candidate.personalRank))
        val trendingPart = weights.trending *
            rankDecay(candidate.trendingRank)
        // Daftar yang sedang dilihat user: bonus kecil agar
        // provisional nyambung, bukan penentu.
        var otherPart = 0.6 * rankDecay(candidate.listRank)
        var genrePenalty = 0.0
        var gatePenalty = 0.0
        var score = relatedPart + closenessPart + personalPart +
            trendingPart + otherPart
        // Genre/konteks: kandidat berpenanda kuat yang tidak ada
        // di konteks video sekarang dihukum keras per chip.
        // Related video sekarang dominan; selera personal DJ
        // tidak menyeret antrean saat konteks bukan DJ, dan
        // sebaliknya personal non-DJ tidak menyeret konteks DJ.
        val candidateMarkers = contextMarkers(video.title)
        val foreignMarkers = candidateMarkers - currentMarkers
        if (foreignMarkers.isNotEmpty()) {
            genrePenalty -= weights.genreMismatch
            score += genrePenalty
        }
        val personalOnly = candidate.personalRank >= 0 &&
            candidate.relatedRank < 0 && candidate.listRank < 0
        if (personalOnly) {
            // Tanpa bukti related/daftar yang dilihat, kandidat
            // personal harus melewati gerbang konteks dulu.
            gatePenalty -= weights.personalOnlyGate
            if (currentMarkers.isNotEmpty() &&
                candidateMarkers.intersect(currentMarkers).isEmpty()
            ) {
                gatePenalty -= weights.genreMismatch * 0.6
            }
            score += gatePenalty
        }
        // Durasi timpang: hukuman rasio mulus (lihat
        // durationMismatchPenalty), bukan tebing ambang yang
        // bisa dilewati 601 detik / 19 menit / 15 menit.
        val durationPenalty = -durationMismatchPenalty(
            context.current.durationSec, video.durationSec,
            context.mode
        )
        score += durationPenalty
        // Bocor durasi ekstrem: hukuman lunak semua mode;
        // Nyambung ditambah larangan 5 pertama di eligible().
        val leakPart = leakPenalty(context.mode, leak)
        score += leakPart
        // Mode Nyambung: kandidat tanpa bukti related dan tanpa
        // kedekatan judul/channel tidak boleh posisi atas hanya
        // karena personal/trending/daftar (provisional sebelum
        // related tiba adalah jalur bocornya).
        if (context.mode == QueueMode.CONNECTED &&
            candidate.relatedRank < 0 && closeness < 0.15
        ) {
            gatePenalty -= weights.personalOnlyGate
            score -= weights.personalOnlyGate
        }
        // Sinyal sesi: skip cepat menghukum cluster/channel sesi
        // ini kuat; tonton habis memberi bonus.
        if (channel.isNotBlank() && channel in session.skippedChannels) {
            score -= 3.0
            otherPart -= 3.0
        }
        if (session.skippedCores.any {
                coreSimilarity(core, it) >= 0.45
            }
        ) {
            score -= 4.0
            otherPart -= 4.0
        }
        if (channel.isNotBlank() && channel in session.completedChannels) {
            score += 1.0
            otherPart += 1.0
        }
        if (session.completedCores.any {
                coreSimilarity(core, it) >= 0.45
            }
        ) {
            score += 1.5
            otherPart += 1.5
        }
        if (video.isLive) {
            score -= 0.5
            otherPart -= 0.5
        }
        if (video.viewCount > 0) {
            val viewPart = min(0.3, ln(1.0 + video.viewCount) * 0.02)
            score += viewPart
            otherPart += viewPart
        }
        return Triple(
            score,
            foreignMarkers.isNotEmpty(),
            QueueScoreParts(
                related = relatedPart,
                closeness = closenessPart,
                personal = personalPart,
                trending = trendingPart,
                other = otherPart,
                genrePenalty = genrePenalty,
                gatePenalty = gatePenalty,
                durationPenalty = durationPenalty,
                leakPenalty = leakPart,
                total = score
            )
        )
    }

    fun entryOf(candidate: QueueCandidate, order: Int): Entry {
        val core = titleCoreTokens(candidate.video.title)
        val part = partNumber(candidate.video.title)
        val variant = isVariantOf(
            candidate.video.title, context.current.title
        )
        val leak = isExtremeDurationLeak(
            context.current, candidate.video
        )
        val (score, hasForeignMarker, parts) =
            scoreOf(candidate, core, variant, leak)
        val source = listOfNotNull(
            candidate.relatedRank.takeIf { it >= 0 }
                ?.let { "related#$it" },
            candidate.personalRank.takeIf { it >= 0 }
                ?.let { "personal#$it" },
            candidate.trendingRank.takeIf { it >= 0 }
                ?.let { "trending#$it" },
            candidate.listRank.takeIf { it >= 0 }
                ?.let { "daftar#$it" },
            candidate.searchRank.takeIf { it >= 0 }
                ?.let { "cari#$it" }
        ).joinToString("+").ifBlank { "tanpa-sumber" }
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
            hardGatePass = hardGatePass,
            leakGuard = leak,
            source = source,
            parts = parts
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
            // Guard bocor Nyambung berlaku juga untuk teratas
            // beku: yang kena tetap di pool, turun reserve/bawah.
            if (context.mode == QueueMode.CONNECTED &&
                fromPool.leakGuard &&
                selected.size < QueueLimits.VARIANT_MIN_INDEX
            ) {
                continue
            }
            pool.remove(fromPool)
            selected.add(fromPool)
        } else {
            val entry = entryOf(QueueCandidate(video), -1)
            if ((provisionalConnected && !entry.hardGatePass) ||
                (context.mode == QueueMode.CONNECTED &&
                    entry.leakGuard &&
                    selected.size < QueueLimits.VARIANT_MIN_INDEX)
            ) {
                pool.add(entry)
            } else {
                selected.add(entry)
            }
        }
    }
    val frozenCount = selected.size

    fun eligible(entry: Entry, level: Int): Boolean {
        // Guard bocor Nyambung: dilarang 5 pertama URUTAN PUTAR
        // di tingkat pelonggaran mana pun, termasuk reserve:
        // reserve di posisi 3 tetap autoplay ketiga (bukti CI
        // 51356646288, display ketat <5 lalu bocor masuk
        // reserve posisi <5).
        if (context.mode == QueueMode.CONNECTED &&
            entry.leakGuard &&
            selected.size < QueueLimits.VARIANT_MIN_INDEX
        ) {
            return false
        }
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
    fun fill(
        target: Int,
        level: Int,
        hardGateOnly: Boolean = false,
        desperateLeakToReserve: Boolean = false
    ): Int {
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
            // Pool habis total selain bocor: bocor boleh jadi
            // ekor reserve daripada autoplay kosong. Selama
            // kandidat non-bocor masih ada (walau terblokir
            // batas topik/artis level ini), jangan menyerah:
            // pelonggaran reserve akan mengambil mereka dulu
            // sampai 5 pertama terisi non-bocor.
            val desperate = if (best == null &&
                desperateLeakToReserve &&
                context.mode == QueueMode.CONNECTED &&
                pool.isNotEmpty() &&
                pool.all { it.leakGuard } &&
                (!hardGateOnly || pool.any { it.hardGatePass })
            ) {
                pool.filter { !hardGateOnly || it.hardGatePass }
                    .maxWithOrNull(
                        compareBy<Entry> { adjusted(it) }
                            .thenBy { -it.order }
                    )
            } else {
                null
            }
            val pick = best ?: desperate ?: break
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
        val heldEntries = pool.filter { !it.hardGatePass }
            .sortedByDescending { it.baseScore }
            .take(QueueLimits.RESERVE_SIZE)
        return QueueResult(
            display = selected.map { it.video },
            reserve = emptyList(),
            reserveRelaxation = 0,
            heldReserve = heldEntries.map { it.video },
            diagnostics = selected.mapIndexed { index, entry ->
                QueueDiagnostic(
                    entry.video.title, entry.source,
                    "tampil#$index", entry.leakGuard, entry.parts
                )
            } + heldEntries.mapIndexed { index, entry ->
                QueueDiagnostic(
                    entry.video.title, entry.source,
                    "ditahan#$index", entry.leakGuard, entry.parts
                )
            }
        )
    }

    // Reserve: isi ketat dulu sebanyak yang bisa. Pelonggaran
    // bertingkat HANYA saat terdesak (reserve ketat di bawah
    // batas minimum), berurutan channel -> artis/topik ->
    // varian lagu terakhir. Reserve belum penuh 20 bukan alasan
    // melonggarkan (bukti CI 51304311100: varian kedua lolos).
    val reserveTarget = displayCount + QueueLimits.RESERVE_SIZE
    fill(
        reserveTarget, level = 0,
        desperateLeakToReserve = true
    )
    var relaxationUsed = 0
    for (level in 1..3) {
        val reserveCount = selected.size - displayCount
        if (reserveCount >= QueueLimits.MIN_RESERVE_BEFORE_RELAX ||
            selected.size >= reserveTarget || pool.isEmpty()
        ) {
            break
        }
        val taken = fill(
            reserveTarget, level,
            desperateLeakToReserve = true
        )
        if (taken > 0 && level > relaxationUsed) relaxationUsed = level
    }

    val ordered = selected.map { it.video }
    return QueueResult(
        display = ordered.take(displayCount),
        reserve = ordered.drop(displayCount),
        reserveRelaxation = relaxationUsed,
        diagnostics = selected.mapIndexed { index, entry ->
            QueueDiagnostic(
                entry.video.title, entry.source,
                if (index < displayCount) {
                    "tampil#$index"
                } else {
                    "reserve#${index - displayCount}"
                },
                entry.leakGuard, entry.parts
            )
        }
    ).also {
        // frozenCount hanya penanda internal; teratas beku selalu
        // di awal display karena selected dimulai dari mereka.
        check(frozenCount <= it.display.size)
    }
}
