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


internal fun PlaybackService.sessionCallback(): MediaSession.Callback =
    object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            Log.i(
                "STubePlayback",
                "controller masuk: ${controller.packageName}"
            )
            val builder = MediaSession.ConnectionResult
                .AcceptedResultBuilder(session, controller)
            // Sinkron antrean hanya untuk aplikasi sendiri;
            // controller luar (panel/headset) cukup perintah
            // standar Player.
            if (controller.packageName == packageName) {
                builder.setAvailableSessionCommands(
                    MediaSession.ConnectionResult
                        .DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(syncQueueCommand)
                        .add(setLiveModeCommand)
                        .build()
                )
            }
            return builder.build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction ==
                MediaItems.ACTION_SET_LIVE_MODE &&
                controller.packageName == packageName
            ) {
                applyLiveMode(
                    args.getBoolean(
                        MediaItems.EXTRA_LIVE_MODE, false
                    )
                )
                return Futures.immediateFuture(
                    SessionResult(SessionResult.RESULT_SUCCESS)
                )
            }
            if (customCommand.customAction ==
                MediaItems.ACTION_SYNC_QUEUE &&
                controller.packageName == packageName
            ) {
                val sync = MediaItems.decodeQueueSync(args)
                // Toggle autoplay adalah niat global user:
                // selalu diterapkan walau sinkron antreannya
                // untuk video yang belum jadi current.
                if (sync != null) {
                    queue.autoplay = sync.autoplay
                }
                val accepted = sync != null &&
                    queue.syncUpcoming(
                        sync.currentUrl, sync.upcoming,
                        sync.autoplay
                    )
                if (!accepted && sync != null) {
                    pendingSync = sync
                }
                Log.i(
                    "STubeQueue",
                    "sinkron antrean diterima=$accepted " +
                        "menunggu=${pendingSync != null} " +
                        "upcoming=${queue.upcoming.size} " +
                        "autoplay=${queue.autoplay}"
                )
                if (accepted) {
                    if (prefetched?.first !=
                        queue.peekNext()?.url
                    ) {
                        prefetched = null
                    }
                    publishSessionExtras()
                    schedulePrefetchCheck()
                }
                return Futures.immediateFuture(
                    SessionResult(
                        if (sync != null) {
                            SessionResult.RESULT_SUCCESS
                        } else {
                            SessionResult.RESULT_ERROR_INVALID_STATE
                        }
                    )
                )
            }
            Log.w(
                "STubePlayback",
                "custom command ditolak: " +
                    customCommand.customAction +
                    " dari ${controller.packageName}"
            )
            return Futures.immediateFuture(
                SessionResult(
                    SessionResult.RESULT_ERROR_NOT_SUPPORTED
                )
            )
        }
    }

/**
 * Tombol panel/notifikasi: prev/next/stop perintah STANDAR
 * Player, enabled hanya bila antrean punya tujuannya.
 * Play/pause ditambah DefaultMediaNotificationProvider.
 */
internal fun PlaybackService.mediaButtons(): List<CommandButton> = listOf(
    CommandButton.Builder(CommandButton.ICON_PREVIOUS)
        .setDisplayName("Sebelumnya")
        .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS)
        .setEnabled(queue.hasPrevious)
        .build(),
    CommandButton.Builder(CommandButton.ICON_NEXT)
        .setDisplayName("Berikutnya")
        .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT)
        .setEnabled(queue.hasNext)
        .build(),
    CommandButton.Builder(CommandButton.ICON_STOP)
        .setDisplayName("Berhenti")
        .setPlayerCommand(Player.COMMAND_STOP)
        .setEnabled((exo?.mediaItemCount ?: 0) > 0)
        .build()
)







internal fun PlaybackService.onGetSession(
    controllerInfo: MediaSession.ControllerInfo
): MediaSession? = session

internal fun PlaybackService.onTaskRemoved(rootIntent: Intent?) {
    val player = exo
    val stop = player == null || PlaybackPolicy
        .shouldStopOnTaskRemoved(
            player.playWhenReady, player.mediaItemCount
        )
    Log.i(
        "STubePlayback",
        "task removed stop=$stop " +
            "playWhenReady=${player?.playWhenReady}"
    )
    if (stop) {
        stopPlayback()
        stopSelf()
    } else {
        super.onTaskRemoved(rootIntent)
    }
}
