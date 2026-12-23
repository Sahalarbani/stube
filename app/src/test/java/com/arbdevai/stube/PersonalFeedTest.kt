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
        assertEquals("Sedang ramai", mixed[6].reason)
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
}
