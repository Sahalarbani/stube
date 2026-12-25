package com.arbdevai.stube
import android.content.Context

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


internal fun PlaybackService.loadSessionCap() {
    val prefs = getSharedPreferences(
        "stube_player", Context.MODE_PRIVATE
    )
    autoCapHeight = prefs.getInt("auto_session_cap", 0)
    autoCapAtMs = prefs.getLong("auto_session_cap_at", 0L)
}

internal fun PlaybackService.saveSessionCap() {
    getSharedPreferences("stube_player", Context.MODE_PRIVATE)
        .edit()
        .putInt("auto_session_cap", autoCapHeight)
        .putLong("auto_session_cap_at", autoCapAtMs)
        .apply()
}

/**
 * Video baru (UI maupun commit transisi antrean service,
 * R1): akumulasi buffering video lama dibuang, timer/job
 * penurunan lama dibatalkan, cap sesi TIDAK dibuang total
 * melainkan meluruh menurut umur — jaringan yang terbukti
 * hanya sanggup 360p tidak dipaksa 720p lagi di video
 * berikutnya sampai cap meluruh.
 */
internal fun PlaybackService.onNewVideoForAuto() {
    bufferingSinceMs = 0L
    bufferingSegments.clear()
    cancelAutoDowngrade()
    autoDowngradeJob?.cancel()
    autoDowngradeJob = null
    loadSessionCap()
}

/**
 * Akumulasi buffering >= 10 dtk dalam jendela 60 dtk di
 * mode Auto: turun satu tingkat kualitas NYATA (re-resolve
 * segar, posisi segar dipertahankan), bukan hanya cap awal.
 * R4 tukar-tambah sadar: ganti format membuang buffer lama
 * dan buffering ulang sesaat, ditukar bitrate rendah yang
 * sanggup jaringan; ambang 10 dtk + satu tingkat per
 * akumulasi adalah mitigasinya. Manual tidak disentuh.
 * Timer terjadwal episode sama TIDAK di-restart (R2).
 */
