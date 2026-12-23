package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Refresh varian Rilis B: pool reserve, penalti baru-tampil,
 * jitter deterministik, eksplorasi, flag fetch. Murni JVM.
 */
class FeedVariantTest {

    private val now = 1_700_000_000_000L

    private fun pool(count: Int): List<VideoItem> =
        (0 until count).map { i ->
            VideoItem(
                url = "https://www.youtube.com/watch?v=vid%08d"
                    .format(i),
                title = "Video Nomor $i Topik${i % 7}",
                uploader = "Channel ${i % 9}",
                durationSec = 300,
                viewCount = 1000,
                thumbnail = null
            )
        }

    private fun ids(videos: List<VideoItem>): List<String> =
        videos.mapNotNull { videoIdOf(it.url) }

    private fun firstDisplay(
        candidates: List<VideoItem>,
        watched: Set<String> = emptySet(),
        excluded: Set<String> = emptySet()
    ): FeedVariantResult = variantDisplay(
        pool = candidates,
        previous = FeedVariantState(),
        refreshCount = 0,
        sessionSeed = "sesi-uji",
        watchedIds = watched,
        excludedIds = excluded,
        nowMs = now,
        fetchedAtMs = now
    )

    private fun refresh(
        previous: FeedVariantResult,
        count: Int,
        atMs: Long = now + count * 60_000L
    ): FeedVariantResult = variantDisplay(
        pool = previous.state.pool,
        previous = previous.state,
        refreshCount = count,
        sessionSeed = "sesi-uji",
        nowMs = atMs,
        fetchedAtMs = previous.state.fetchedAtMs
    )

    @Test
    fun `tampil pertama urutan relevansi apa adanya`() {
        val candidates = pool(40)
        val result = firstDisplay(candidates)
        assertEquals(
            ids(candidates.take(20)), ids(result.display)
        )
        assertEquals(40, result.state.pool.size)
        assertFalse(result.state.needsFetch)
    }

    @Test
    fun `refresh kedua tidak identik dan overlap top10 rendah`() {
        val first = firstDisplay(pool(60))
        val second = refresh(first, 1)
        assertFalse(ids(first.display) == ids(second.display))
        // Plan: ~20 teratas sebelumnya tidak masuk 10 teratas
        // berikutnya selama pool cukup -> overlap 0.
        assertEquals(0, second.overlapTop10)
        val firstTop = ids(first.display).take(20).toSet()
        assertTrue(
            ids(second.display).take(10)
                .none { it in firstTop }
        )
    }

    @Test
    fun `id teratas turun dari zona atas sesudah refresh`() {
        val first = firstDisplay(pool(60))
        val topId = ids(first.display).first()
        val second = refresh(first, 1)
        val position = ids(second.display).indexOf(topId)
        assertTrue(
            "posisi $position harus di bawah 10 teratas",
            position >= 10
        )
    }

    @Test
    fun `inti relevansi tetap di 20 teratas sesudah refresh`() {
        val candidates = pool(60)
        val first = firstDisplay(candidates)
        val second = refresh(first, 1)
        val core = ids(candidates.take(10))
        val shown = ids(second.display).take(20).toSet()
        // Inti relevansi bertahan dominan di 20 pertama, tapi
        // tidak semuanya: 10 teratas lama dilarang 10 teratas
        // baru dan 2 slot eksplorasi reserve, jadi maksimal 9
        // dari 10 inti bisa masuk 20 pertama (bukti CI
        // 51356646288: 9/10 masuk, 1 jatuh karena jitter).
        val kept = core.count { it in shown }
        assertTrue(
            "inti relevansi hilang: ${core.filter { it !in shown }}",
            kept >= 8
        )
        assertTrue(core.take(5).all { it in shown })
    }

    @Test
    fun `sudah ditonton dan tidak tertarik tidak pernah tampil`() {
        val candidates = pool(40)
        val watched = setOf("vid00000000", "vid00000001")
        val excluded = setOf("vid00000002")
        val first = firstDisplay(candidates, watched, excluded)
        assertTrue(
            ids(first.display).none {
                it in watched || it in excluded
            }
        )
        val second = variantDisplay(
            pool = first.state.pool,
            previous = first.state,
            refreshCount = 1,
            sessionSeed = "sesi-uji",
            watchedIds = watched,
            excludedIds = excluded,
            nowMs = now + 60_000,
            fetchedAtMs = now
        )
        assertTrue(
            ids(second.display).none {
                it in watched || it in excluded
            }
        )
        // Pool tersimpan juga bersih dari keduanya.
        assertTrue(
            ids(second.state.pool).none {
                it in watched || it in excluded
            }
        )
    }

