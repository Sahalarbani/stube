package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueueTest {

    private fun entry(id: String) = QueueEntry(
        url = "https://www.youtube.com/watch?v=$id",
        title = "Video $id",
        uploader = "Channel",
        thumbnail = null,
        durationSec = 180,
        viewCount = 0
    )

    @Test
    fun nextPrevAntreanServiceTanpaUi() {
        val queue = PlaybackQueue()
        queue.setCurrent(entry("a"))
        assertTrue(
            queue.syncUpcoming(
                entry("a").url,
                listOf(entry("b"), entry("c")),
                autoplay = true
            )
        )
        assertTrue(queue.hasNext)
        assertFalse(queue.hasPrevious)
        // Peek tidak memindahkan: resolve gagal tidak menelan
        // entri antrean.
        assertEquals(entry("b"), queue.peekNext())
        assertEquals(entry("a"), queue.current)
        assertEquals(entry("b"), queue.commitNext())
        assertEquals(entry("b"), queue.current)
        assertTrue(queue.hasPrevious)
        assertEquals(entry("a"), queue.peekPrevious())
        assertEquals(entry("a"), queue.commitPrevious())
        assertEquals(entry("a"), queue.current)
        // Sesudah prev, yang tadi diputar kembali jadi berikutnya.
        assertEquals(entry("b"), queue.peekNext())
    }

    @Test
    fun sinkronBasiDitolakDanDuplikatDibuang() {
        val queue = PlaybackQueue()
        queue.setCurrent(entry("a"))
        // Sinkron untuk video lama tidak menimpa antrean sekarang.
        assertFalse(
            queue.syncUpcoming(
                entry("lama").url, listOf(entry("b")), true
            )
        )
        assertFalse(queue.hasNext)
        assertTrue(
            queue.syncUpcoming(
                entry("a").url,
                listOf(entry("a"), entry("b"), entry("b")),
                autoplay = false
            )
        )
        assertEquals(listOf(entry("b")), queue.upcoming)
        assertFalse(queue.autoplay)
    }

    @Test
    fun itemBaruMeresetAntreanGantiKualitasTidak() {
        val queue = PlaybackQueue()
        queue.setCurrent(entry("a"))
        queue.syncUpcoming(
            entry("a").url, listOf(entry("b")), true
        )
        queue.commitNext()
        // Ganti kualitas video yang sama: antrean/history utuh.
        queue.setCurrent(entry("b").copy(title = "Video b 720p"))
        assertTrue(queue.hasPrevious)
        // Video baru dari UI: antrean lama tidak berlaku.
        queue.setCurrent(entry("z"))
        assertFalse(queue.hasNext)
        assertFalse(queue.hasPrevious)
        assertNull(queue.peekNext())
        assertNull(queue.commitNext())
        assertNull(queue.commitPrevious())
    }

    @Test
    fun dropNextHanyaKepalaAntreanYangCocok() {
        val queue = PlaybackQueue()
        queue.setCurrent(entry("a"))
        queue.syncUpcoming(
            entry("a").url,
            listOf(entry("b"), entry("c")),
            autoplay = true
        )
        // URL bukan kepala: tidak membuang apa pun.
        assertFalse(queue.dropNext(entry("c").url))
        assertEquals(entry("b"), queue.peekNext())
        // Kepala permanen gagal: dibuang, autoplay lanjut ke c.
        assertTrue(queue.dropNext(entry("b").url))
        assertEquals(entry("c"), queue.peekNext())
        assertEquals(entry("a"), queue.current)
    }

    @Test
    fun clearMengosongkanSemua() {
        val queue = PlaybackQueue()
        queue.setCurrent(entry("a"))
        queue.syncUpcoming(
            entry("a").url, listOf(entry("b")), true
        )
        queue.commitNext()
        queue.clear()
        assertNull(queue.current)
        assertFalse(queue.hasNext)
        assertFalse(queue.hasPrevious)
    }
}
