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


internal fun PlayerController.applySessionExtras(extras: Bundle) {
    val hasNext = extras.getBoolean(
        MediaItems.EXTRA_SESSION_HAS_NEXT,
        _state.value.hasNext
    )
    val hasPrevious = extras.getBoolean(
        MediaItems.EXTRA_SESSION_HAS_PREVIOUS,
        _state.value.hasPrevious
    )
    if (_state.value.mode == PlayerMode.NONE) {
        // Kebenaran antrean tetap diperbarui; error/buffering
        // tidak ditampilkan tanpa player.
        _state.value = _state.value.copy(
            hasNext = hasNext, hasPrevious = hasPrevious
        )
        return
    }
    val error = extras.getString(
        MediaItems.EXTRA_SESSION_ERROR
    )
    val retrying = extras.getBoolean(
        MediaItems.EXTRA_SESSION_RETRYING, false
    )
    val recoveryStatus = extras.getString(
        MediaItems.EXTRA_SESSION_RECOVERY_STATUS
    )
    val actual = extras.getInt(
        MediaItems.EXTRA_SESSION_ACTUAL_HEIGHT,
        _state.value.actualQualityHeight
    )
    _state.value = _state.value.copy(
        actualQualityHeight = actual,
        error = error,
        // Buffering diturunkan dari keadaan nyata, bukan
        // latch lama: retrying ATAU player memang buffering.
        // Rumus lama (retrying || buffering lama) macet true
        // selamanya sesudah sekali buffering.
        buffering = retrying ||
            controller?.playbackState ==
            Player.STATE_BUFFERING,
        recoveryStatus = recoveryStatus,
        hasNext = hasNext,
        hasPrevious = hasPrevious
    )
}

/**
 * Sinkronkan UI dari sesi yang sudah ada (kembali ke aplikasi
 * saat lagu jalan di latar / activity dibuat ulang) murni
 * dari metadata controller.
 */
internal fun PlayerController.resyncFromController(connected: MediaController) {
    if (desiredPlay != null) return
    val item = connected.currentMediaItem
    if (item == null || connected.mediaItemCount == 0) {
        if (_state.value.mode != PlayerMode.NONE) {
            resetUiState()
        }
        return
    }
    if (_state.value.mode != PlayerMode.NONE &&
        _state.value.url ==
        MediaItems.queueEntryOf(item).url
    ) {
        refreshPosition()
        return
    }
    val entry = MediaItems.queueEntryOf(item)
    val extras = item.mediaMetadata.extras
    _state.value = PlayerUiState(
        mode = PlayerMode.MINI,
        title = entry.title,
        uploader = entry.uploader,
        thumbnail = entry.thumbnail,
        quality = qualityOf(item),
        isDash = isDashItem(item),
        extractionMs =
            extras?.getLong(MediaItems.EXTRA_EXTRACTION_MS) ?: 0,
        isPlaying = connected.isPlaying,
        positionMs = connected.currentPosition.coerceAtLeast(0).also { _positionMs.value = it },
        durationMs = knownDurationMs(connected),
        buffering = connected.playbackState ==
            Player.STATE_BUFFERING,
        url = entry.url,
        viewCount = entry.viewCount,
        isLive = entry.isLive ||
            connected.isCurrentMediaItemLive,
        uploaderAvatar = entry.uploaderAvatar,
        uploaderUrl = entry.uploaderUrl,
        description = entry.description,
        likeCount = entry.likeCount,
        uploadDateMs = entry.uploadDateMs,
        ended = connected.playbackState == Player.STATE_ENDED,
        playbackSpeed = connected.playbackParameters.speed,
        hasNext = _state.value.hasNext,
        hasPrevious = _state.value.hasPrevious,
        notificationPermissionDenied =
            _state.value.notificationPermissionDenied,
        liveMode = _state.value.liveMode,
        playWhenReady = connected.playWhenReady,
        videoWidth = connected.videoSize.width,
        videoHeight = connected.videoSize.height
    )
    Log.i("STubePlayback", "resync sesi aktif ke miniplayer")
}
