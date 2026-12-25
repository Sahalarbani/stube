package com.arbdevai.stube

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPolicyTest {

    @Test
    fun retryHanyaErrorTransientPauseTidakMemblokir() {
        val network =
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        assertTrue(PlaybackPolicy.shouldRetryError(network, null, 0))
        assertTrue(PlaybackPolicy.shouldRetryError(network, null, 2))
        // Jatah maks 3: sesudah itu error final tampil jujur.
        assertFalse(
            PlaybackPolicy.shouldRetryError(network, null, 3)
        )
        // Pause UI biasa tidak memblokir retry (v0.10.1):
        // prepare saat pause hanya memuat buffer. Keputusan
        // ini tidak lagi menerima playWhenReady sama sekali.
        assertTrue(
            PlaybackPolicy.shouldRetryError(
                PlaybackException
                    .ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                null, 0
            )
        )
        assertTrue(
            PlaybackPolicy.shouldRetryError(
                PlaybackException.ERROR_CODE_TIMEOUT, null, 0
            )
        )
    }

    @Test
    fun url403KedaluwarsaTidakDiulangTanpaReResolve() {
        val badHttp =
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        // 403/404/410 = stream ditolak/kedaluwarsa: URL yang sama
        // tidak akan sembuh dengan diulang.
        assertFalse(
            PlaybackPolicy.shouldRetryError(badHttp, 403, 0)
        )
        assertFalse(
            PlaybackPolicy.shouldRetryError(badHttp, 404, 0)
        )
        assertFalse(
            PlaybackPolicy.shouldRetryError(badHttp, 410, 0)
        )
        assertFalse(
            PlaybackPolicy.shouldRetryError(badHttp, null, 0)
        )
        // 408/429/5xx transient sisi server: boleh retry terbatas.
        assertTrue(
            PlaybackPolicy.shouldRetryError(badHttp, 408, 0)
        )
        assertTrue(
            PlaybackPolicy.shouldRetryError(badHttp, 429, 0)
        )
        assertTrue(
            PlaybackPolicy.shouldRetryError(badHttp, 503, 0)
        )
        // Error non-transient lain tidak diulang.
        assertFalse(
            PlaybackPolicy.shouldRetryError(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                null, 0
            )
        )
        assertFalse(
            PlaybackPolicy.shouldRetryError(
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                null, 0
            )
        )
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
    fun kualitasTerbesarDiBawahBatasTanpaAsumsiUrutan() {
        fun q(height: Int) =
            QualityOption(height, "u$height", null, "${height}p")
        // Urutan acak dari extractor tidak boleh mengubah pilihan.
        val acak = listOf(q(360), q(1080), q(144), q(720), q(480))
        assertEquals(720, PlaybackPolicy.pickQuality(acak, 720)?.height)
        assertEquals(480, PlaybackPolicy.pickQuality(acak, 540)?.height)
        // Semua di atas batas: terkecil, tetap bisa diputar.
        assertEquals(
            1080,
            PlaybackPolicy.pickQuality(listOf(q(2160), q(1080)), 720)
                ?.height
        )
        // Daftar kosong dijaga: null, bukan crash.
        assertNull(PlaybackPolicy.pickQuality(emptyList(), 720))
    }

    @Test
    fun kunciManualKeRepYangAda() {
        val reps = listOf(144, 240, 360, 480, 720, 1080)
        // Pilihan persis ada: kunci persis itu (bukti HP manual
        // 1080 aktual tetap 720 karena dulu hanya maksimum).
        assertEquals(
            1080,
            PlaybackPolicy.effectiveLockHeight(1080, reps)
        )
        assertEquals(
            720,
            PlaybackPolicy.effectiveLockHeight(720, reps)
        )
        // Pilihan tidak ada di grup codec MPD: turun ke rep
        // terbesar di bawahnya, bukan kunci tanpa track.
        assertEquals(
            720,
            PlaybackPolicy.effectiveLockHeight(
                1080, listOf(144, 360, 720)
            )
        )
        assertEquals(
            144,
            PlaybackPolicy.effectiveLockHeight(100, reps)
        )
        assertEquals(
            0,
            PlaybackPolicy.effectiveLockHeight(720, emptyList())
        )
    }

    @Test
    fun previousUlangDuluBaruLompat() {
        // Sudah jalan >3 detik: ulang lagu sekarang.
        assertTrue(
            PlaybackPolicy.shouldRestartOnPrevious(30_000, true)
        )
        // Baru mulai: lompat lagu sebelumnya.
        assertFalse(
            PlaybackPolicy.shouldRestartOnPrevious(1_000, true)
        )
        assertFalse(
            PlaybackPolicy.shouldRestartOnPrevious(3_000, true)
        )
        // Tanpa riwayat selalu ulang dari awal.
        assertTrue(
            PlaybackPolicy.shouldRestartOnPrevious(0, false)
        )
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
    fun autoTurunKualitasSaatBufferingLamaDenganHysteresis() {
        // Buffering singkat: tidak turun (anti naik-turun).
        assertEquals(
            null, PlaybackPolicy.autoDowngradeCap(720, 9_999)
        )
        // Bukti HP: ~21 dtk buffering di 720p -> turun 480p.
        assertEquals(
            480, PlaybackPolicy.autoDowngradeCap(720, 21_000)
        )
        // Episode berikutnya turun lagi satu tingkat saja.
        assertEquals(
            360, PlaybackPolicy.autoDowngradeCap(480, 15_000)
        )
        assertEquals(
            240, PlaybackPolicy.autoDowngradeCap(360, 15_000)
        )
        // Lantai: 240p/audio tidak turun lagi.
        assertEquals(
            null, PlaybackPolicy.autoDowngradeCap(240, 60_000)
        )
        assertEquals(
            null, PlaybackPolicy.autoDowngradeCap(0, 60_000)
        )
    }

    @Test
    fun akumulasiBufferingPendekBerulangDalamJendela60Detik() {
        val now = 100_000L
        // Tiga episode pendek 4+3 dtk selesai + 3 dtk berjalan
        // = 10 dtk: harus memicu walau tidak ada episode 10 dtk.
        val segments = listOf(
            60_000L to 64_000L,
            80_000L to 83_000L
        )
        assertEquals(
            10_000L,
            PlaybackPolicy.accumulatedBufferingMs(
                segments, 97_000L, now
            )
        )
        // Segmen di luar jendela 60 dtk tidak dihitung.
        assertEquals(
            3_000L,
            PlaybackPolicy.accumulatedBufferingMs(
                listOf(0L to 30_000L), 97_000L, now
            )
        )
        // Tanpa episode berjalan hanya segmen selesai.
        assertEquals(
            7_000L,
            PlaybackPolicy.accumulatedBufferingMs(
                segments, 0L, now
            )
        )
    }

    @Test
    fun capSesiJaringanMeluruhNaikPerTigaMenit() {
        // Segar: cap penuh berlaku video berikutnya.
        assertEquals(
            360, PlaybackPolicy.decayedSessionCap(360, 0)
        )
        assertEquals(
            360,
            PlaybackPolicy.decayedSessionCap(360, 179_999)
        )
        // 3 menit: naik satu tingkat; 6 menit: dua tingkat.
        assertEquals(
            480,
            PlaybackPolicy.decayedSessionCap(360, 180_000)
        )
        assertEquals(
            720,
            PlaybackPolicy.decayedSessionCap(360, 360_000)
        )
        assertEquals(
            0,
            PlaybackPolicy.decayedSessionCap(360, 540_000)
        )
        // Catatan merge roxmax: 480 naik ke 720 dulu sesudah
        // 3 menit, bukan lompat tanpa batas; 6 menit baru habis.
        assertEquals(
            480, PlaybackPolicy.decayedSessionCap(480, 0)
        )
        assertEquals(
            720,
            PlaybackPolicy.decayedSessionCap(480, 180_000)
        )
        assertEquals(
            0,
            PlaybackPolicy.decayedSessionCap(480, 360_000)
        )
        assertEquals(
            0, PlaybackPolicy.decayedSessionCap(0, 0)
        )
        // Cap sesi membatasi cap awal Auto, tidak menaikkan.
        assertEquals(
            360, PlaybackPolicy.effectiveAutoCap(720, 360)
        )
        assertEquals(
            480, PlaybackPolicy.effectiveAutoCap(480, 720)
        )
        assertEquals(
            720, PlaybackPolicy.effectiveAutoCap(720, 0)
        )
    }

    @Test
    fun fallbackDashSekaliTidakLoop() {
        val parsing =
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
        // DASH gagal parser: fallback progressive sekali.
        assertTrue(
            PlaybackPolicy.shouldFallbackFromDash(
                true, false, parsing, null
            )
        )
        // Sudah fallback: tidak loop.
        assertFalse(
            PlaybackPolicy.shouldFallbackFromDash(
                true, true, parsing, null
            )
        )
        // Progressive: tidak ada yang di-fallback-kan.
        assertFalse(
            PlaybackPolicy.shouldFallbackFromDash(
                false, false, parsing, null
            )
        )
        // Pause tidak memblokir fallback (v0.10.1): stream
        // diperbaiki, pemutaran tetap pause. Keputusan ini
        // tidak lagi menerima playWhenReady.
        // Transient jaringan: retry biasa, DASH dipertahankan.
        assertFalse(
            PlaybackPolicy.shouldFallbackFromDash(
                true, false,
                PlaybackException
                    .ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                null
            )
        )
        // 403 masuk tangga resolver progressive, bukan jalur ini.
        assertFalse(
            PlaybackPolicy.shouldFallbackFromDash(
                true, false,
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                403
            )
        )
    }

    @Test
    fun konfirmasiRoxmaxDash2() {
        // 1) Semua langkah tangga termasuk FRESH_SAME
        // progressive, tidak kembali ke DASH.
        for (step in ResolverPolicy.Step.entries) {
            assertFalse(PlaybackPolicy.recoveryUseDash(step))
        }
        // 2) Reset jatah fallback: URL berubah ya, putar
        // ulang DASH video sama ya, item progressive hasil
        // fallback URL sama tidak.
        assertTrue(
            PlaybackPolicy.shouldResetDashFallback(
                "a", "b", false
            )
        )
        assertTrue(
            PlaybackPolicy.shouldResetDashFallback(
                "a", "a", true
            )
        )
        assertFalse(
            PlaybackPolicy.shouldResetDashFallback(
                "a", "a", false
            )
        )
        // 3) Cap Auto satu rumus: resolve cepat tidak
        // melampaui cap sesi meluruh; sesi habis = cap
        // resolve; resolve lambat tetap rendah.
        assertEquals(
            360, PlaybackPolicy.autoCapForResolve(500, 360)
        )
        assertEquals(
            720, PlaybackPolicy.autoCapForResolve(500, 0)
        )
        assertEquals(
            480, PlaybackPolicy.autoCapForResolve(2_000, 0)
        )
        assertEquals(
            360, PlaybackPolicy.autoCapForResolve(9_000, 720)
        )
    }

    @Test
    fun cobaLagiSaatPemulihanJalanTidakResetTangga() {
        // Pemulihan item sama jalan: abaikan, jangan reset.
        assertEquals(
            PlaybackPolicy.ManualRetryAction
                .IGNORE_RECOVERY_RUNNING,
            PlaybackPolicy.manualRetryAction(
                recoveryActive = true, hasFinalError = false,
                rejectedHttp = 403, sameItem = true
            )
        )
        // Walau error final lama masih tercatat, pemulihan
        // yang jalan menang.
        assertEquals(
            PlaybackPolicy.ManualRetryAction
                .IGNORE_RECOVERY_RUNNING,
            PlaybackPolicy.manualRetryAction(
                recoveryActive = true, hasFinalError = true,
                rejectedHttp = 403, sameItem = true
            )
        )
        // Error final tanpa pemulihan: tangga segar.
        assertEquals(
            PlaybackPolicy.ManualRetryAction.START_FRESH_LADDER,
            PlaybackPolicy.manualRetryAction(
                recoveryActive = false, hasFinalError = true,
                rejectedHttp = 403, sameItem = true
            )
        )
        // Item baru dari UI tidak pernah diabaikan.
        assertEquals(
            PlaybackPolicy.ManualRetryAction.PREPARE,
            PlaybackPolicy.manualRetryAction(
                recoveryActive = true, hasFinalError = true,
                rejectedHttp = 403, sameItem = false
            )
        )
        // Error bukan penolakan stream: prepare biasa.
        assertEquals(
            PlaybackPolicy.ManualRetryAction.PREPARE,
            PlaybackPolicy.manualRetryAction(
                recoveryActive = false, hasFinalError = true,
                rejectedHttp = null, sameItem = true
            )
        )
    }

    @Test
    fun namaAlasanPlayWhenReadyUntukLog() {
        assertEquals(
            "USER_REQUEST",
            PlaybackPolicy.playWhenReadyReasonName(
                androidx.media3.common.Player
                    .PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
            )
        )
        assertEquals(
            "AUDIO_FOCUS_LOSS",
            PlaybackPolicy.playWhenReadyReasonName(
                androidx.media3.common.Player
                    .PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
            )
        )
        assertEquals(
            "UNKNOWN",
            PlaybackPolicy.playWhenReadyReasonName(999)
        )
    }

    @Test
    fun latchPemulihanHanyaDibersihkanPemilikGenerasi() {
        // Return dini (stopping/URL basi) generasi terkini:
        // latch retryPending/status wajib dibersihkan.
        assertTrue(
            PlaybackPolicy.shouldClearRecoveryLatch(3, 3)
        )
        // Generasi lama basi karena pemulihan baru mengambil
        // alih: tidak boleh menghapus latch pemilik baru.
        assertFalse(
            PlaybackPolicy.shouldClearRecoveryLatch(2, 3)
        )
        assertFalse(
            PlaybackPolicy.shouldClearRecoveryLatch(4, 3)
        )
    }
}