internal fun PlaybackService.scheduleAutoDowngrade(player: ExoPlayer) {
    val url = queue.current?.url ?: return
    if (autoDowngradeRunnable != null &&
        autoDowngradeUrl == url
    ) {
        return
    }
    cancelAutoDowngrade()
    val now = System.currentTimeMillis()
    val accumulated = PlaybackPolicy.accumulatedBufferingMs(
        bufferingSegments, bufferingSinceMs, now
    )
    val delayMs = (PlaybackPolicy
        .AUTO_DOWNGRADE_BUFFERING_MS - accumulated)
        .coerceAtLeast(0L)
    val runnable = Runnable {
        autoDowngradeRunnable = null
        autoDowngradeUrl = null
        if (stopping || queue.current?.url != url ||
            player.playbackState != Player.STATE_BUFFERING ||
            !player.playWhenReady || !isAutoQuality()
        ) {
            return@Runnable
        }
        val bufferingMs = PlaybackPolicy
            .accumulatedBufferingMs(
                bufferingSegments, bufferingSinceMs,
                System.currentTimeMillis()
            )
        if (bufferingMs <
            PlaybackPolicy.AUTO_DOWNGRADE_BUFFERING_MS
        ) {
            // Segmen lama keluar jendela: jadwalkan sisa,
            // bukan menyerah diam-diam.
            scheduleAutoDowngrade(player)
            return@Runnable
        }
        val cap = PlaybackPolicy.autoDowngradeCap(
            currentQualityHeight, bufferingMs
        )
        if (cap == null) {
            // R5: alasan tidak turun ter-log. Audio memang
            // tidak turun; video tanpa tinggi kualitas
            // adalah extras hilang, bukan diam.
            if (currentQualityHeight == 0 &&
                currentQualityLabel != "Audio"
            ) {
                Log.w(
                    "STubeResolver",
                    "auto tidak turun: tinggi kualitas " +
                        "tidak diketahui label=" +
                        currentQualityLabel +
                        " buffering=" + bufferingMs + "ms"
                )
            }
            return@Runnable
        }
        // Guard monoton terhadap cap sesi yang masih
        // berlaku: penurunan ke cap yang sama/lebih tinggi
        // dari yang sudah terbukti tidak ada gunanya.
        val sessionCap = sessionCapNow()
        if (sessionCap in 1..cap &&
            currentQualityHeight <= sessionCap
        ) {
            return@Runnable
        }
        Log.w(
            "STubeResolver",
            "auto turun kualitas buffering=" +
                bufferingMs + "ms dari=" +
                currentQualityHeight + "p ke<=" + cap + "p"
        )
        if (currentIsDash) {
            // DASH: turun cap selector saja, segment
            // berikutnya kualitas rendah, buffer TIDAK
            // dibuang, tanpa re-resolve/setMediaItem.
            // Cap sesi dikunci sekarang (format rendah
            // benar-benar diterapkan ke selector).
            applyTrackCap(player, cap)
            autoCapHeight = cap
            autoCapAtMs = System.currentTimeMillis()
            saveSessionCap()
            bufferingSegments.clear()
            bufferingSinceMs = 0L
            Log.i(
                "STubeDash",
                "auto turun cap DASH ke<=" + cap +
                    "p tanpa buffer reset"
            )
            return@Runnable
        }
        autoDowngradeJob?.cancel()
        autoDowngradeJob = scope.launch {
            try {
                val fresh = ExtractorRepo.resolve(url)
                // Periksa ULANG sesudah resolve: pause user
                // selama resolve tidak boleh diputar paksa,
                // buffering yang sudah pulih tidak diganggu,
                // manual di tengah resolve membatalkan.
                if (stopping || queue.current?.url != url ||
                    !isAutoQuality() ||
                    !player.playWhenReady ||
                    player.playbackState !=
                        Player.STATE_BUFFERING
                ) {
                    Log.i(
                        "STubeResolver",
                        "auto turun dibatalkan sesudah " +
                            "resolve playWhenReady=" +
                            player.playWhenReady +
                            " state=" + player.playbackState
                    )
                    return@launch
                }
                val quality = PlaybackPolicy.pickQuality(
                    fresh.qualities, cap
                )
                if (quality == null ||
                    (quality.height >=
                        currentQualityHeight &&
                        currentQualityHeight > 0)
                ) {
                    // R3: tidak ada format rendah nyata =
                    // cap TIDAK dikunci, episode berikut
                    // boleh mencoba lagi.
                    Log.w(
                        "STubeResolver",
                        "auto turun batal: format <=" +
                            cap + "p tidak tersedia, " +
                            "cap sesi tidak dikunci"
                    )
                    bufferingSegments.clear()
                    bufferingSinceMs =
                        System.currentTimeMillis()
                    return@launch
                }
                // Posisi SEGAR saat menerapkan: stream bisa
                // pulih jalan selama resolve, posisi tangkap
                // lama akan memundurkan putaran.
                val positionMs = player.currentPosition
                    .takeIf { it > 0 } ?: intendedPositionMs
                player.setMediaItem(
                    MediaItems.buildMediaItem(
                        fresh, quality,
                        pendingRecord?.source
                            ?: PlaySource.MANUAL,
                        pendingRecord?.sessionId ?: "",
                        positionMs,
                        useDash = false
                    ),
                    if (queue.current?.isLive == true) {
                        C.TIME_UNSET
                    } else {
                        positionMs
                    }
                )
                player.prepare()
                // playWhenReady sudah terbukti true di
                // pemeriksaan ulang; tidak dipaksa ulang.
                // R3: cap sesi dikunci HANYA sekarang,
                // sesudah format rendah diterapkan.
                autoCapHeight = cap
                autoCapAtMs = System.currentTimeMillis()
                saveSessionCap()
                bufferingSegments.clear()
                bufferingSinceMs = 0L
                Log.i(
                    "STubeResolver",
                    "auto kualitas diterapkan " +
                        quality.label + " posisi=" +
                        positionMs + "ms capSesi=" + cap + "p"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // R3: resolve gagal = cap sesi lama utuh,
                // tidak terkunci oleh percobaan gagal.
                Log.w(
                    "STubeResolver",
                    "auto turun kualitas gagal: " +
                        e.message +
                        " cap sesi tidak dikunci"
                )
                bufferingSegments.clear()
                bufferingSinceMs =
                    System.currentTimeMillis()
            }
        }
    }
    autoDowngradeRunnable = runnable
    autoDowngradeUrl = url
    handler.postDelayed(runnable, delayMs)
}

/**
 * Cap adaptif DASH: maksimum, bukan kunci. Lebar longgar
 * (10000) agar hanya tinggi yang membatasi; rep di bawah
 * cap tetap dipilih selector saat jaringan seret.
 * Progressive: constraint dibersihkan agar track tunggal
 * tidak dinyatakan tidak didukung.
 */
internal fun PlaybackService.applyTrackCap(
    player: ExoPlayer,
    capHeight: Int,
    lockHeight: Int = 0
) {
    player.trackSelectionParameters =
        player.trackSelectionParameters.buildUpon().apply {
            clearVideoSizeConstraints()
            if (lockHeight > 0) {
                // Manual kunci persis rep pilihan.
                setMinVideoSize(0, lockHeight)
                setMaxVideoSize(10_000, lockHeight)
            } else if (capHeight > 0) {
                setMaxVideoSize(10_000, capHeight)
            }
        }.build()
    Log.i(
        "STubeDash",
        "cap track selector=${capHeight}p " +
            "kunci=${lockHeight}p"
    )
}

internal fun PlaybackService.refreshQualityPref() {
    val prefs = getSharedPreferences(
        "stube_player", Context.MODE_PRIVATE
    )
    preferredQualityHeight =
        if (prefs.getBoolean("quality_auto", true)) {
            720
        } else {
            prefs.getInt("quality_height", 720)
        }
}

internal fun PlaybackService.cancelAutoDowngrade() {
    autoDowngradeRunnable?.let { handler.removeCallbacks(it) }
    autoDowngradeRunnable = null
    autoDowngradeUrl = null
}
