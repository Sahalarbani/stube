package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {

    private fun releaseJson(tag: String, assetName: String): String =
        """
        {
          "tag_name": "$tag",
          "assets": [
            {
              "name": "$assetName",
              "browser_download_url": "https://example.invalid/$assetName",
              "size": 38351156,
              "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            }
          ]
        }
        """.trimIndent()

    @Test
    fun `versi lebih baru dengan asset STube jadi Available`() {
        val result = Updater.parseRelease(
            releaseJson("v0.8.3", "STube-v0.8.3.apk"),
            localVersion = "0.8.1"
        )
        assertTrue(result is UpdateCheckResult.Available)
        val info = (result as UpdateCheckResult.Available).info
        assertEquals("0.8.3", info.version)
        assertEquals(38351156L, info.sizeBytes)
    }

    @Test
    fun `versi sama jadi UpToDate bukan popup`() {
        val result = Updater.parseRelease(
            releaseJson("v0.8.3", "STube-v0.8.3.apk"),
            localVersion = "0.8.3"
        )
        assertTrue(result is UpdateCheckResult.UpToDate)
    }

    @Test
    fun `asset tanpa prefix STube ditolak jujur`() {
        val result = Updater.parseRelease(
            releaseJson("v0.9.0", "app-release.apk"),
            localVersion = "0.8.1"
        )
        assertTrue(result is UpdateCheckResult.Failed)
    }

    @Test
    fun `json rusak jadi Failed bukan crash`() {
        val result = Updater.parseRelease("{bukan json", "0.8.1")
        assertTrue(result is UpdateCheckResult.Failed)
    }

    @Test
    fun `isNewer membandingkan per segmen`() {
        assertTrue(Updater.isNewer("0.8.3", "0.8.1"))
        assertTrue(Updater.isNewer("0.10.0", "0.9.9"))
        assertFalse(Updater.isNewer("0.8.1", "0.8.1"))
        assertFalse(Updater.isNewer("0.8.0", "0.8.1"))
    }

    @Test
    fun `digest sha256 asset terbaca`() {
        val result = Updater.parseRelease(
            releaseJson("v0.8.3", "STube-v0.8.3.apk"), "0.8.1"
        )
        val info = (result as UpdateCheckResult.Available).info
        assertEquals("a".repeat(64), info.sha256)
    }

    @Test
    fun `rencana potongan menutup seluruh file tanpa celah`() {
        val plan = DownloadChunks.plan(39_238_596L)
        assertEquals(4, plan.size)
        assertEquals(0L, plan.first().first)
        assertEquals(39_238_595L, plan.last().last)
        for (i in 1 until plan.size) {
            assertEquals(plan[i - 1].last + 1, plan[i].first)
        }
        assertEquals(
            39_238_596L,
            plan.sumOf { it.last - it.first + 1 }
        )
        assertTrue(DownloadChunks.plan(0L).isEmpty())
        assertEquals(4, DownloadChunks.plan(10L, 4).size)
        assertEquals(
            10L,
            DownloadChunks.plan(10L, 4)
                .sumOf { it.last - it.first + 1 }
        )
    }
}
