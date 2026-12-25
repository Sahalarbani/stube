package com.arbdevai.stube

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

/**
 * Logika murni keputusan playback (tanpa Android/player) agar bisa
 * di-unit-test di JVM. Hanya dua tanggung jawab: klasifikasi retry
 * error dan stop saat task dihapus. Parse custom command lama
 * (next/prev/stop/retry) dihapus: itu duplikasi perintah standar
 * Player (seekToNext/seekToPrevious/stop/prepare), lihat
 * PlaybackService.
 */
object PlaybackPolicy {
    const val MAX_ERROR_RETRIES = 3

    /**
     * Error yang layak dicoba lagi TANPA re-resolve: gangguan
     * jaringan sesaat. URL stream kedaluwarsa/ditolak (HTTP
     * 403/404/410, ERROR_CODE_IO_BAD_HTTP_STATUS) TIDAK diulang
     * dengan URL yang sama — mengulang hanya membakar data dan
     * baterai; pemulihannya tangga re-resolve segar terbatas di
     * ResolverPolicy/PlaybackService.startRecovery.
     * HTTP 408/429/5xx adalah transient sisi server, boleh retry.
     */
    fun isTransientError(errorCode: Int, httpStatus: Int?): Boolean =
        when (errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                httpStatus == 408 || httpStatus == 429 ||
                    (httpStatus != null && httpStatus in 500..599)
            else -> false
        }

    /**
     * Retry terbatas hanya untuk error transient. Pause UI
     * biasa tidak membatalkan/memblokir retry (v0.10.1):
     * prepare saat pause hanya memuat buffer, tidak memutar.
     * Yang membatalkan hanya stop/next/ganti video.
     * Jatah habis = error final jujur.
     * Counter direset service saat STATE_READY, ganti item, atau
     * retry manual user (prepare sesudah error final).
     */
    fun shouldRetryError(
        errorCode: Int,
        httpStatus: Int?,
        retriesSoFar: Int
    ): Boolean =
        retriesSoFar < MAX_ERROR_RETRIES &&
            isTransientError(errorCode, httpStatus)

    /** Jeda retry naik: percobaan ke-1 = 2 dtk, ke-2 = 4, ke-3 = 6. */
    fun retryDelayMs(retryAttempt: Int): Long =
        retryAttempt.coerceIn(1, MAX_ERROR_RETRIES) * 2_000L

    /**
     * Aplikasi digeser dari recent: service berhenti hanya bila
     * tidak sedang memutar. Sedang memutar = foreground service
     * + notifikasi media yang menjaga sesi tetap hidup.
     */
    /**
     * Kualitas terbesar di bawah/sama batas, tanpa mengasumsikan
     * urutan daftar extractor. Semua di atas batas = yang terkecil
     * (tetap bisa diputar). Daftar kosong = null, pemanggil wajib
     * menangani jujur, bukan crash last() pada daftar kosong.
     */
    fun pickQuality(
        qualities: List<QualityOption>,
        maxHeight: Int
    ): QualityOption? =
        qualities.filter { it.height <= maxHeight }
            .maxByOrNull { it.height }
            ?: qualities.minByOrNull { it.height }

    /**
     * Tinggi kunci manual DASH yang benar-benar ada di reps:
     * terbesar <= pilihan user, atau terkecil bila pilihan di
     * bawah semua reps. Mengunci tinggi yang tidak ada di MPD
     * (mis. 1080 hanya VP9, grup AVC maks 720) membuat selector
     * tanpa track video. 0 = tidak ada reps / tidak mengunci.
     */
    fun effectiveLockHeight(
        requestedHeight: Int,
        availableHeights: List<Int>
    ): Int {
        if (requestedHeight <= 0 || availableHeights.isEmpty()) {
            return 0
        }
        return availableHeights.filter { it <= requestedHeight }
            .maxOrNull()
            ?: availableHeights.minOrNull()
            ?: 0
    }

    /**
     * seekToPrevious standar pemutar musik: sudah jalan lebih dari
     * [PREVIOUS_RESTART_MS] = ulang lagu sekarang dari awal; baru
     * mulai = lompat ke lagu sebelumnya. Tanpa riwayat selalu
     * ulang dari awal.
     */
    const val PREVIOUS_RESTART_MS = 3_000L

