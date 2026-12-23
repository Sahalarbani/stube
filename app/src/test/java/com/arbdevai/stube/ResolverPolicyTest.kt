package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolverPolicyTest {

    private fun q(height: Int, audio: String? = "a") =
        QualityOption(height, "v$height", audio, "${height}p")

    private fun resolved(
        qualities: List<QualityOption>,
        progressive: List<QualityOption> = emptyList(),
        audio: String? = null
    ) = ResolvedVideo(
        url = "u", title = "t", uploader = "c", durationSec = 60,
        thumbnail = null, qualities = qualities, extractionMs = 1,
        progressiveQualities = progressive, bestAudioUrl = audio
    )

    @Test
    fun hanyaPenolakanUrlMasukTangga() {
        assertTrue(ResolverPolicy.isRejectedStream(403))
        assertTrue(ResolverPolicy.isRejectedStream(404))
        assertTrue(ResolverPolicy.isRejectedStream(410))
        assertFalse(ResolverPolicy.isRejectedStream(429))
        assertFalse(ResolverPolicy.isRejectedStream(500))
        assertFalse(ResolverPolicy.isRejectedStream(null))
    }

    @Test
    fun tanggaBerurutanDanBerhentiDiBatas() {
        assertEquals(
            ResolverPolicy.Step.FRESH_SAME,
            ResolverPolicy.nextStep(0)
        )
        assertEquals(
            ResolverPolicy.Step.FRESH_LOWER,
            ResolverPolicy.nextStep(1)
        )
        assertEquals(
            ResolverPolicy.Step.PROGRESSIVE,
            ResolverPolicy.nextStep(2)
        )
        assertEquals(
            ResolverPolicy.Step.AUDIO_ONLY,
            ResolverPolicy.nextStep(3)
        )
        // Anti-loop: jatah habis = null, error final jujur.
        assertNull(ResolverPolicy.nextStep(4))
        assertNull(ResolverPolicy.nextStep(99))
        // Pause UI biasa tidak memblokir tangga (v0.10.1):
        // nextStep tidak menerima playWhenReady; langkah
        // pertama tetap tersedia walau user pause.
    }

    @Test
    fun freshSameHormatiPreferensi() {
        val r = resolved(listOf(q(1080), q(720), q(360)))
        assertEquals(
            720,
            ResolverPolicy.pickForStep(
                ResolverPolicy.Step.FRESH_SAME, r, 720, 720
            )?.height
        )
    }

    @Test
    fun freshLowerDiBawahYangGagal() {
        val r = resolved(listOf(q(1080), q(720), q(480), q(360)))
        assertEquals(
            480,
            ResolverPolicy.pickForStep(
                ResolverPolicy.Step.FRESH_LOWER, r, 720, 720
            )?.height
        )
        // Sudah paling rendah: tidak ada langkah ini.
        assertNull(
            ResolverPolicy.pickForStep(
                ResolverPolicy.Step.FRESH_LOWER,
                resolved(listOf(q(144))), 720, 144
            )
        )
    }

    @Test
    fun progressiveDanAudioOnly() {
        val r = resolved(
            qualities = listOf(q(720)),
            progressive = listOf(q(720, null), q(360, null)),
            audio = "audio-url"
        )
        val prog = ResolverPolicy.pickForStep(
            ResolverPolicy.Step.PROGRESSIVE, r, 720, 720
        )
        assertEquals(720, prog?.height)
        assertNull(prog?.audioUrl)
        val audio = ResolverPolicy.pickForStep(
            ResolverPolicy.Step.AUDIO_ONLY, r, 720, 720
        )
        assertEquals(0, audio?.height)
        assertEquals("audio-url", audio?.videoUrl)
        // Format tidak tersedia = null, tangga lanjut.
        assertNull(
            ResolverPolicy.pickForStep(
                ResolverPolicy.Step.PROGRESSIVE,
                resolved(listOf(q(720))), 720, 720
            )
        )
        assertNull(
            ResolverPolicy.pickForStep(
                ResolverPolicy.Step.AUDIO_ONLY,
                resolved(listOf(q(720))), 720, 720
            )
        )
    }
}
