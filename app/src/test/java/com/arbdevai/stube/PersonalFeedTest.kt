package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalFeedTest {

    private val now = 1_700_000_000_000L

    private fun record(
        id: String,
        title: String,
        uploader: String,
        watchedSec: Long = 240,
        durationSec: Long = 300,
        completed: Int = 1,
        skips: Int = 0,
        lastAt: Long = now
    ) = WatchRecord(
        videoId = id,
        url = "https://www.youtube.com/watch?v=$id",
        title = title,
        uploader = uploader,
        thumbnail = null,
        durationSec = durationSec,
        lastPositionMs = 0,
        totalWatchedSec = watchedSec,
        playCount = 1,
        completedCount = completed,
        skipCount = skips,
        lastWatchedAt = lastAt,
        updatedAt = lastAt,
        dirty = true
    )

    private fun item(id: String, title: String, uploader: String) =
        VideoItem(
            url = "https://www.youtube.com/watch?v=$id",
            title = title,
            uploader = uploader,
            durationSec = 300,
            viewCount = 1000,
            thumbnail = null
        )

    @Test
    fun videoIdParsing() {
        assertEquals(
            "abcDEF123_-",
            videoIdOf("https://www.youtube.com/watch?v=abcDEF123_-&t=5")
        )
        assertEquals(
            "abcDEF123_-",
            videoIdOf("https://www.youtube.com/shorts/abcDEF123_-")
        )
        assertEquals(null, videoIdOf("https://example.com/x"))
    }

    @Test
    fun channelFavoritMenangDanSudahDitontonDisaring() {
        val history = listOf(
            record("aaaaaaaaaaa", "Slank - Terlalu Manis Lirik", "Slank"),
            record("bbbbbbbbbbb", "Slank - Ku Tak Bisa Lirik", "Slank")
        )
        val profile = buildTasteProfile(history, emptyList(), now)
        val ranked = rankCandidates(
            listOf(
                item("ccccccccccc", "Live Toto Macau Hari Ini", "Toto"),
                item("ddddddddddd", "Slank - Virus Lirik", "Slank"),
                item("aaaaaaaaaaa", "Slank - Terlalu Manis Lirik", "Slank")
            ),
            profile
        ) { null }
        assertEquals(2, ranked.size)
        assertEquals(
            "https://www.youtube.com/watch?v=ddddddddddd",
            ranked.first().url
        )
    }

    @Test
    fun skipCepatMenurunkanBobot() {
        val enjoyed = record("aaaaaaaaaaa", "Lagu A", "ChannelA")
        val skipped = record(
            "bbbbbbbbbbb", "Lagu B", "ChannelB",
            watchedSec = 5, completed = 0, skips = 3
        )
        assertTrue(watchWeight(enjoyed, now) > watchWeight(skipped, now))
    }

    @Test
    fun trendingDiselingiDanTidakDobel() {
        val profile = buildTasteProfile(
            listOf(record("aaaaaaaaaaa", "Slank Lirik", "Slank")),
            emptyList(), now
        )
        val personal = (1..6).map {
            item("personal$it", "Slank Lagu $it", "Slank")
        }
        val trending = listOf(
            item("trending001", "Berita Hari Ini", "News"),
            item("personal1", "Slank Lagu 1", "Slank")
        )
        val mixed = interleaveTrending(personal, trending, profile)
        assertEquals(7, mixed.size)
        // Eksplorasi tiap 4 (v0.8.0, lebih berani dari tiap 6).
        assertEquals("Sedang ramai", mixed[4].reason)
    }

    @Test
    fun mergeAmbilTerbesarDanPosisiTerbaru() {
        val local = record("aaaaaaaaaaa", "Judul", "Channel").copy(
            totalWatchedSec = 500, playCount = 3,
            lastPositionMs = 60_000, updatedAt = now
        )
        val remote = record("aaaaaaaaaaa", "Judul", "Channel").copy(
            totalWatchedSec = 300, playCount = 2,
            lastPositionMs = 120_000, updatedAt = now + 1000,
            dirty = false
        )
        val merged = mergeWatch(local, remote)
        assertEquals(500L, merged.totalWatchedSec)
        assertEquals(3, merged.playCount)
        assertEquals(120_000L, merged.lastPositionMs)
        assertTrue(merged.dirty)
        // Merge hasil dengan dirinya sendiri = bersih, tidak unggah lagi.
        val clean = mergeWatch(merged, merged.copy(dirty = false))
        assertTrue(!clean.dirty)
    }

    @Test
    fun payloadSyncPulangPergi() {
        val original = record("aaaaaaaaaaa", "Judul Lagu", "Channel")
        val restored = watchFromSyncMap(
            "aaaaaaaaaaa", original.toSyncMap()
        )
        assertEquals(original.title, restored?.title)
        assertEquals(original.totalWatchedSec, restored?.totalWatchedSec)
        assertTrue(syncQueryKey("slank lirik").none { it in ".#$[]/" })
    }

    @Test
    fun varianJudulSamaMenyusutMaksDuaDiAtas() {
        // Kasus nyata screenshot user 2026-12-23: semua varian
        // "DJ SALAHKAH KITA" memenuhi saran + Berikutnya.
        val history = listOf(
            record(
                "aaaaaaaaaaa",
                "DJ SALAHKAH KITA SOUND VIRAL TIK TOK", "RAFI INOCI"
            )
        )
        val profile = buildTasteProfile(history, emptyList(), now)
        val candidates = listOf(
            item(
                "bbbbbbbbbbb",
                "DJ FUNKOT SALAHKAH KITA CINTA TAK DAPAT DITEBAK",
                "DJ Hamda Fvnky"
            ),
            item(
                "ccccccccccc",
                "DJ SALAH KAH KITA FYP TIKTOK V2 BOOTLEG",
                "Imam Sidik"
            ),
            item(
                "ddddddddddd",
                "DJ SALAHKAH KITA ADAKAH YANG HILANG SLOW BASS",
                "CUTIE YETE"
            ),
            item(
                "eeeeeeeeeee",
                "BREAKBEAT SALAHKAH KITA CLASSIC", "Rizz Remixer"
            ),
            item("fffffffffff", "Slank - Terlalu Manis Lirik", "Slank"),
            item("ggggggggggg", "Iwan Fals - Bento Lirik", "Iwan Fals"),
            item("hhhhhhhhhhh", "Dewa 19 - Kangen Lirik", "Dewa 19")
        )
        val ranked = rankCandidates(candidates, profile) { null }
        val variantsInTop = ranked.take(5).count {
            titleSimilarity(it.title, "SALAHKAH KITA") >= 0.45 ||
                it.title.contains("SALAH", ignoreCase = true)
        }
        assertTrue(
            "varian di 5 teratas harus maks 2, dapat $variantsInTop: " +
                ranked.take(5).map { it.title },
            variantsInTop <= 2
        )
        // Antrean Berikutnya juga tidak boleh judul sama semua.
        val queue = diversifyQueue(candidates)
        val queueVariants = queue.take(5).count {
            it.title.contains("SALAH", ignoreCase = true)
        }
        assertTrue(queueVariants <= 2)
    }

    @Test
    fun autoplayLebihKecilDariManual() {
        val manual = record("aaaaaaaaaaa", "Lagu A", "ChannelA")
            .copy(manualPlays = 1, lastSource = "manual")
        val autoplay = record("bbbbbbbbbbb", "Lagu A", "ChannelA")
            .copy(autoplayPlays = 1, lastSource = "autoplay")
        assertTrue(watchWeight(manual, now) > watchWeight(autoplay, now))
        assertTrue(sourceFactor(autoplay) < sourceFactor(manual))
    }

    @Test
    fun tidakTertarikMenurunkanDanMembuang() {
        val history = listOf(
            record("aaaaaaaaaaa", "DJ Salahkah Kita", "RAFI INOCI")
        )
        val feedback = listOf(
            NotInterestedRecord(
                videoId = "bbbbbbbbbbb",
                title = "DJ Salahkah Kita Remix",
                uploader = "Channel Lain",
                createdAt = now
            )
        )
        val profile = buildTasteProfile(
            history, emptyList(), now, notInterested = feedback
        )
        val ranked = rankCandidates(
            listOf(
                item("bbbbbbbbbbb", "DJ Salahkah Kita Remix", "Channel Lain"),
                item("ccccccccccc", "Slank - Virus Lirik", "Slank")
            ),
            profile
        ) { null }
        assertEquals(1, ranked.size)
        assertEquals(
            "https://www.youtube.com/watch?v=ccccccccccc",
            ranked.first().url
        )
        // Topiknya ikut turun, bukan cuma videonya.
        assertTrue((profile.tokenWeights["salahkah"] ?: 0.0) < 0.0)
    }

    @Test
    fun impresiTanpaKetukMenurunkanSkor() {
        val history = listOf(
            record("aaaaaaaaaaa", "Slank - Terlalu Manis", "Slank")
        )
        val ignored = ImpressionRecord(
            videoId = "bbbbbbbbbbb", title = "Slank - Virus",
            uploader = "Slank", impressionCount = 6, clickCount = 0,
            lastImpressionAt = now
        )
        val profile = buildTasteProfile(
            history, emptyList(), now, impressions = listOf(ignored)
        )
        val video = item("bbbbbbbbbbb", "Slank - Virus", "Slank")
        val plain = buildTasteProfile(history, emptyList(), now)
        assertTrue(
            candidateScore(video, profile) <
                candidateScore(video, plain)
        )
    }

    @Test
    fun capBobotSatuLaguTidakMenguasai() {
        val heavy = record(
            "aaaaaaaaaaa", "DJ Salahkah Kita", "RAFI INOCI",
            watchedSec = 100_000, completed = 50
        ).copy(playCount = 50, replayCount = 50, manualPlays = 50)
        assertTrue(watchWeight(heavy, now) <= 4.0)
        val profile = buildTasteProfile(listOf(heavy), emptyList(), now)
        assertTrue(
            (profile.tokenWeights["salahkah"] ?: 0.0) <= 3.0
        )
        assertTrue(
            (profile.channelWeights["rafi inoci"] ?: 0.0) <= 4.0
        )
    }

    @Test
    fun batasPerChannel() {
        val history = listOf(
            record("aaaaaaaaaaa", "Slank - Terlalu Manis", "Slank")
        )
        val profile = buildTasteProfile(history, emptyList(), now)
        val candidates = (1..8).map {
            item(
                "slankvideo$it",
                "Slank Lagu Unik Kata$it Berbeda Sekali",
                "Slank"
            )
        } + listOf(
            item("lainvideo01", "Iwan Fals - Bento", "Iwan Fals"),
            item("lainvideo02", "Dewa 19 - Kangen", "Dewa 19"),
            item("lainvideo03", "Padi - Kasih Tak Sampai", "Padi"),
            item("lainvideo04", "Sheila On 7 - Dan", "Sheila On 7")
        )
        val ranked = rankCandidates(candidates, profile) { null }
        val slankInTop5 = ranked.take(5).count { it.uploader == "Slank" }
        assertTrue("Slank di 5 teratas maks 3, dapat $slankInTop5",
            slankInTop5 <= 3)
    }
}
