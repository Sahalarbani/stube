package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipPolicyTest {

    @Test
    fun toggleMatiTidakPernahAutoPip() {
        // Default nonaktif: keluar aplikasi = background audio.
        assertFalse(
            PipPolicy.shouldAutoPip(
                pipEnabled = false,
                playerExpanded = true,
                playWhenReady = true,
                ended = false,
                hasVideo = true
            )
        )
    }

    @Test
    fun toggleNyalaVideoMainAutoPip() {
        assertTrue(
            PipPolicy.shouldAutoPip(
                pipEnabled = true,
                playerExpanded = true,
                playWhenReady = true,
                ended = false,
                hasVideo = true
            )
        )
    }

    @Test
    fun pauseEndedMiniplayerTidakAutoPip() {
        assertFalse(
            PipPolicy.shouldAutoPip(true, true, false, false, true)
        )
        assertFalse(
            PipPolicy.shouldAutoPip(true, true, true, true, true)
        )
        // Miniplayer: tidak ada permukaan video.
        assertFalse(
            PipPolicy.shouldAutoPip(true, false, true, false, true)
        )
        assertFalse(
            PipPolicy.shouldAutoPip(true, true, true, false, false)
        )
    }

    @Test
    fun rasioAspekVideoAsliDijepitBatasAndroid() {
        assertEquals(16 to 9, PipPolicy.aspectRatio(1920, 1080))
        assertEquals(9 to 16, PipPolicy.aspectRatio(1080, 1920))
        assertEquals(4 to 3, PipPolicy.aspectRatio(640, 480))
        // Ultra-lebar dijepit 2,39; ultra-tinggi dijepit 0,418.
        assertEquals(239 to 100, PipPolicy.aspectRatio(3840, 800))
        assertEquals(209 to 500, PipPolicy.aspectRatio(600, 2400))
        // Belum diketahui = 16:9.
        assertEquals(16 to 9, PipPolicy.aspectRatio(0, 0))
    }

    @Test
    fun modeLiveTidakMenanganiAudioFocus() {
        assertFalse(PipPolicy.handleAudioFocus(liveMode = true))
        assertTrue(PipPolicy.handleAudioFocus(liveMode = false))
    }
}
