package com.arbdevai.stube

/**
 * Logika murni keputusan playback (tanpa Android/player) agar bisa
 * di-unit-test di JVM. Dipakai PlaybackService + PlayerController.
 */
object PlaybackPolicy {
    const val MAX_ERROR_RETRIES = 3

    // Aksi custom command sesi media (tombol notifikasi/panel).
    const val ACTION_NEXT = "com.arbdevai.stube.action.NEXT"
    const val ACTION_PREVIOUS = "com.arbdevai.stube.action.PREVIOUS"
    const val ACTION_STOP = "com.arbdevai.stube.action.STOP"
    // Internal UI -> service: coba lagi manual, jatah retry direset.
    const val ACTION_RETRY = "com.arbdevai.stube.action.RETRY"

    enum class SessionAction { NEXT, PREVIOUS, STOP, RETRY, UNKNOWN }

    fun parseSessionAction(customAction: String?): SessionAction =
        when (customAction) {
            ACTION_NEXT -> SessionAction.NEXT
            ACTION_PREVIOUS -> SessionAction.PREVIOUS
            ACTION_STOP -> SessionAction.STOP
            ACTION_RETRY -> SessionAction.RETRY
            else -> SessionAction.UNKNOWN
        }

    /**
     * Error stream dicoba lagi terbatas hanya bila user memang
     * sedang ingin memutar; pause/stop tidak boleh dibangkitkan
     * retry. Jatah habis = error ditampilkan jujur.
     */
    fun shouldRetryError(retriesSoFar: Int, playWhenReady: Boolean): Boolean =
        playWhenReady && retriesSoFar < MAX_ERROR_RETRIES

    /** Jeda retry naik: percobaan ke-1 = 2 dtk, ke-2 = 4, ke-3 = 6. */
    fun retryDelayMs(retryAttempt: Int): Long =
        retryAttempt.coerceIn(1, MAX_ERROR_RETRIES) * 2_000L

    /**
     * Aplikasi digeser dari recent: service berhenti hanya bila
     * tidak sedang memutar. Sedang memutar = foreground service
     * + notifikasi media yang menjaga sesi tetap hidup.
     */
    fun shouldStopOnTaskRemoved(
        playWhenReady: Boolean,
        mediaItemCount: Int
    ): Boolean = !playWhenReady || mediaItemCount == 0

    /** POST_NOTIFICATIONS hanya ada di Android 13+ (API 33). */
    fun needsNotificationPermission(sdkInt: Int, granted: Boolean): Boolean =
        sdkInt >= 33 && !granted
}
