package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashManifestTest {

    private fun video(
        height: Int, codec: String = "avc1.640028",
        mime: String = "video/mp4", fps: Int = 30,
        manifest: String? = null, xtags: String? = null
    ) = RawAdaptiveStream(
        itag = height, url = "https://x/v$height?a=1&b=2",
        isUrl = true, manifestUrl = manifest,
        deliveryMethod = "DASH", formatName = "MPEG_4",
        mimeType = mime, codec = codec, bitrate = height * 2000,
        width = height * 16 / 9, height = height, fps = fps,
        initStart = 0, initEnd = 739, indexStart = 740,
        indexEnd = 5000, contentLength = 10_000_000, xtags = xtags
    )

    private fun audio(
        bitrate: Int = 128_000, mime: String = "audio/mp4",
        codec: String = "mp4a.40.2"
    ) = RawAdaptiveStream(
        itag = 140, url = "https://x/a$bitrate", isUrl = true,
        manifestUrl = null, deliveryMethod = "DASH",
        formatName = "M4A", mimeType = mime, codec = codec,
        bitrate = bitrate, sampleRate = 44_100, audioChannels = 2,
        initStart = 0, initEnd = 599, indexStart = 600,
        indexEnd = 3000, contentLength = 5_000_000
    )

    private fun eligible(
        videos: List<RawAdaptiveStream>,
        audios: List<RawAdaptiveStream> = listOf(audio()),
        type: String = "VIDEO_STREAM", durationMs: Long = 240_000
    ) = DashManifest.evaluate(type, durationMs, videos, audios)

    @Test
    fun vodAvcMultiRepEligibleSatuKelompok() {
        val r = eligible(
            listOf(
                video(1080), video(720), video(360),
                video(720, codec = "vp09.00.31.08", mime = "video/webm"),
                video(480, codec = "av01.0.08M.08")
            )
        ) as DashEligibility.Eligible
        assertEquals("avc", r.metadata.codecFamily)
        assertEquals(listOf(360, 720, 1080), r.metadata.video.map { it.height })
        assertEquals(1, r.metadata.audio.size)
    }

    @Test
    fun livePostOtfDitolak() {
        val v = listOf(video(720), video(360))
        assertTrue(eligible(v, type = "LIVE_STREAM") is DashEligibility.Rejected)
        assertTrue(eligible(v, type = "POST_LIVE_STREAM") is DashEligibility.Rejected)
        val otf = listOf(
            video(720, xtags = "otf=1"), video(360, manifest = "https://x/mpd")
        )
        assertTrue(eligible(otf) is DashEligibility.Rejected)
    }

    @Test
    fun metadataTidakLengkapDitolak() {
        val rusak = video(720).copy(indexStart = -1)
        assertTrue(
            eligible(listOf(rusak, video(360))) is DashEligibility.Rejected
        )
        assertTrue(
            eligible(listOf(video(720), video(360)), audios = emptyList())
                is DashEligibility.Rejected
        )
        assertTrue(
            eligible(listOf(video(720), video(360)), durationMs = 0)
                is DashEligibility.Rejected
        )
    }

    @Test
    fun fps60DanCampurFpsTidakMasuk() {
        val r = eligible(
            listOf(video(1080, fps = 60), video(720), video(360, fps = 24))
        ) as DashEligibility.Rejected
        assertTrue(r.reason.isNotBlank())
    }

    @Test
    fun mpdSegmentBaseMultiRepEscapeUrl() {
        val meta = (eligible(
            listOf(video(1080), video(720), video(360)),
            listOf(audio(128_000), audio(64_000))
        ) as DashEligibility.Eligible).metadata
        val mpd = DashManifest.buildMpd(meta)!!
        assertTrue(mpd.contains("type=\"static\""))
        assertEquals(5, mpd.split("<Representation").size - 1)
        assertEquals(5, mpd.split("<SegmentBase").size - 1)
        assertTrue(mpd.contains("indexRange=\"740-5000\""))
        assertTrue(mpd.contains("<Initialization range=\"0-739\"/>"))
        assertTrue(mpd.contains("a=1&amp;b=2"))
        assertFalse(mpd.contains("vp09"))
    }

    @Test
    fun deliveryEksplisitDanHttpsSaja() {
        val ok = listOf(
            video(720).copy(deliveryMethod = "PROGRESSIVE_HTTP"),
            video(360)
        )
        assertTrue(eligible(ok) is DashEligibility.Eligible)
        for (d in listOf("HLS", "SS", "TORRENT", null, "SABR")) {
            val v = listOf(
                video(720).copy(deliveryMethod = d), video(360)
            )
            assertTrue(
                "delivery $d harus ditolak",
                eligible(v) is DashEligibility.Rejected
            )
        }
        val http = listOf(
            video(720).copy(url = "http://x/v720"), video(360)
        )
        assertTrue(eligible(http) is DashEligibility.Rejected)
    }

    @Test
    fun manualAdalahMaksimumBukanKunci() {
        val meta = (eligible(
            listOf(video(1080), video(720), video(360))
        ) as DashEligibility.Eligible).metadata
        val mpd720 = DashManifest.buildMpd(meta, maxHeight = 720)!!
        assertFalse(mpd720.contains("height=\"1080\""))
        // Di bawah maksimum tetap ada untuk adaptasi turun.
        assertTrue(mpd720.contains("height=\"720\""))
        assertTrue(mpd720.contains("height=\"360\""))
        assertNull(DashManifest.buildMpd(meta, maxHeight = 144))
    }
}
