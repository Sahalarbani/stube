package com.arbdevai.stube

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow


internal fun PlayerController.play(
    context: Context,
    video: ResolvedVideo,
    startPositionMs: Long = 0,
    source: PlaySource = PlaySource.MANUAL,
    sessionId: String = ""
) {
    resolved = video
    loadQualityPref(context)
    val cap = qualityCap(video.extractionMs)
    val quality = PlaybackPolicy.pickQuality(
        video.qualities, cap
    )
    if (quality == null) {
        // Daftar kualitas kosong: error jujur, bukan crash.
        _state.value = _state.value.copy(
            mode = PlayerMode.EXPANDED,
            title = video.title,
            url = video.url,
            description = video.description,
            likeCount = video.likeCount,
            uploadDateMs = video.uploadDateMs,
            buffering = false,
            error = "Tidak ada stream yang bisa diputar."
        )
        return
    }
    _state.value = PlayerUiState(
        mode = PlayerMode.EXPANDED,
        title = video.title,
        uploader = video.uploader,
        thumbnail = video.thumbnail,
        qualities = video.qualities,
        quality = quality,
        isDash = video.adaptive != null && !video.isLive,
        actualQualityHeight = 0,
        extractionMs = video.extractionMs,
        buffering = true,
        url = video.url,
        viewCount = video.viewCount,
        isLive = video.isLive,
        liveMode = _state.value.liveMode,
        playWhenReady = true,
        uploaderAvatar = video.uploaderAvatar,
        uploaderUrl = video.uploaderUrl,
        description = video.description,
        likeCount = video.likeCount,
        uploadDateMs = video.uploadDateMs,
        playbackSpeed = _state.value.playbackSpeed,
        hasNext = _state.value.hasNext,
        hasPrevious = _state.value.hasPrevious,
        notificationPermissionDenied =
            _state.value.notificationPermissionDenied,
        qualityAuto = qualityAutoPref
    )
    desiredPlay = PlayerController.PlayRequest(
        video, quality, cap,
        // Manual terkunci persis pilihan; Auto adaptif.
        dashLockHeight = if (qualityAutoPref) 0
        else quality.height,
        startPositionMs = startPositionMs, source = source,
        sessionId = sessionId
    )
    desiredPlayWhenReady = true
    connect(context)
    controller?.let { flushIntent(it) }
}

internal fun PlayerController.executePlay(
    connected: MediaController,
    request: PlayerController.PlayRequest
) {
    Log.i(
        "STubePlayback",
        "play quality=${request.quality.height} " +
            "live=${request.video.isLive}"
    )
    connected.setMediaItem(
        MediaItems.buildMediaItem(
            request.video, request.quality,
            request.source, request.sessionId,
            request.startPositionMs.coerceAtLeast(0),
            useDash = request.video.adaptive != null &&
                !request.video.isLive,
            dashCapHeight = request.dashCapHeight,
            dashLockHeight = request.dashLockHeight
        ),
        if (request.video.isLive) {
            0
        } else {
            request.startPositionMs.coerceAtLeast(0)
        }
    )
    connected.prepare()
    connected.setPlaybackSpeed(_state.value.playbackSpeed)
    connected.playWhenReady = true
}

/**
 * Serahkan antrean Berikutnya (hasil ranker UI) ke service
 * pemilik antrean. Niat terakhir menang; sinkron untuk video
 * yang sudah tidak diputar ditolak service.
 */
internal fun PlayerController.syncQueue(
    currentUrl: String,
    upcoming: List<VideoItem>,
    autoplay: Boolean
) {
    val sync = MediaItems.QueueSync(
        currentUrl = currentUrl,
        upcoming = upcoming.map { QueueEntry.of(it) },
        autoplay = autoplay
    )
    desiredQueue = sync
    // Play request untuk video ini belum dieksekusi:
    // sinkron ditahan sebagai niat dan dikirim sesudah
    // item diputar (flushIntent), agar tidak ditolak
    // service yang current-nya masih video lama.
    if (desiredPlay?.video?.url == currentUrl) return
    val connected = controller
    if (connected != null) {
        desiredQueue = null
        sendQueueSync(connected, sync)
    } else {
        appContext?.let { connect(it) }
    }
}

internal fun PlayerController.sendQueueSync(
    connected: MediaController,
    sync: MediaItems.QueueSync
) {
    // Hasil sync diperiksa: kegagalan tidak senyap (antrean
    // service kosong = next/autoplay mati tanpa sebab).
    val future = connected.sendCustomCommand(
        SessionCommand(
            MediaItems.ACTION_SYNC_QUEUE, Bundle.EMPTY
        ),
        MediaItems.encodeQueueSync(
            sync.currentUrl, sync.upcoming, sync.autoplay
        )
    )
    future.addListener({
        val failure = try {
            val result = future.get()
            if (result.resultCode ==
                SessionResult.RESULT_SUCCESS
            ) {
                null
            } else {
                "kode ${result.resultCode}"
            }
        } catch (e: Exception) {
            e.javaClass.simpleName
        }
        if (failure != null) {
            Log.w(
                "STubeQueue",
                "sinkron antrean gagal: $failure"
            )
            if (_state.value.mode != PlayerMode.NONE) {
                _state.value = _state.value.copy(
                    error = "Sinkron antrean gagal " +
                        "($failure). Berikutnya mungkin " +
                        "tidak lanjut."
                )
            }
        }
    }, ContextCompat.getMainExecutor(
        appContext ?: return
    ))
}
