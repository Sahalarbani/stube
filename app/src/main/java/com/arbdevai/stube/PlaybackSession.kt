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
 * Keadaan service yang tidak terbaca dari Player standar.
 * Sekaligus menyegarkan tombol panel + memberi tahu
 * controller perintah next/prev/stop yang tersedia berubah
 * mengikuti antrean.
 */
internal fun PlaybackService.publishSessionExtras() {
    val extras = Bundle().apply {
        finalError?.let {
            putString(MediaItems.EXTRA_SESSION_ERROR, it)
        }
        putBoolean(
            MediaItems.EXTRA_SESSION_RETRYING, retryPending
        )
        recoveryStatus?.let {
            putString(
                MediaItems.EXTRA_SESSION_RECOVERY_STATUS, it
            )
        }
        putBoolean(
            MediaItems.EXTRA_SESSION_HAS_NEXT, queue.hasNext
        )
        putBoolean(
            MediaItems.EXTRA_SESSION_HAS_PREVIOUS,
            queue.hasPrevious
        )
        putInt(
            MediaItems.EXTRA_SESSION_ACTUAL_HEIGHT,
            actualQualityHeight
        )
    }
    session?.let {
        it.setSessionExtras(extras)
        it.setMediaButtonPreferences(mediaButtons())
    }
    queuePlayer?.notifyCommandsChanged()
}
