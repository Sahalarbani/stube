package com.arbdevai.stube

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoOpenErrorTest {

    @Test
    fun unplayablePermanenPesanIndonesia() {
        // Persis pesan extractor di screenshot HP user.
        val failure = VideoOpenError.classify(
            "Got error UNPLAYABLE: " +
                "\"This video is not available\""
        )
        assertTrue(failure.permanent)
        assertTrue(failure.message.contains("tidak tersedia"))
        assertFalse(failure.message.contains("UNPLAYABLE"))
    }

    @Test
    fun privatDanUmurPermanen() {
        assertTrue(
            VideoOpenError.classify("This video is private")
                .permanent
        )
        assertTrue(
            VideoOpenError.classify(
                "Sign in to confirm your age"
            ).permanent
        )
    }

    @Test
    fun jaringanBukanPermanen() {
        val failure = VideoOpenError.classify(
            "Unable to resolve host www.youtube.com"
        )
        assertFalse(failure.permanent)
        assertTrue(failure.message.contains("Coba lagi"))
    }

    @Test
    fun pesanKosongBukanPermanen() {
        assertFalse(VideoOpenError.classify(null).permanent)
        assertFalse(VideoOpenError.classify("").permanent)
    }
}
