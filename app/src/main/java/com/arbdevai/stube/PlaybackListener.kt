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


internal fun PlaybackService.playerListener(player: ExoPlayer): Player.Listener =
    object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_BUFFERING) {
                if (bufferingSinceMs == 0L) {
                    bufferingSinceMs =
                        System.currentTimeMillis()
                }
                scheduleAutoDowngrade(player)
            }
            if (playbackState == Player.STATE_READY) {
                if (bufferingSinceMs > 0L) {
                    Log.i(
                        "STubePlayback",
                        "buffering selesai durasi=" +
                            (System.currentTimeMillis() -
                                bufferingSinceMs) +
                            "ms kualitas=" +
                            currentQualityHeight + "p auto=" +
                            isAutoQuality()
                    )
                    // Segmen selesai masuk akumulasi
                    // jendela 60 dtk (R2), tidak dibuang.
                    bufferingSegments.add(
                        bufferingSinceMs to
                            System.currentTimeMillis()
                    )
                    bufferingSinceMs = 0L
                }
                cancelAutoDowngrade()
                errorRetries = 0
                // Stream terbukti jalan: jatah tangga resolver
                // penuh lagi untuk penolakan berikutnya.
                if (resolveAttempts > 0) {
                    Log.i(
                        "STubeResolver",
                        "pulih sesudah $resolveAttempts langkah"
                    )
                }
                resolveAttempts = 0
                lastRejectedHttp = null
                applyingRecovery = false
                cancelRetry()
                // Baru sekarang putaran dicatat: stream yang
                // 403/gagal tidak pernah READY dan tidak
                // mencemari DB personal.
                pendingRecord?.let { pending ->
                    if (pending.video.url ==
                        queue.current?.url
                    ) {
                        pendingRecord = null
                        scope.launch(Dispatchers.IO) {
                            LocalDb.recordPlayStart(
                                pending.video,
                                pending.source,
                                pending.sessionId
                            )
                        }
                        Log.i(
                            "STubePlayback",
                            "putaran dicatat sesudah READY " +
                                "source=${pending.source.key}"
                        )
                    }
                }
                if (finalError != null ||
                    recoveryStatus != null
                ) {
                    finalError = null
                    recoveryStatus = null
                    publishSessionExtras()
                }
                schedulePrefetchCheck()
            }
            if (playbackState == Player.STATE_ENDED) {
                // Setiap keputusan autoplay ter-log, tidak
                // senyap (cacat HP v0.9.1: autoplay nyala
                // tapi tidak lanjut, antrean terbukti ada).
                Log.i(
                    "STubePlayback",
                    "ended autoplay=${queue.autoplay} " +
                        "hasNext=${queue.hasNext} " +
                        "upcoming=${queue.upcoming.size} " +
                        "stopping=$stopping"
                )
                if (queue.autoplay && queue.hasNext &&
                    !stopping
                ) {
                    playNext(PlaySource.AUTOPLAY)
                }
            }
            Log.i(
                "STubePlayback",
                "state=$playbackState " +
                    "playWhenReady=${player.playWhenReady}"
            )
        }

        override fun onPlayWhenReadyChanged(
            playWhenReady: Boolean,
            reason: Int
        ) {
            // Alasan selalu ter-log: pause UI vs audio
            // focus/noisy/remote dibedakan dari data HP.
            Log.i(
                "STubePlayback",
                "playWhenReady=$playWhenReady reason=$reason " +
                    PlaybackPolicy
                        .playWhenReadyReasonName(reason) +
                    " state=${player.playbackState} " +
                    "retryPending=$retryPending " +
                    "recoveryActive=" +
                    "${recoveryJob?.isActive == true}"
            )
            if (!playWhenReady && bufferingSinceMs > 0L) {
                bufferingSegments.add(
                    bufferingSinceMs to
                        System.currentTimeMillis()
                )
                bufferingSinceMs = 0L
                cancelAutoDowngrade()
            }
            // Pause UI biasa TIDAK membatalkan retry/
            // pemulihan (v0.10.1, bukti HP v0.10.0: pause
            // di tengah tangga membunuh pemulihan jadi
            // error final "percobaan ulang dibatalkan").
            // Pemulihan lanjut memperbaiki stream; prepare
            // menghormati playWhenReady=false jadi tidak
            // memutar sendiri. Pembatal hanya stop/next/
            // ganti video.
            if (playWhenReady && finalError != null &&
                recoveryJob?.isActive != true && !retryPending &&
                player.playbackState == Player.STATE_IDLE &&
                player.mediaItemCount > 0 && !stopping
            ) {
                // Retry manual user (play/prepare sesudah
                // error final): jatah direset. Stream yang
                // ditolak TIDAK di-prepare ulang dengan URL
                // basi yang sama — tangga resolver mulai dari
                // re-resolve segar.
                errorRetries = 0
                finalError = null
                publishSessionExtras()
                if (lastRejectedHttp != null &&
                    queue.current != null
                ) {
                    resolveAttempts = 0
                    Log.i(
                        "STubeResolver",
                        "retry manual, tangga dari awal " +
                            "http=$lastRejectedHttp"
                    )
                    startRecovery(player)
                } else {
                    player.prepare()
                    Log.i(
                        "STubePlayback",
                        "retry manual, jatah direset"
                    )
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            // Label kualitas AKTUAL DASH: tinggi track video
            // terpilih, bisa di bawah cap/manual. Juga
            // currentQualityHeight untuk logika Auto turun.
            var height = 0
            for (group in tracks.groups) {
                if (group.type != C.TRACK_TYPE_VIDEO) continue
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        height = group.getTrackFormat(i).height
                    }
                }
            }
            if (height > 0 && height != actualQualityHeight) {
                actualQualityHeight = height
                if (currentIsDash) {
                    currentQualityHeight = height
                    currentQualityLabel = "${height}p"
                }
                Log.i(
                    "STubeDash",
                    "kualitas aktual=${height}p " +
                        "dash=$currentIsDash"
                )
                publishSessionExtras()
            }
        }

        override fun onMediaItemTransition(
            mediaItem: MediaItem?,
            reason: Int
        ) {
            errorRetries = 0
            retryPending = false
            // Item hasil pemulihan: status tetap sampai
            // READY/error; item lain dibersihkan di bawah
            // saat terbukti video baru.
            if (mediaItem == null) return
            val entry = MediaItems.queueEntryOf(mediaItem)
            val height = mediaItem.mediaMetadata.extras
                ?.getInt(MediaItems.EXTRA_QUALITY_HEIGHT, 0) ?: 0
            currentQualityHeight = height
            currentQualityLabel = mediaItem.mediaMetadata
                .extras?.getString(
                    MediaItems.EXTRA_QUALITY_LABEL
                ) ?: ""
            intendedPositionMs = mediaItem.mediaMetadata.extras
                ?.getLong(MediaItems.EXTRA_START_POSITION_MS, 0)
                ?: 0
            val dashCap = mediaItem.mediaMetadata.extras
                ?.getInt(MediaItems.EXTRA_DASH_CAP, 0) ?: 0
            val dashLock = mediaItem.mediaMetadata.extras
                ?.getInt(MediaItems.EXTRA_DASH_LOCK, 0) ?: 0
            val itemIsDash = !mediaItem.mediaMetadata.extras
                ?.getString(MediaItems.EXTRA_DASH_MPD)
                .isNullOrBlank()
            if (PlaybackPolicy.shouldResetDashFallback(
                    lastDashVideoUrl, entry.url, itemIsDash
                )
            ) {
                // URL berubah atau item DASH baru eksplisit
                // (putar ulang video sama): jatah fallback
                // sekali penuh lagi. Item progressive hasil
                // fallback URL sama tidak mereset. Bukan
                // queue.current: transisi antrean commit
                // duluan sebelum setMediaItem.
                lastDashVideoUrl = entry.url
                dashFallbackDone = false
                actualQualityHeight = 0
            }
            currentIsDash = itemIsDash
            // Cap ditegakkan selector (manual maksimum /
            // Auto cap); progressive constraint bersih.
            applyTrackCap(
                player,
                if (itemIsDash) dashCap else 0,
                if (itemIsDash) dashLock else 0
            )
            // Preferensi kualitas milik prefs user (Auto/
            // manual tersimpan), TIDAK ditimpa item yang
            // sedang diputar maupun langkah pemulihan.
            refreshQualityPref()
            applyingRecovery = false
            if (queue.current?.url != entry.url &&
                pendingRecord?.video?.url != entry.url
            ) {
                // Item baru dari UI: atribusi dari extras
                // item, dicatat saat STATE_READY. Ganti
                // kualitas URL sama tidak mencatat ulang.
                val extras = mediaItem.mediaMetadata.extras
                pendingRecord = PlaybackService.PendingRecord(
                    video = ResolvedVideo(
                        url = entry.url,
                        title = entry.title,
                        uploader = entry.uploader,
                        durationSec = entry.durationSec,
                        thumbnail = entry.thumbnail,
                        qualities = emptyList(),
                        extractionMs = extras?.getLong(
                            MediaItems.EXTRA_EXTRACTION_MS
                        ) ?: 0,
                        viewCount = entry.viewCount,
                        isLive = entry.isLive,
                        uploaderAvatar = entry.uploaderAvatar
                    ),
                    source = PlaySource.fromKey(
                        extras?.getString(
                            MediaItems.EXTRA_PLAY_SOURCE
                        ) ?: PlaySource.MANUAL.key
                    ),
                    sessionId = extras?.getString(
                        MediaItems.EXTRA_SESSION_ID
                    ) ?: ""
                )
            }
            if (queue.current?.url != entry.url) {
                // Video benar-benar baru: jatah tangga penuh,
                // pemulihan video lama dibatalkan.
                resolveAttempts = 0
                lastRejectedHttp = null
                retryPending = false
                recoveryStatus = null
                recoveryGeneration++
                recoveryJob?.cancel()
                recoveryJob = null
                onNewVideoForAuto()
                // Item baru dari UI (bukan transisi antrean
                // service, yang sudah commit duluan):
                // antrean lama tidak berlaku lagi, kecuali
                // sinkron yang menunggu URL ini.
                queue.setCurrent(entry)
                prefetched = null
                val pending = pendingSync
                if (pending != null &&
                    pending.currentUrl == entry.url
                ) {
                    pendingSync = null
                    queue.syncUpcoming(
                        pending.currentUrl,
                        pending.upcoming,
                        pending.autoplay
                    )
                    Log.i(
                        "STubeQueue",
                        "sinkron menunggu diterapkan " +
                            "upcoming=${queue.upcoming.size} " +
                            "autoplay=${queue.autoplay}"
                    )
                }
                Log.i(
                    "STubePlayback",
                    "item baru dari UI, antrean direset " +
                        "upcoming=${queue.upcoming.size}"
                )
            }
            publishSessionExtras()
        }

        override fun onPlayerError(error: PlaybackException) {
            val httpStatus = httpStatusOf(error)
            Log.w(
                "STubePlayback",
                "error ${error.errorCodeName} " +
                    "http=$httpStatus retry=$errorRetries " +
                    "playWhenReady=${player.playWhenReady}"
            )
            if (stopping) return
            // retryPending mati di error berikutnya (atau
            // READY), bukan sesudah prepare pemulihan.
            retryPending = false
            recoveryStatus = null
            applyingRecovery = false
            if (error.errorCode ==
                PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
                behindLiveRecoveredUrl != queue.current?.url
            ) {
                // Pemulihan standar live: lompat ke posisi
                // default live lalu prepare, sekali per item.
                behindLiveRecoveredUrl = queue.current?.url
                player.seekToDefaultPosition()
                player.prepare()
                Log.i(
                    "STubePlayback",
                    "behind live window, seek default"
                )
                return
            }
            if (ResolverPolicy.isRejectedStream(httpStatus)) {
                // 403/404/410: URL basi/ditolak. Jangan ulang
                // URL sama, jangan mati total — tangga
                // re-resolve segar terbatas (ResolverPolicy).
                lastRejectedHttp = httpStatus
                if (ResolverPolicy.nextStep(resolveAttempts) != null && queue.current != null
                ) {
                    startRecovery(player)
                } else {
                    cancelRetry()
                    finalError = "Stream ditolak/kedaluwarsa " +
                        "(HTTP $httpStatus) dan pemulihan " +
                        "gagal $resolveAttempts kali. " +
                        "Coba lagi untuk memuat ulang."
                    publishSessionExtras()
                    Log.w(
                        "STubeResolver",
                        "tangga habis http=$httpStatus " +
                            "attempts=$resolveAttempts"
                    )
                }
                return
            }
            if (PlaybackPolicy.shouldFallbackFromDash(
                    currentIsDash, dashFallbackDone,
                    error.errorCode, httpStatus
                ) && queue.current != null
            ) {
                // DASH gagal non-transient: fallback
                // progressive SEKALI, posisi dipertahankan,
                // tangga resolver (progressive) yang
                // membatasi berikutnya, tidak loop ke DASH.
                dashFallbackDone = true
                currentIsDash = false
                Log.w(
                    "STubeDash",
                    "fallback progressive sekali " +
                        "error=${error.errorCodeName} " +
                        "http=$httpStatus"
                )
                startRecovery(player)
                return
            }
            if (PlaybackPolicy.shouldRetryError(
                    error.errorCode, httpStatus,
                    errorRetries
                )
            ) {
                errorRetries++
                retryPending = true
                recoveryStatus = "Jaringan terganggu, " +
                    "mencoba lagi… " +
                    "($errorRetries/" +
                    "${PlaybackPolicy.MAX_ERROR_RETRIES})"
                publishSessionExtras()
                val delay = PlaybackPolicy.retryDelayMs(
                    errorRetries
                )
                // Runnable disimpan agar pause/stop/next
                // membatalkannya eksplisit tanpa membunuh
                // callback lain (prefetch).
                val runnable = Runnable {
                    retryRunnable = null
                    if (!stopping && exo === player) {
                        // Pause tidak membatalkan: prepare
                        // saat pause hanya memuat buffer.
                        // retryPending/status tetap sampai
                        // READY/error berikut (jujur di UI).
                        Log.i(
                            "STubePlayback",
                            "retry prepare ke-$errorRetries"
                        )
                        player.prepare()
                    }
                    publishSessionExtras()
                }
                retryRunnable = runnable
                handler.postDelayed(runnable, delay)
            } else {
                cancelRetry()
                finalError = if (httpStatus == 403 ||
                    httpStatus == 404 || httpStatus == 410
                ) {
                    "Stream ditolak/kedaluwarsa (HTTP " +
                        "$httpStatus). Coba lagi untuk " +
                        "memuat ulang."
                } else {
                    "Gagal memutar: " + error.errorCodeName
                }
                publishSessionExtras()
            }
        }
    }
