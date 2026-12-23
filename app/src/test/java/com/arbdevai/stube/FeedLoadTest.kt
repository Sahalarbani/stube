package com.arbdevai.stube

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedLoadTest {

    @Test
    fun `sumber lambat dibuang, yang cepat tetap dipakai`() = runBlocking {
        val startedAt = System.currentTimeMillis()
        val fast = async { delay(20); listOf("a", "b") }
        val slow = async { delay(10_000); listOf("c") }
        val done = collectPartial(listOf(fast, slow), deadlineMs = 300)
        assertEquals(listOf(listOf("a", "b")), done)
        assertTrue(System.currentTimeMillis() - startedAt < 2_000)
    }

    @Test
    fun `berhenti awal bila kandidat sudah cukup`() = runBlocking {
        val startedAt = System.currentTimeMillis()
        val enough = async { delay(20); List(30) { it } }
        val slow = async { delay(10_000); listOf(99) }
        // enough= wajib bernama: lambda terakhir kini onProgress.
        val done = collectPartial(
            listOf(enough, slow), deadlineMs = 10_000,
            enough = { results -> results.sumOf { it.size } >= 24 }
        )
        assertEquals(1, done.size)
        assertTrue(System.currentTimeMillis() - startedAt < 2_000)
    }

    @Test
    fun `semua gagal atau lambat menghasilkan kosong, bukan gantung`() =
        runBlocking {
            val slow = async<List<Int>> { delay(10_000); listOf(1) }
            val done = collectPartial(listOf(slow), deadlineMs = 200)
            assertTrue(done.isEmpty())
        }
}

class DiversifyPerfTest {
    @org.junit.Test
    fun `diversify antrean besar selesai cepat dan terbatas`() {
        val videos = (1..200).map { i ->
            VideoItem(
                url = "https://www.youtube.com/watch?v=vid$i",
                title = "DJ Lagu Nomor $i Salahkah Kita Remix Viral",
                uploader = "Channel ${i % 20}",
                durationSec = 240, viewCount = 1000, thumbnail = null
            )
        }
        val startedAt = System.currentTimeMillis()
        val queue = diversifyQueue(videos)
        val elapsed = System.currentTimeMillis() - startedAt
        org.junit.Assert.assertTrue(queue.size <= 40)
        org.junit.Assert.assertTrue("diversify ${elapsed}ms", elapsed < 2_000)
    }

    @Test
    fun `refresh hasil pencarian tetap pencarian sama`() {
        assertEquals("dj funkot", refreshSearchQuery(true, " dj funkot "))
        assertNull(refreshSearchQuery(false, "dj funkot"))
        assertNull(refreshSearchQuery(true, "  "))
    }
}
