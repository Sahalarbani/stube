package com.arbdevai.stube

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RelatedFetchTest {

    private fun item(id: String) = VideoItem(
        url = "https://www.youtube.com/watch?v=$id",
        title = "Lagu $id", uploader = "Artis",
        durationSec = 200, viewCount = 0, thumbnail = null
    )

    @Before
    fun bersih() = RelatedCache.clear()

    @Test
    fun `cache per video kena tanpa fetch, kedaluwarsa dibuang`() {
        RelatedCache.put("u1", listOf(item("a")), nowMs = 1_000)
        assertEquals(
            listOf(item("a")),
            RelatedCache.get("u1", nowMs = 2_000)
        )
        assertNull(
            RelatedCache.get(
                "u1",
                nowMs = 1_000 + RelatedLimits.CACHE_TTL_MS + 1
            )
        )
        assertNull(RelatedCache.get("tidak-ada"))
    }

    @Test
    fun `cache terbatas, yang tertua keluar`() {
        for (i in 1..RelatedLimits.CACHE_MAX + 5) {
            RelatedCache.put("u$i", listOf(item("v$i")), nowMs = i.toLong())
        }
        assertNull(RelatedCache.get("u1", nowMs = 100))
        assertTrue(
            RelatedCache.get(
                "u${RelatedLimits.CACHE_MAX + 5}", nowMs = 100
            ) != null
        )
    }

    @Test
    fun `gagal sekali lalu retry berhasil, masuk cache`() =
        runBlocking {
            var calls = 0
            val outcome = fetchRelatedFast(
                "u1", attemptMs = 1_000, gapMs = 1
            ) {
                calls++
                if (calls == 1) error("timeout")
                listOf(item("a"))
            }
            assertEquals(RelatedSource.NETWORK, outcome.source)
            assertEquals(2, outcome.attempts)
            assertEquals(listOf(item("a")), RelatedCache.get("u1"))
            // Panggilan berikut dari cache, tanpa fetch lagi.
            val cached = fetchRelatedFast(
                "u1", attemptMs = 1_000, gapMs = 1
            ) { error("tidak boleh fetch") }
            assertEquals(RelatedSource.CACHE, cached.source)
            assertEquals(0, cached.attempts)
        }

    @Test
    fun `timeout attempt pendek retry sekali lalu gagal jujur`() =
        runBlocking {
            val startedAt = System.currentTimeMillis()
            val outcome = fetchRelatedFast(
                "u1", attemptMs = 60, gapMs = 10
            ) {
                delay(10_000)
                listOf(item("a"))
            }
            assertEquals(RelatedSource.FAILED, outcome.source)
            assertEquals(2, outcome.attempts)
            assertTrue(outcome.items.isEmpty())
            assertTrue(
                System.currentTimeMillis() - startedAt < 2_000
            )
        }

    @Test
    fun `tenggat total memotong retry`() = runBlocking {
        val startedAt = System.currentTimeMillis()
        val outcome = fetchRelatedFast(
            "u1", attemptMs = 60, gapMs = 10,
            deadlineAtMs = startedAt + 90
        ) {
            delay(10_000)
            listOf(item("a"))
        }
        assertEquals(RelatedSource.FAILED, outcome.source)
        // Retry tidak jalan: tenggat tidak menyisakan jeda
        // + attempt berarti.
        assertEquals(1, outcome.attempts)
        assertTrue(System.currentTimeMillis() - startedAt < 1_000)
    }

    @Test
    fun `query benih artis dan inti judul`() {
        assertEquals(
            "Peter Paul and Mary 500 Miles",
            searchSeedQuery(
                "500 Miles - Peter, Paul and Mary (Lyrics)",
                "Peter Paul and Mary"
            )
        )
        assertEquals(
            "DJ Who Fvngis SAMPAI MENUTUP MATA",
            searchSeedQuery(
                "DJ SAMPAI MENUTUP MATA - ACHA SEPTRIASA " +
                    "(BOOTLEG REMIX)",
                "DJ Who Fvngis"
            )
        )
        assertNull(searchSeedQuery("", ""))
        assertEquals("Artis Saja", searchSeedQuery("", "Artis Saja"))
    }
}
