package com.arbdevai.stube

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
        val done = collectPartial(
            listOf(enough, slow), deadlineMs = 10_000
        ) { results -> results.sumOf { it.size } >= 24 }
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
