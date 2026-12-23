package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPolicyTest {

    @Test
    fun retryHanyaSaatInginMemutarDanJatahBelumHabis() {
        assertTrue(PlaybackPolicy.shouldRetryError(0, true))
        assertTrue(PlaybackPolicy.shouldRetryError(2, true))
        // Jatah maks 3: sesudah itu error final tampil jujur.
        assertFalse(PlaybackPolicy.shouldRetryError(3, true))
        assertFalse(PlaybackPolicy.shouldRetryError(4, true))
        // Pause/stop tidak boleh dibangkitkan retry.
        assertFalse(PlaybackPolicy.shouldRetryError(0, false))
    }

    @Test
    fun jedaRetryNaikTerbatas() {
        assertEquals(2_000L, PlaybackPolicy.retryDelayMs(1))
        assertEquals(4_000L, PlaybackPolicy.retryDelayMs(2))
        assertEquals(6_000L, PlaybackPolicy.retryDelayMs(3))
        assertEquals(6_000L, PlaybackPolicy.retryDelayMs(99))
        assertEquals(2_000L, PlaybackPolicy.retryDelayMs(0))
    }

    @Test
    fun taskRemovedBerhentiHanyaBilaTidakMemutar() {
        assertFalse(
            PlaybackPolicy.shouldStopOnTaskRemoved(true, 1)
        )
        assertTrue(
            PlaybackPolicy.shouldStopOnTaskRemoved(false, 1)
        )
        assertTrue(
            PlaybackPolicy.shouldStopOnTaskRemoved(true, 0)
        )
        assertTrue(
            PlaybackPolicy.shouldStopOnTaskRemoved(false, 0)
        )
    }

    @Test
    fun izinNotifikasiHanyaAndroid13KeAtas() {
        assertFalse(
            PlaybackPolicy.needsNotificationPermission(32, false)
        )
        assertTrue(
            PlaybackPolicy.needsNotificationPermission(33, false)
        )
        assertFalse(
            PlaybackPolicy.needsNotificationPermission(33, true)
        )
        assertFalse(
            PlaybackPolicy.needsNotificationPermission(36, true)
        )
    }

    @Test
    fun parseCustomCommandPanel() {
        assertEquals(
            PlaybackPolicy.SessionAction.NEXT,
            PlaybackPolicy.parseSessionAction(
                PlaybackPolicy.ACTION_NEXT
            )
        )
        assertEquals(
            PlaybackPolicy.SessionAction.PREVIOUS,
            PlaybackPolicy.parseSessionAction(
                PlaybackPolicy.ACTION_PREVIOUS
            )
        )
        assertEquals(
            PlaybackPolicy.SessionAction.STOP,
            PlaybackPolicy.parseSessionAction(
                PlaybackPolicy.ACTION_STOP
            )
        )
        assertEquals(
            PlaybackPolicy.SessionAction.RETRY,
            PlaybackPolicy.parseSessionAction(
                PlaybackPolicy.ACTION_RETRY
            )
        )
        assertEquals(
            PlaybackPolicy.SessionAction.UNKNOWN,
            PlaybackPolicy.parseSessionAction("aksi.asing")
        )
        assertEquals(
            PlaybackPolicy.SessionAction.UNKNOWN,
            PlaybackPolicy.parseSessionAction(null)
        )
    }
}