    @Test
    fun `seed dan refreshCount sama hasil sama persis`() {
        val first = firstDisplay(pool(60))
        val a = refresh(first, 1)
        val b = refresh(first, 1)
        assertEquals(ids(a.display), ids(b.display))
        assertEquals(a.state.shownAges, b.state.shownAges)
    }

    @Test
    fun `pool menipis menandai perlu fetch`() {
        // Pool tidak lebih besar dari tampilan: tidak ada reserve.
        val thin = firstDisplay(pool(20))
        assertTrue(thin.state.needsFetch)
        assertFalse(thin.state.canRefreshLocally(now))
        // Pool besar segar: refresh lokal boleh.
        val fat = firstDisplay(pool(60))
        assertTrue(fat.state.canRefreshLocally(now + 60_000))
        // Umur lewat TTL: fetch lagi walau pool besar.
        assertFalse(
            fat.state.canRefreshLocally(
                now + FeedVariantLimits.POOL_TTL_MS + 1
            )
        )
    }

    @Test
    fun `penalti meluruh sesudah beberapa refresh`() {
        var result = firstDisplay(pool(80))
        val topId = ids(result.display).first()
        // Refresh 1: turun dari 10 teratas.
        result = refresh(result, 1)
        assertTrue(ids(result.display).indexOf(topId) >= 10)
        // Refresh berikutnya penalti melemah; sesudah 3 refresh
        // faktor penalti habis sama sekali.
        assertEquals(
            0.0,
            shownPenaltyFactor(3, now, now + 60_000),
            0.0
        )
        assertTrue(
            shownPenaltyFactor(0, now, now) >
                shownPenaltyFactor(1, now, now)
        )
        assertTrue(
            shownPenaltyFactor(1, now, now) >
                shownPenaltyFactor(2, now, now)
        )
        // Lewat 30 menit faktor ikut meluruh.
        assertTrue(
            shownPenaltyFactor(
                0, now, now + FeedVariantLimits.POOL_TTL_MS + 1
            ) < shownPenaltyFactor(0, now, now)
        )
    }

    @Test
    fun `slot eksplorasi diisi kandidat reserve`() {
        val candidates = pool(60)
        val first = firstDisplay(candidates)
        val second = refresh(first, 1)
        val reserveIds = ids(candidates.drop(20)).toSet()
        for (slot in FeedVariantLimits.EXPLORATION_SLOTS) {
            assertTrue(
                "slot $slot bukan reserve: " +
                    ids(second.display)[slot],
                ids(second.display)[slot] in reserveIds
            )
        }
    }

    @Test
    fun `gabung pool segar menang reserve lama tetap ada`() {
        val old = pool(30)
        val fresh = pool(10).map {
            it.copy(title = it.title + " Segar")
        } + listOf(
            VideoItem(
                url = "https://www.youtube.com/watch?v=baru000001",
                title = "Video Baru",
                uploader = "Channel Baru",
                durationSec = 300,
                viewCount = 10,
                thumbnail = null
            )
        )
        val merged = mergeFeedPool(fresh, old)
        assertEquals(31, merged.size)
        assertTrue(merged.first().title.endsWith("Segar"))
        assertTrue(
            ids(merged).contains("vid00000029")
        )
    }

    @Test
    fun `benih dua jangkar tetap dua rotasi bergeser`() {
        val candidates = (0 until 8).toList()
        assertEquals(listOf(0, 1, 2, 3), rotateSeeds(candidates, 0))
        assertEquals(listOf(0, 1, 4, 5), rotateSeeds(candidates, 1))
        assertEquals(listOf(0, 1, 6, 7), rotateSeeds(candidates, 2))
        // Membungkus kembali, jangkar tidak pernah berubah.
        assertEquals(listOf(0, 1, 2, 3), rotateSeeds(candidates, 3))
        assertEquals(
            listOf(0, 1, 2),
            rotateSeeds(listOf(0, 1, 2), 5)
        )
    }

    @Test
    fun `reserve sisa pool untuk append scroll bukan regresi`() {
        val candidates = pool(60)
        val first = firstDisplay(candidates)
        // Tampil 20 + reserve 40 = seluruh pool, tanpa duplikat:
        // scroll lanjut bisa menambah sampai 60 seperti dulu.
        assertEquals(20, first.display.size)
        assertEquals(40, first.reserve.size)
        val all = ids(first.display) + ids(first.reserve)
        assertEquals(60, all.toSet().size)
        assertEquals(ids(candidates).toSet(), all.toSet())
        // Reserve pertama = relevansi berikutnya sesudah tampil.
        assertEquals(ids(candidates)[20], ids(first.reserve).first())
        val second = refresh(first, 1)
        assertEquals(20, second.display.size)
        assertEquals(40, second.reserve.size)
        assertTrue(
            ids(second.display).toSet()
                .intersect(ids(second.reserve).toSet()).isEmpty()
        )
    }
}