    fun shouldRestartOnPrevious(
        positionMs: Long,
        hasPrevious: Boolean
    ): Boolean = !hasPrevious || positionMs > PREVIOUS_RESTART_MS

    /**
     * Auto turun kualitas NYATA saat buffering berkepanjangan
     * (bukti HP v0.9.4: buffering ~21 dtk tanpa 403/timeout,
     * cap dari waktu resolve saja tidak cukup). Hysteresis:
     * hanya TURUN satu tingkat per episode buffering, tidak
     * pernah naik lagi dalam video yang sama (cap monoton
     * disimpan service per item), lantai 240p. Manual tidak
     * pernah disentuh — pemanggil memeriksa preferensi Auto.
     * null = tidak turun (belum lama / sudah lantai / audio).
     */
    const val AUTO_DOWNGRADE_BUFFERING_MS = 10_000L

    fun autoDowngradeCap(
        currentHeight: Int,
        bufferingMs: Long
    ): Int? {
        if (bufferingMs < AUTO_DOWNGRADE_BUFFERING_MS) return null
        return when {
            currentHeight > 480 -> 480
            currentHeight > 360 -> 360
            currentHeight > 240 -> 240
            else -> null
        }
    }

    // R2 roxmax: buffering pendek berulang juga bukti jaringan
    // tidak sanggup. Akumulasi total dalam jendela geser 60 dtk;
    // segmen di luar jendela tidak dihitung (bukti lama basi).
    const val AUTO_BUFFERING_WINDOW_MS = 60_000L

    fun accumulatedBufferingMs(
        segments: List<Pair<Long, Long>>,
        ongoingSinceMs: Long,
        nowMs: Long
    ): Long {
        val windowStart = nowMs - AUTO_BUFFERING_WINDOW_MS
        var total = 0L
        for ((start, end) in segments) {
            val s = maxOf(start, windowStart)
            if (end > s) total += end - s
        }
        if (ongoingSinceMs > 0L) {
            total += nowMs - maxOf(ongoingSinceMs, windowStart)
        }
        return total.coerceAtLeast(0L)
    }

    // Cap sesi jaringan (keputusan desain R1): cap yang terbukti
    // sanggup tidak dibuang total tiap video (video berikut 720p
    // buffering 10 dtk lagi), tapi meluruh naik satu tingkat per
    // 3 menit sejak diterapkan; 720 adalah anak tangga cap
    // terakhir, satu tingkat di atasnya cap habis (0 = tanpa
    // batas). Manual tidak pernah memakai cap ini.
    const val AUTO_SESSION_CAP_DECAY_MS = 180_000L

    fun decayedSessionCap(capHeight: Int, ageMs: Long): Int {
        if (capHeight <= 0) return 0
        val rungs = listOf(240, 360, 480, 720)
        var idx = rungs.indexOfFirst { capHeight <= it }
        if (idx < 0) return 0
        idx += (ageMs.coerceAtLeast(0L) /
            AUTO_SESSION_CAP_DECAY_MS).toInt()
        if (idx >= rungs.size) return 0
        return rungs[idx]
    }

    fun effectiveAutoCap(
        preferredHeight: Int,
        sessionCapHeight: Int
    ): Int =
        if (sessionCapHeight in 1 until preferredHeight) {
            sessionCapHeight
        } else {
            preferredHeight
        }

    /**
     * Cap Auto SATU sumber untuk jalur UI, setAutoQuality, dan
     * transisi antrean service: kecepatan resolve memberi cap
     * awal, cap sesi jaringan yang sudah meluruh membatasinya.
     * Kembali ke Auto tidak boleh melampaui bukti jaringan
     * hanya karena resolve kali ini cepat.
     */
    fun autoCapForResolve(
        extractionMs: Long,
        decayedSessionCapHeight: Int
    ): Int {
        val fromResolve = when {
            extractionMs in 1..1_500 -> 720
            extractionMs > 4_000 -> 360
            else -> 480
        }
        return effectiveAutoCap(
            fromResolve, decayedSessionCapHeight
        )
    }

