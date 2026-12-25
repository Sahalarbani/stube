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


internal fun PlaybackService.playNext(source: PlaySource, skipped: Int = 0) {
    val next = queue.peekNext()
    if (next == null) {
        Log.i(
            "STubePlayback",
            "next: antrean kosong, tidak ada yang diputar"
        )
        return
    }
    resolveAndPlay(
        next, source,
        commit = { queue.commitNext() },
        onPermanentFailure = { failure ->
            // Autoplay tidak boleh berhenti mati di video
            // UNPLAYABLE/privat/dihapus: buang entri itu dan
            // lanjut entri berikutnya, terbatas agar antrean
            // busuk semua tidak jadi loop resolve tanpa ujung.
            // Next manual tetap error jujur di tempat.
            if (source == PlaySource.AUTOPLAY &&
                skipped < MAX_AUTOPLAY_SKIP &&
                queue.dropNext(next.url)
            ) {
                Log.i(
                    "STubePlayback",
                    "autoplay melewati video tidak " +
                        "tersedia url=${next.url} " +
                        "dilewati=${skipped + 1}"
                )
                publishSessionExtras()
                playNext(source, skipped + 1)
                true
            } else {
                if (source == PlaySource.AUTOPLAY) {
                    queue.dropNext(next.url)
                }
                false
            }
        }
    )
}

internal fun PlaybackService.playPrevious() {
    val player = exo
    val position = player?.currentPosition ?: 0
    if (PlaybackPolicy.shouldRestartOnPrevious(
            position, queue.hasPrevious
        )
    ) {
        // Standar pemutar musik: sudah jalan >3 detik (atau
        // tanpa riwayat) prev = ulang lagu sekarang; baru
        // mulai = lompat lagu sebelumnya di bawah.
        player?.seekTo(0)
        Log.i(
            "STubePlayback",
            "prev: ulang dari awal posisi=${position}ms " +
                "hasPrevious=${queue.hasPrevious}"
        )
        return
    }
    val previous = queue.peekPrevious() ?: return
    resolveAndPlay(
        previous, PlaySource.MANUAL,
        commit = { queue.commitPrevious() }
    )
}

/**
 * Resolve stream entri antrean di service lalu putar.
 * Commit antrean hanya sesudah resolve berhasil; gagal =
 * entri tetap di antrean + error jujur di session extras.
 * Generasi menjaga transisi basi (user next dua kali /
 * stop di tengah resolve) tidak menimpa yang terbaru.
 */
internal fun PlaybackService.resolveAndPlay(
    entry: QueueEntry,
    source: PlaySource,
    commit: () -> QueueEntry?,
    onPermanentFailure: (VideoOpenFailure) -> Boolean =
        { false }
) {
    if (stopping) return
    val generation = ++transitionGeneration
    cancelRetry()
    // Transisi antrean membatalkan pemulihan video lama dan
    // memberi video baru jatah tangga penuh.
    recoveryGeneration++
    recoveryJob?.cancel()
    recoveryJob = null
    resolveAttempts = 0
    lastRejectedHttp = null
    applyingRecovery = false
    intendedPositionMs = 0
    finalError = null
    recoveryStatus = null
    publishSessionExtras()
    resolveJob?.cancel()
    resolveJob = scope.launch {
        try {
            // Prefetch video yang sama sedang berjalan:
            // ditunggu dan dipakai, bukan resolve kedua
            // bersamaan untuk video yang sama.
            val inFlight = prefetchJob
            if (inFlight?.isActive == true &&
                prefetchUrl == entry.url
            ) {
                Log.i(
                    "STubePlayback",
                    "menunggu prefetch yang berjalan"
                )
                inFlight.join()
            } else if (inFlight?.isActive == true) {
                inFlight.cancel()
            }
            val cached = prefetched
                ?.takeIf { it.first == entry.url }
            val resolved = cached?.second
                ?: ExtractorRepo.resolve(entry.url)
            if (cached != null) prefetched = null
            if (generation != transitionGeneration || stopping) {
                return@launch
            }
            // R1: cap sesi jaringan yang masih berlaku
            // membatasi kualitas awal transisi antrean
            // Auto; manual memakai preferensi persis.
            val capHeight = if (isAutoQuality()) {
                loadSessionCap()
                // Rumus sama dengan UI/setAutoQuality:
                // cap resolve dibatasi cap sesi meluruh,
                // bukan preferred 720 mentah.
                PlaybackPolicy.autoCapForResolve(
                    resolved.extractionMs, sessionCapNow()
                )
            } else {
                preferredQualityHeight
            }
            val quality = PlaybackPolicy.pickQuality(
                resolved.qualities, capHeight
            )
            if (quality == null) {
                val failure = VideoOpenError.classify(
                    "Tidak ada stream yang bisa diputar"
                )
                if (onPermanentFailure(failure)) {
                    return@launch
                }
                finalError = failure.message
                publishSessionExtras()
                return@launch
            }
            val player = exo ?: return@launch
            commit()
            // R1: commit transisi antrean = video baru
            // untuk Auto (dulu reset hanya jalur UI,
            // cap lama menolak penurunan sah autoplay).
            onNewVideoForAuto()
            // Transisi antrean (next/prev/autoplay) selalu
            // mulai dari nol, bukan resumeMs posisi lama.
            // Resume hanya jalur eksplisit user dari Riwayat
            // lewat UI open(). Pencatatan putaran menunggu
            // STATE_READY (pendingRecord).
            pendingRecord = PlaybackService.PendingRecord(
                resolved, source, ""
            )
            player.setMediaItem(
                MediaItems.buildMediaItem(
                    resolved, quality, source,
                    useDash = resolved.adaptive != null &&
                        !resolved.isLive,
                    dashCapHeight = capHeight,
                    dashLockHeight = if (isAutoQuality()) 0
                    else quality.height
                ),
                0
            )
            player.prepare()
            player.playWhenReady = true
            behindLiveRecoveredUrl = null
            publishSessionExtras()
            Log.i(
                "STubePlayback",
                "transisi antrean source=${source.key} " +
                    "upcoming=${queue.upcoming.size}"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation != transitionGeneration || stopping) {
                return@launch
            }
            val failure = VideoOpenError.classify(e.message)
            Log.w(
                "STubePlayback",
                "resolve antrean gagal url=${entry.url} " +
                    "permanen=${failure.permanent}: " +
                    "${e.message}"
            )
            if (failure.permanent &&
                onPermanentFailure(failure)
            ) {
                return@launch
            }
            finalError = failure.message
            publishSessionExtras()
        }
    }
}

