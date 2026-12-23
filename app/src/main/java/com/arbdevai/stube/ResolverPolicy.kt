package com.arbdevai.stube

/**
 * Tangga pemulihan stream ditolak/kedaluwarsa (HTTP 403/404/410,
 * kelas PoToken/URL basi), logika MURNI tanpa Android/player agar
 * bisa di-unit-test JVM. Service yang mengeksekusi; di sini hanya
 * keputusan langkah berikutnya + batas anti-loop.
 *
 * Urutan tangga (tiap langkah = re-resolve SEGAR dari extractor,
 * tidak pernah mengulang URL yang sama):
 * 1. FRESH_SAME  — stream segar, kualitas sesuai preferensi user.
 * 2. FRESH_LOWER — stream segar, kualitas di bawah yang gagal
 *    (format lebih ringan sering lolos penolakan per-format).
 * 3. PROGRESSIVE — stream segar video+audio menyatu (jalur
 *    berbeda dari video-only+audio terpisah).
 * 4. AUDIO_ONLY  — stream segar audio saja, pilihan terakhir agar
 *    lagu tetap bunyi daripada mati total.
 * Jatah habis = error final jujur + tombol Coba lagi manual
 * (manual mereset jatah, itu keputusan user, bukan loop otomatis).
 */
object ResolverPolicy {
    // Jatah = jumlah langkah tangga, satu sumber kebenaran.
    val MAX_RESOLVE_ATTEMPTS: Int get() = Step.entries.size

    enum class Step { FRESH_SAME, FRESH_LOWER, PROGRESSIVE, AUDIO_ONLY }

    /** Hanya penolakan/kedaluwarsa URL yang masuk tangga ini. */
    fun isRejectedStream(httpStatus: Int?): Boolean =
        httpStatus == 403 || httpStatus == 404 || httpStatus == 410

    /**
     * Langkah berikutnya atau null bila jatah habis. Pause UI
     * biasa TIDAK membatalkan/memblokir pemulihan (bukti HP
     * v0.10.0: pause di tengah tangga = error final
     * "percobaan ulang dibatalkan" walau jaringan kencang);
     * prepare hasil pemulihan menghormati playWhenReady,
     * jadi pause tetap pause, hanya stream-nya diperbaiki.
     * [attemptsSoFar] = langkah tangga yang sudah dicoba untuk
     * video ini sejak terakhir READY/ganti video/retry manual.
     */
    fun nextStep(attemptsSoFar: Int): Step? =
        Step.entries.getOrNull(attemptsSoFar)

    /**
     * Pilih kualitas untuk satu langkah dari hasil re-resolve segar.
     * Null = langkah ini tidak tersedia (mis. tidak ada progressive),
     * pemanggil lanjut langkah berikutnya tanpa membakar jatah
     * putar — tapi tetap terhitung satu percobaan tangga agar
     * tidak berputar selamanya di langkah yang sama.
     */
    fun pickForStep(
        step: Step,
        resolved: ResolvedVideo,
        preferredHeight: Int,
        failedHeight: Int
    ): QualityOption? = when (step) {
        Step.FRESH_SAME ->
            PlaybackPolicy.pickQuality(resolved.qualities, preferredHeight)
        Step.FRESH_LOWER -> {
            // Di bawah kualitas yang gagal; bila sudah paling
            // rendah, di bawah/sama 480. Tetap hormati preferensi
            // user sebagai batas atas.
            val cap = minOf(
                preferredHeight,
                if (failedHeight > 0) failedHeight - 1 else 480
            )
            if (cap <= 0) null
            else resolved.qualities
                .filter { it.height in 1..cap }
                .maxByOrNull { it.height }
        }
        Step.PROGRESSIVE ->
            PlaybackPolicy.pickQuality(
                resolved.progressiveQualities, preferredHeight
            )
        Step.AUDIO_ONLY -> resolved.bestAudioUrl?.let { audio ->
            QualityOption(
                height = 0,
                videoUrl = audio,
                audioUrl = null,
                label = "Audio"
            )
        }
    }
}
