package com.arbdevai.stube

/**
 * Keputusan murni PiP + mode live (unit-testable, tanpa Android).
 *
 * PiP: toggle Pengaturan, DEFAULT NONAKTIF (keputusan user
 * 2026-12-25). Toggle mati = tidak pernah auto-PiP; background
 * audio lewat media service tetap jalan seperti sebelumnya.
 *
 * Mode live/background musik: saat nyala, ExoPlayer TIDAK
 * menangani audio focus (handleAudioFocus=false) sehingga
 * aplikasi lain (mis. TikTok live + mic) tidak mem-pause/
 * men-duck STube permanen, dan STube tidak merebut fokus/mic
 * dari aplikasi lain. Saat mati, perilaku sopan standar:
 * duck saat transient-can-duck, pause saat transient/permanen,
 * resume hanya sesudah transient.
 */
object PipPolicy {

    /** Batas rasio aspek PiP Android: 0,418410..2,390000. */
    const val MIN_RATIO = 0.418410f
    const val MAX_RATIO = 2.390000f

    /**
     * Boleh auto-PiP saat user keluar aplikasi? Hanya bila
     * toggle nyala, player expanded (permukaan video terlihat),
     * niat putar jalan, dan belum ended. Miniplayer = background
     * audio saja, tidak ada permukaan video untuk PiP.
     */
    fun shouldAutoPip(
        pipEnabled: Boolean,
        playerExpanded: Boolean,
        playWhenReady: Boolean,
        ended: Boolean,
        hasVideo: Boolean
    ): Boolean =
        pipEnabled && playerExpanded && playWhenReady &&
            !ended && hasVideo

    /**
     * Rasio aspek PiP dari ukuran video asli, dijepit ke batas
     * Android. Ukuran belum diketahui = 16:9 (mayoritas video).
     * Hasil pasangan bilangan bulat tereduksi untuk Rational.
     */
    fun aspectRatio(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 16 to 9
        val ratio = width.toFloat() / height.toFloat()
        return when {
            ratio > MAX_RATIO -> 239 to 100
            ratio < MIN_RATIO -> 209 to 500
            else -> {
                val g = gcd(width, height)
                (width / g) to (height / g)
            }
        }
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return if (x == 0) 1 else x
    }

    /**
     * ExoPlayer menangani audio focus hanya di mode normal.
     * Mode live: jangan pause permanen karena aplikasi lain,
     * jangan rebut mic/fokus.
     */
    fun handleAudioFocus(liveMode: Boolean): Boolean = !liveMode
}