    /**
     * Jatah fallback DASH direset saat URL berubah ATAU item
     * DASH baru dipasang eksplisit (putar ulang video sama
     * sesudah fallback/gagal kedua). Item progressive hasil
     * fallback/recovery URL sama TIDAK mereset: itu justru
     * bukti jatah sudah terpakai. Stop mereset di service.
     */
    fun shouldResetDashFallback(
        previousUrl: String?,
        url: String,
        itemIsDash: Boolean
    ): Boolean = previousUrl != url || itemIsDash

    /**
     * Tangga resolver SELALU progressive, termasuk FRESH_SAME:
     * stream segar bukan alasan kembali ke DASH yang baru
     * gagal/ditolak dalam video ini (anti-loop DASH).
     */
    fun recoveryUseDash(step: ResolverPolicy.Step): Boolean =
        false

    /**
     * Fallback DASH -> progressive SEKALI per video, posisi
     * dipertahankan pemanggil, tidak loop: sesudah fallback
     * item progressive (isDash=false) dan tangga resolver
     * yang menjaga batasnya. Error transient jaringan tidak
     * membuang DASH (retry prepare biasa); penolakan HTTP
     * 403/404/410 masuk tangga resolver yang memang
     * progressive, jadi di sini hanya error non-transient
     * lain (parser/decoder/segment) yang memicu fallback.
     */
    fun shouldFallbackFromDash(
        isDash: Boolean,
        alreadyFellBack: Boolean,
        errorCode: Int,
        httpStatus: Int?
    ): Boolean =
        isDash && !alreadyFellBack &&
            !isTransientError(errorCode, httpStatus) &&
            httpStatus !in setOf(403, 404, 410)

    /**
     * Nama alasan onPlayWhenReadyChanged untuk log: pause dari
     * UI (USER_REQUEST) vs audio focus/noisy/remote harus bisa
     * dibedakan dari log HP, bukan ditebak. Nilai mentah tetap
     * di-log pemanggil di samping nama ini.
     */
    fun playWhenReadyReasonName(reason: Int): String = when (reason) {
        Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST ->
            "USER_REQUEST"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ->
            "AUDIO_FOCUS_LOSS"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY ->
            "AUDIO_BECOMING_NOISY"
        Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "REMOTE"
        Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM ->
            "END_OF_MEDIA_ITEM"
        Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG ->
            "SUPPRESSED_TOO_LONG"
        else -> "UNKNOWN"
    }

    enum class ManualRetryAction {
        // Pemulihan/retry untuk item yang sama sedang jalan:
        // Coba lagi diabaikan, tangga TIDAK direset dan
        // prepare tidak diulang di tengah jalan.
        IGNORE_RECOVERY_RUNNING,
        // Error final stream ditolak: tangga segar dari awal.
        START_FRESH_LADDER,
        // Bukan keduanya (item baru / error lain): prepare biasa.
        PREPARE
    }

    fun manualRetryAction(
        recoveryActive: Boolean,
        hasFinalError: Boolean,
        rejectedHttp: Int?,
        sameItem: Boolean
    ): ManualRetryAction = when {
        recoveryActive && sameItem ->
            ManualRetryAction.IGNORE_RECOVERY_RUNNING
        hasFinalError && rejectedHttp != null && sameItem ->
            ManualRetryAction.START_FRESH_LADDER
        else -> ManualRetryAction.PREPARE
    }

    /**
     * Latch pemulihan hanya dibersihkan return dini yang
     * generasinya masih pemilik terkini. Generasi lama yang
     * basi karena pemulihan baru mengambil alih tidak boleh
     * menghapus retryPending/status pemilik baru.
     */
    fun shouldClearRecoveryLatch(
        ownerGeneration: Int,
        currentGeneration: Int
    ): Boolean = ownerGeneration == currentGeneration

    fun shouldStopOnTaskRemoved(
        playWhenReady: Boolean,
        mediaItemCount: Int
    ): Boolean = !playWhenReady || mediaItemCount == 0
}
