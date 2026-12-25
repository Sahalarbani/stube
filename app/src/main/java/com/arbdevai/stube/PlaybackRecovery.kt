package com.arbdevai.stube

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.net.Uri
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream


/**
 * Satu langkah tangga resolver: re-resolve SEGAR video
 * sekarang, pilih format sesuai langkah, putar dari posisi
 * terakhir dengan preferensi kualitas user tetap utuh.
 * Langkah yang formatnya tidak tersedia lanjut ke langkah
 * berikutnya memakai hasil segar yang sama (tetap terhitung
 * percobaan, anti-loop). Gagal re-resolve = error final
 * jujur, bukan diam. Tiap langkah ter-log STubeResolver.
 */
/**
 * Bersihkan latch pemulihan (retryPending + status) pada
 * return dini startRecovery, HANYA bila generasi ini masih
 * pemiliknya. Generasi basi karena pemulihan yang lebih
 * baru sudah mengambil alih tidak boleh menghapus status
 * pemilik baru; jalur pembatal (transisi/stop/item baru)
 * membersihkan latch-nya sendiri. Tanpa ini return basi
 * (generation/stopping/URL berubah) meninggalkan
 * retryPending menyala selamanya: UI menampilkan
 * memulihkan dan Coba lagi diabaikan sebagai
 * IGNORE_RECOVERY_RUNNING walau tidak ada yang jalan.
 */
internal fun PlaybackService.clearRecoveryLatchIfOwner(generation: Int) {
    if (!PlaybackPolicy.shouldClearRecoveryLatch(
            generation, recoveryGeneration
        )
    ) {
        return
    }
    retryPending = false
    recoveryStatus = null
    publishSessionExtras()
}

internal fun PlaybackService.startRecovery(player: ExoPlayer) {
    val entry = queue.current ?: return
    // Tangga resolver selalu progressive (useDash=false
    // bawaan buildMediaItem): fallback DASH terpakai,
    // tidak kembali ke DASH dalam video ini.
    if (currentIsDash) {
        dashFallbackDone = true
        currentIsDash = false
    }
    val generation = ++recoveryGeneration
    val positionMs = player.currentPosition
        .coerceAtLeast(0)
        .takeIf { it > 0 } ?: intendedPositionMs
    val failedHeight = currentQualityHeight
    retryPending = true
    recoveryStatus = "Memulihkan stream…"
    finalError = null
    publishSessionExtras()
    recoveryJob?.cancel()
    recoveryJob = scope.launch {
        try {
            var step = ResolverPolicy.nextStep(resolveAttempts)
            var resolved: ResolvedVideo? = null
            while (step != null) {
                // Jeda singkat antar re-resolve anti
                // rate-limit, membesar per langkah tapi
                // tidak terasa lambat.
                if (resolveAttempts > 0) {
                    delay(
                        (400L * resolveAttempts)
                            .coerceAtMost(1_200L)
                    )
                }
                resolveAttempts++
                recoveryStatus = "Memulihkan stream… " +
                    "langkah $resolveAttempts/" +
                    ResolverPolicy.MAX_RESOLVE_ATTEMPTS
                publishSessionExtras()
                Log.i(
                    "STubeResolver",
                    "langkah $resolveAttempts/" +
                        "${ResolverPolicy.MAX_RESOLVE_ATTEMPTS} " +
                        "$step http=$lastRejectedHttp " +
                        "posisi=${positionMs}ms " +
                        "gagal=${failedHeight}p " +
                        "preferensi=${preferredQualityHeight}p"
                )
                val fresh = resolved ?: run {
                    val startedAt = System.currentTimeMillis()
                    ExtractorRepo.resolve(entry.url).also {
                        resolved = it
                        Log.i(
                            "STubeResolver",
                            "re-resolve " +
                                (System.currentTimeMillis() -
                                    startedAt) + "ms"
                        )
                    }
                }
                if (generation != recoveryGeneration ||
                    stopping || queue.current?.url != entry.url
                ) {
                    Log.i(
                        "STubeResolver",
                        "pemulihan basi dibatalkan"
                    )
                    clearRecoveryLatchIfOwner(generation)
                    return@launch
                }
                val quality = ResolverPolicy.pickForStep(
                    step, fresh, preferredQualityHeight,
                    failedHeight
                )
                if (quality == null) {
                    Log.i(
                        "STubeResolver",
                        "$step tidak tersedia, lanjut tangga"
                    )
                    step = ResolverPolicy.nextStep(resolveAttempts)
                    continue
                }
                // Pencatatan putaran: pendingRecord yang
                // belum READY tetap berlaku (video sama);
                // yang sudah tercatat tidak dicatat ulang.
                pendingRecord?.let {
                    if (it.video.url == entry.url) {
                        pendingRecord =
                            it.copy(video = fresh)
                    }
                }
                applyingRecovery = true
                player.setMediaItem(
                    MediaItems.buildMediaItem(
                        fresh, quality,
                        pendingRecord?.source
                            ?: PlaySource.MANUAL,
                        pendingRecord?.sessionId ?: "",
                        positionMs,
                        // Eksplisit: semua langkah termasuk
                        // FRESH_SAME progressive, tidak
                        // kembali ke DASH (anti-loop).
                        useDash = PlaybackPolicy
                            .recoveryUseDash(step)
                    ),
                    // Live: posisi default tepi siaran, bukan
                    // posisi lama yang sudah lewat jendela.
                    if (entry.isLive) C.TIME_UNSET
                    else positionMs
                )
                player.prepare()
                // retryPending tetap menyala sampai READY
                // atau error berikutnya: UI jujur menampilkan
                // memuat selama stream pemulihan buffering.
                publishSessionExtras()
                Log.i(
                    "STubeResolver",
                    "$step diterapkan ${quality.label} " +
                        "dari posisi ${positionMs}ms"
                )
                return@launch
            }
            retryPending = false
            recoveryStatus = null
            finalError = "Stream ditolak/kedaluwarsa (HTTP " +
                "$lastRejectedHttp) dan semua format " +
                "pemulihan tidak tersedia. Coba lagi."
            publishSessionExtras()
            Log.w(
                "STubeResolver",
                "tangga habis tanpa format tersedia"
            )
        } catch (e: CancellationException) {
            clearRecoveryLatchIfOwner(generation)
            throw e
        } catch (e: Exception) {
            if (generation != recoveryGeneration || stopping) {
                clearRecoveryLatchIfOwner(generation)
                return@launch
            }
            retryPending = false
            recoveryStatus = null
            finalError = "Pemulihan stream gagal: " +
                (e.message ?: "sebab tidak diketahui") +
                ". Coba lagi."
            publishSessionExtras()
            Log.w(
                "STubeResolver",
                "re-resolve gagal: ${e.message}"
            )
        }
    }
}

/** Kode HTTP dari rantai cause error, null bila bukan HTTP. */
internal fun PlaybackService.httpStatusOf(error: PlaybackException): Int? {
    var cause: Throwable? = error.cause
    while (cause != null) {
        if (cause is HttpDataSource
                .InvalidResponseCodeException
        ) {
            return cause.responseCode
        }
        cause = cause.cause
    }
    return null
}