/**
 * Prefetch resolve entri berikutnya saat sisa <= 30 detik
 * agar transisi autoplay/next tidak menunggu ekstraksi.
 * Satu entri saja, dibatalkan bila antrean berubah.
 */
internal fun PlaybackService.schedulePrefetchCheck() {
    // Satu job cek tunggal: panggilan berulang mengganti
    // yang lama, tidak menumpuk loop postDelayed.
    cancelPrefetchCheck()
    val runnable = Runnable {
        prefetchCheckRunnable = null
        val player = exo
        if (stopping || player == null) return@Runnable
        val next = queue.peekNext() ?: return@Runnable
        if (prefetched?.first == next.url) return@Runnable
        if (prefetchJob?.isActive == true &&
            prefetchUrl == next.url
        ) {
            return@Runnable
        }
        val remaining = if (player.duration == C.TIME_UNSET) {
            Long.MAX_VALUE
        } else {
            player.duration - player.currentPosition
        }
        if (player.isPlaying && remaining in 1..30_000) {
            prefetchUrl = next.url
            prefetchJob = scope.launch {
                try {
                    val resolved =
                        ExtractorRepo.resolve(next.url)
                    if (!stopping &&
                        queue.peekNext()?.url == next.url
                    ) {
                        prefetched = next.url to resolved
                        Log.i(
                            "STubePlayback",
                            "prefetch berikutnya selesai"
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(
                        "STubePlayback",
                        "prefetch gagal: ${e.message}"
                    )
                } finally {
                    if (prefetchUrl == next.url) {
                        prefetchUrl = null
                    }
                }
            }
        } else if (player.isPlaying) {
            schedulePrefetchCheck()
        }
    }
    prefetchCheckRunnable = runnable
    handler.postDelayed(runnable, 5_000)
}

/**
 * Stop eksplisit (tombol panel/notifikasi, tutup miniplayer):
 * batalkan retry/resolve/prefetch, hentikan player,
 * kosongkan item + antrean, turunkan foreground/notifikasi.
 *
 * Sesi + player SENGAJA dipertahankan dan stopping direset:
 * sesudah stop, play lagi di aplikasi harus tersambung ke
 * sesi yang sama tanpa membunuh aplikasi. Melepas sesi +
 * stopSelf di sini membuat onGetSession mengembalikan null
 * selamanya selama instance service masih terikat controller
 * (zombie tidak bisa play lagi). Service idle tanpa
 * foreground/wake lock; ia benar-benar mati lewat
 * onTaskRemoved saat tidak memutar atau onDestroy sistem.
 */
internal fun PlaybackService.stopPlayback() {
    if (stopping) return
    stopping = true
    transitionGeneration++
    recoveryGeneration++
    recoveryJob?.cancel()
    recoveryJob = null
    resolveAttempts = 0
    lastRejectedHttp = null
    applyingRecovery = false
    intendedPositionMs = 0
    cancelRetry()
    cancelPrefetchCheck()
    resolveJob?.cancel()
    prefetchJob?.cancel()
    prefetchUrl = null
    finalError = null
    pendingRecord = null
    currentIsDash = false
    dashFallbackDone = false
    actualQualityHeight = 0
    lastDashVideoUrl = null
    queue.clear()
    pendingSync = null
    prefetched = null
    exo?.stop()
    exo?.clearMediaItems()
    stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE)
    stopping = false
    publishSessionExtras()
    Log.i(
        "STubePlayback",
        "stop eksplisit: player berhenti, sesi siap dipakai lagi"
    )
}
