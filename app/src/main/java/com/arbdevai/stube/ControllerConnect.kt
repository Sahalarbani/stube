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


/** Hubungkan MediaController ke PlaybackService (idempotent). */
internal fun PlayerController.connect(context: Context) {
    val app = context.applicationContext
    // Mode live persist dibaca tiap connect: service yang
    // baru dibuat membaca pref yang sama, toggle yang
    // diganti saat controller lepas tetap terkirim.
    val live = app.getSharedPreferences(
        "stube_player", Context.MODE_PRIVATE
    ).getBoolean("live_mode", false)
    if (_state.value.liveMode != live) {
        _state.value = _state.value.copy(liveMode = live)
    }
    if (controller != null || controllerFuture != null) return
    appContext = app
    expectedDisconnect = false
    val token = SessionToken(
        app, ComponentName(app, PlaybackService::class.java)
    )
    val future = MediaController.Builder(app, token)
        .setListener(object : MediaController.Listener {
            override fun onDisconnected(c: MediaController) {
                Log.i("STubePlayback", "controller terputus")
                if (controller === c) {
                    controller = null
                    controllerFuture = null
                    _player.value = null
                }
                if (!expectedDisconnect &&
                    _state.value.mode != PlayerMode.NONE &&
                    desiredPlay == null
                ) {
                    // Sesi dilepas service (stop panel/
                    // notifikasi): UI tidak menampilkan
                    // player hantu.
                    resetUiState()
                }
            }

            override fun onExtrasChanged(
                c: MediaController,
                extras: Bundle
            ) {
                applySessionExtras(extras)
            }
        })
        .buildAsync()
    controllerFuture = future
    future.addListener({
        try {
            val connected = future.get()
            controller = connected
            _player.value = connected
            connected.addListener(playerListener)
            Log.i(
                "STubePlayback",
                "controller terhubung items=" +
                    connected.mediaItemCount
            )
            applySessionExtras(connected.sessionExtras)
            sendLiveMode(connected, _state.value.liveMode)
            resyncFromController(connected)
            flushIntent(connected)
        } catch (e: Exception) {
            Log.w(
                "STubePlayback",
                "gagal menghubungkan controller: " +
                    e.javaClass.simpleName
            )
            if (controllerFuture === future) {
                controllerFuture = null
            }
            if (_state.value.mode != PlayerMode.NONE) {
                _state.value = _state.value.copy(
                    buffering = false,
                    error = "Gagal menghubungkan pemutar. " +
                        "Coba lagi."
                )
            }
        }
    }, ContextCompat.getMainExecutor(app))
}

/**
 * Lepas controller (activity hancur). Service yang sedang
 * memutar tetap foreground dan jalan; niat user dipertahankan
 * untuk koneksi berikutnya.
 */
internal fun PlayerController.disconnect() {
    expectedDisconnect = true
    controller?.removeListener(playerListener)
    controller = null
    _player.value = null
    controllerFuture?.let { MediaController.releaseFuture(it) }
    controllerFuture = null
}

/** Terapkan niat terakhir berurutan sesudah terhubung. */
internal fun PlayerController.flushIntent(connected: MediaController) {
    desiredPlay?.let { request ->
        desiredPlay = null
        executePlay(connected, request)
    }
    desiredQueue?.let { sync ->
        desiredQueue = null
        sendQueueSync(connected, sync)
    }
    desiredPlayWhenReady?.let { playWhenReady ->
        desiredPlayWhenReady = null
        connected.playWhenReady = playWhenReady
    }
    desiredSeekMs?.let { seekMs ->
        desiredSeekMs = null
        connected.seekTo(seekMs)
    }
    while (pendingNav.isNotEmpty()) {
        if (pendingNav.removeFirst()) {
            connected.seekToNext()
        } else {
            connected.seekToPrevious()
        }
    }
}

/** Next antrean service: perintah standar seekToNext. */
internal fun PlayerController.next() {
    val connected = controller
    if (connected != null) {
        connected.seekToNext()
    } else {
        if (pendingNav.size < 10) pendingNav.addLast(true)
        appContext?.let { connect(it) }
    }
}

/** Prev antrean service: perintah standar seekToPrevious. */
internal fun PlayerController.previous() {
    val connected = controller
    if (connected != null) {
        connected.seekToPrevious()
    } else {
        if (pendingNav.size < 10) pendingNav.addLast(false)
        appContext?.let { connect(it) }
    }
}
