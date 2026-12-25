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


internal fun PlayerController.switchQuality(context: Context, quality: QualityOption) {
    val video = resolved ?: return
    qualityAutoPref = false
    qualityHeightPref = quality.height
    saveQualityPref(context)
    // Manual = KUNCI persis: min+max selector sama di rep
    // yang ada, segment berikut pindah ke tinggi pilihan,
    // buffer tidak dibuang. Cap saja terbukti di HP manual
    // 1080 aktual tetap 720 (selector adaptif memilih
    // bawah), user menilai kualitas tidak berubah.
    val connectedDash = controller
    if (_state.value.isDash && connectedDash != null &&
        desiredPlay == null
    ) {
        val lock = PlaybackPolicy.effectiveLockHeight(
            quality.height,
            video.adaptive?.video?.map { it.height }
                .orEmpty()
        )
        connectedDash.trackSelectionParameters =
            connectedDash.trackSelectionParameters
                .buildUpon()
                .clearVideoSizeConstraints()
                .setMinVideoSize(0, lock)
                .setMaxVideoSize(10_000, lock)
                .build()
        _state.value = _state.value.copy(
            quality = quality, qualityAuto = false
        )
        Log.i(
            "STubeDash",
            "manual kunci=${quality.height}p " +
                "cap selector, tanpa setMediaItem"
        )
        return
    }
    _state.value = _state.value.copy(
        quality = quality, buffering = true,
        qualityAuto = false
    )
    desiredPlay?.let {
        desiredPlay = it.copy(
            quality = quality,
            dashCapHeight = quality.height,
            dashLockHeight = quality.height
        )
        return
    }
    val connected = controller
    if (connected == null) {
        desiredPlay = PlayerController.PlayRequest(
            video = video, quality = quality,
            dashCapHeight = quality.height,
            dashLockHeight = quality.height,
            startPositionMs = _state.value.positionMs
        )
        connect(context)
        return
    }
    val position = connected.currentPosition
    val wasPlaying = connected.playWhenReady
    // Progressive (bukan DASH): ganti format memang
    // setMediaItem, useDash=false bawaan.
    _state.value = _state.value.copy(isDash = false)
    connected.setMediaItem(
        MediaItems.buildMediaItem(video, quality), position
    )
    connected.prepare()
    connected.playWhenReady = wasPlaying
}

/** Mode Auto: tersimpan, langsung terapkan cap auto. */
internal fun PlayerController.setAutoQuality(context: Context) {
    qualityAutoPref = true
    saveQualityPref(context)
    _state.value = _state.value.copy(qualityAuto = true)
    val video = resolved ?: return
    // DASH Auto: cap selector dari kecepatan resolve +
    // cap sesi, adaptasi selector yang bekerja, tanpa
    // setMediaItem/buffer reset.
    val connectedDash = controller
    if (_state.value.isDash && connectedDash != null &&
        desiredPlay == null
    ) {
        loadQualityPref(context)
        val cap = qualityCap(video.extractionMs)
        connectedDash.trackSelectionParameters =
            connectedDash.trackSelectionParameters
                .buildUpon()
                .clearVideoSizeConstraints()
                .setMaxVideoSize(10_000, cap)
                .build()
        Log.i(
            "STubeDash",
            "auto cap selector=${cap}p tanpa setMediaItem"
        )
        return
    }
    val quality = PlaybackPolicy.pickQuality(
        video.qualities, qualityCap(video.extractionMs)
    ) ?: return
    if (quality.height != _state.value.quality?.height) {
        // Terapkan tanpa mengubah preferensi jadi manual.
        val auto = qualityAutoPref
        switchQuality(context, quality)
        qualityAutoPref = auto
        saveQualityPref(context)
        _state.value = _state.value.copy(qualityAuto = true)
    }
}
