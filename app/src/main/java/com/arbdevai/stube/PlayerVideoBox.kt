package com.arbdevai.stube

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.util.Rational
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient


internal class PlayerGestureState {
    var showControls by mutableStateOf(true)
    var scrubFraction by mutableStateOf<Float?>(null)
    var seekIndicator by mutableStateOf(0)
    var dragDownPx by mutableStateOf(0f)
    var videoScale by mutableStateOf(1f)
    var videoPanX by mutableStateOf(0f)
    var videoPanY by mutableStateOf(0f)
    var gestureIndicator by mutableStateOf<Pair<String, Float>?>(null)
    var gestureTick by mutableStateOf(0)
    var volumeLevel by mutableStateOf<Float?>(null)
    var brightnessLevel by mutableStateOf<Float?>(null)
    var gestureMode by mutableStateOf("")
}

@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.PlayerVideoBox(
    holder: PlayerGestureState,
    state: PlayerUiState,
    fullscreen: Boolean,
    fraction: Float,
    shownPositionMs: Long,
    hasNext: Boolean,
    hasPrevious: Boolean,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onMinimize: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onShowSettings: () -> Unit,
    readVolumeLevel: () -> Float,
    applyVolumeLevel: (Float) -> Unit,
    readBrightnessLevel: () -> Float,
    applyBrightnessLevel: (Float) -> Unit
) {
    val context = LocalContext.current
    with(holder) {
Box(
    modifier = Modifier
        .fillMaxWidth()
        .then(
            if (fullscreen) {
                Modifier.weight(1f)
            } else {
                Modifier
                    .padding(
                        horizontal = Tokens.ScreenMargin,
                        vertical = Tokens.SpaceMd
                    )
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(Tokens.RadiusCard))
                    .border(
                        Tokens.BorderWidth,
                        Tokens.GlassBorder,
                        RoundedCornerShape(Tokens.RadiusCard)
                    )
                    .background(Color.Black)
            }
        )
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            (context as? MainActivity)?.pipSourceRect =
                Rect(
                    bounds.left.toInt(),
                    bounds.top.toInt(),
                    bounds.right.toInt(),
                    bounds.bottom.toInt()
                )
        }
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            (context as? MainActivity)?.pipSourceRect =
                Rect(
                    bounds.left.toInt(),
                    bounds.top.toInt(),
                    bounds.right.toInt(),
                    bounds.bottom.toInt()
                )
        }
        .graphicsLayer {
            translationY = dragDownPx.coerceAtLeast(0f)
            alpha = 1f - (dragDownPx / 600f).coerceIn(0f, 0.4f)
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = { showControls = !showControls },
                onDoubleTap = { offset ->
                    if (offset.x < size.width / 2) {
                        PlayerController.seekBy(-10_000)
                        seekIndicator = -1
                    } else {
                        PlayerController.seekBy(10_000)
                        seekIndicator = 1
                    }
                    showControls = true
                }
            )
        }
        // Satu detector transform untuk semua drag:
        // pinch = zoom+pan focal, 1 jari vertikal kiri
        // = kecerahan, kanan = volume, tengah = pan
        // saat zoom / geser turun miniplayer (non-
        // fullscreen). Tap/double-tap seek detector
        // terpisah di atas; seek bar + tombol anak
        // mengonsumsi sentuhannya sendiri lebih dulu.
        .pointerInput(fullscreen) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                gestureTick++
                val width = size.width.toFloat()
                    .coerceAtLeast(1f)
                val height = size.height.toFloat()
                    .coerceAtLeast(1f)
                if (kotlin.math.abs(zoom - 1f) > 0.001f) {
                    gestureMode = "zoom"
                    val oldScale = videoScale
                    val newScale =
                        PlayerGestures.zoomAfterPinch(
                            oldScale, zoom
                        )
                    val (nextX, nextY) = PlayerGestures
                        .translationAfterTransform(
                            translationX = videoPanX,
                            translationY = videoPanY,
                            centroidX = centroid.x,
                            centroidY = centroid.y,
                            centerX = width / 2f,
                            centerY = height / 2f,
                            oldScale = oldScale,
                            newScale = newScale,
                            panX = pan.x,
                            panY = pan.y,
                            widthPx = width,
                            heightPx = height
                        )
                    videoScale = newScale
                    videoPanX = nextX
                    videoPanY = nextY
                    gestureIndicator =
                        "Zoom ${kotlin.math.round(
                            newScale * 100f
                        ).toInt()}%" to
                            ((newScale - 1f) /
                                (PlayerGestures.MAX_ZOOM - 1f))
                    return@detectTransformGestures
                }
                if (gestureMode.isEmpty() ||
                    gestureMode == "zoom"
                ) {
                    // Drag horizontal bukan gesture kita
                    // (seek bar menangani areanya sendiri).
                    if (kotlin.math.abs(pan.x) >
                        kotlin.math.abs(pan.y) * 1.5f &&
                        videoScale <= 1.01f
                    ) {
                        gestureMode = "ignore"
                        return@detectTransformGestures
                    }
                    gestureMode = when (
                        PlayerGestures.zoneFor(
                            centroid.x / width
                        )
                    ) {
                        GestureZone.BRIGHTNESS -> {
                            brightnessLevel =
                                readBrightnessLevel()
                            "brightness"
                        }
                        GestureZone.VOLUME -> {
                            volumeLevel = readVolumeLevel()
                            "volume"
                        }
                        GestureZone.CENTER -> "center"
                    }
                }
                when (gestureMode) {
                    "brightness" -> {
                        val level = PlayerGestures
                            .levelAfterDrag(
                                brightnessLevel
                                    ?: readBrightnessLevel(),
                                pan.y, height
                            )
                        applyBrightnessLevel(level)
                        val shown = brightnessLevel ?: level
                        gestureIndicator =
                            "Kecerahan " +
                                "${PlayerGestures
                                    .percent(shown)}%" to shown
                    }
                    "volume" -> {
                        val level = PlayerGestures
                            .levelAfterDrag(
                                volumeLevel
                                    ?: readVolumeLevel(),
                                pan.y, height
                            )
                        applyVolumeLevel(level)
                        val shown = volumeLevel ?: level
                        gestureIndicator =
                            "Volume " +
                                "${PlayerGestures
                                    .percent(shown)}%" to shown
                    }
                    "center" -> {
                        if (videoScale > 1.01f) {
                            val (nextX, nextY) =
                                PlayerGestures.clampPan(
                                    videoPanX + pan.x,
                                    videoPanY + pan.y,
                                    videoScale, width, height
                                )
                            videoPanX = nextX
                            videoPanY = nextY
                        } else if (!fullscreen) {
                            dragDownPx = (dragDownPx + pan.y)
                                .coerceAtLeast(0f)
                            if (dragDownPx >
                                Tokens.SwipeDownThreshold
                                    .toPx()
                            ) {
                                dragDownPx = 0f
                                gestureMode = "ignore"
                                onMinimize()
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
) {
    // Permukaan video saja yang di-zoom/pan; kontrol
    // overlay tetap ukuran normal di atasnya.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RectangleShape)
    ) {
        PlayerSurface(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = videoScale
                    scaleY = videoScale
                    translationX = videoPanX
                    translationY = videoPanY
                }
        )
    }

    if (seekIndicator != 0) {
        Box(
            modifier = Modifier
                .align(
                    if (seekIndicator < 0) {
                        Alignment.CenterStart
                    } else {
                        Alignment.CenterEnd
                    }
                )
                .padding(Tokens.SpaceXl)
                .clip(CircleShape)
                .background(Tokens.ControlScrim)
                .padding(
                    horizontal = Tokens.SpaceMd,
                    vertical = Tokens.SpaceSm
                )
        ) {
            Text(
                if (seekIndicator < 0) "-10 dtk" else "+10 dtk",
                color = Color.White,
                fontSize = Tokens.TextMeta,
                fontWeight = FontWeight.Bold
            )
        }
    }

    // Indikator gesture glass netral: ikon + label
    // persen + track merah, hilang sendiri 900ms
    // sesudah gesture berhenti.
    gestureIndicator?.let { (label, level) ->
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .width(Tokens.GestureIndicatorWidth)
                .clip(RoundedCornerShape(Tokens.RadiusCard))
                .background(Tokens.GlassFillStrong)
                .border(
                    Tokens.BorderWidth,
                    Tokens.GlassBorder,
                    RoundedCornerShape(Tokens.RadiusCard)
                )
                .padding(Tokens.SpaceMd),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painterResource(
                    when {
                        label.startsWith("Volume") ->
                            R.drawable.ic_volume
                        label.startsWith("Kecerahan") ->
                            R.drawable.ic_brightness
                        else -> R.drawable.ic_zoom
                    }
                ),
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(Tokens.IconSize)
            )
            Spacer(Modifier.height(Tokens.SpaceSm))
            Text(
                label,
                color = Color.White,
                fontSize = Tokens.TextMeta,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(Tokens.SpaceSm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Tokens.GestureTrackHeight)
                    .clip(RoundedCornerShape(Tokens.RadiusPill))
                    .background(Tokens.TrackInactive)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(level.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(
                            RoundedCornerShape(
                                Tokens.RadiusPill
                            )
                        )
                        .background(Tokens.Accent)
                )
            }
        }
    }

    if (state.buffering && state.error == null) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = Tokens.Accent
            )
            // Status pemulihan jujur, bukan spinner
            // tanpa kata saat stream diperbaiki.
            state.recoveryStatus?.let { status ->
                Spacer(Modifier.height(Tokens.SpaceMd))
                Text(
                    status,
                    color = Color.White,
                    fontSize = Tokens.TextMeta,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    if (showControls || state.error != null || state.ended) {
        // Gradasi atas/bawah agar ikon terbaca di video terang.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.55f)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(Tokens.SpaceSm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!fullscreen) {
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier
                        .size(Tokens.OverlayButtonSize)
                        .clip(CircleShape)
                        .background(Tokens.ControlScrim)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_chevron_down),
                        contentDescription = "Kecilkan jadi miniplayer",
                        tint = Color.White,
                        modifier = Modifier.size(Tokens.IconSize)
                    )
                }
            }
            if (state.isLive) {
                Spacer(Modifier.width(Tokens.SpaceSm))
                LiveBadge()
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(Tokens.RadiusPill))
                    .background(Tokens.GlassFillStrong)
                    .border(
                        Tokens.BorderWidth,
                        Tokens.GlassBorder,
                        RoundedCornerShape(Tokens.RadiusPill)
                    )
                    .clickable { onShowSettings() }
                    .padding(
                        horizontal = Tokens.SpaceMd,
                        vertical = Tokens.SpaceSm
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    // Label AKTUAL: DASH manual 720
                    // boleh sedang memutar 360 saat
                    // jaringan seret, pill jujur.
                    if (state.actualQualityHeight > 0) {
                        "${state.actualQualityHeight}p"
                    } else {
                        state.quality?.label ?: "Kualitas"
                    },
                    color = Color.White,
                    fontSize = Tokens.TextMeta,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(Tokens.SpaceSm))
                Icon(
                    painterResource(R.drawable.ic_settings),
                    contentDescription = "Pengaturan putar",
                    tint = Color.White,
                    modifier = Modifier.size(Tokens.IconSizeSmall)
                )
            }
        }

        // Tengah: prev / play-pause lingkaran merah / next.
        // Saat error/ended tengah diganti aksi pemulihan.
        when {
            state.error != null -> Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(Tokens.SpaceLg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    state.error,
                    color = Color.White,
                    fontSize = Tokens.TextBody,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(Tokens.SpaceMd))
                ActionPill(label = "Coba lagi") {
                    PlayerController.retry()
                }
            }
            state.ended -> Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =
                    Arrangement.spacedBy(Tokens.SpaceXl)
            ) {
                IconButton(
                    onClick = { PlayerController.replay() },
                    modifier = Modifier
                        .size(Tokens.OverlayPlaySize)
                        .clip(CircleShape)
                        .background(Tokens.Accent)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_replay),
                        contentDescription = "Putar lagi",
                        tint = Color.White,
                        modifier =
                            Modifier.size(Tokens.OverlayPlayIconSize)
                    )
                }
                if (hasNext) {
                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(Tokens.OverlayButtonSize)
                            .clip(CircleShape)
                            .background(Tokens.ControlScrim)
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_skip_next),
                            contentDescription = "Video berikutnya",
                            tint = Color.White,
                            modifier = Modifier.size(Tokens.IconSize)
                        )
                    }
                }
            }
            !state.buffering -> Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =
                    Arrangement.spacedBy(Tokens.SpaceXl)
            ) {
                IconButton(
                    onClick = onPrevious,
                    enabled = hasPrevious,
                    modifier = Modifier
                        .size(Tokens.OverlayButtonSize)
                        .clip(CircleShape)
                        .background(Tokens.ControlScrim)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_skip_previous),
                        contentDescription = "Video sebelumnya",
                        tint = if (hasPrevious) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(Tokens.IconSize)
                    )
                }
                IconButton(
                    onClick = { PlayerController.togglePlayPause() },
                    modifier = Modifier
                        .size(Tokens.OverlayPlaySize)
                        .clip(CircleShape)
                        .background(Tokens.Accent)
                ) {
                    if (state.isPlaying) {
                        Icon(
                            painterResource(R.drawable.ic_pause),
                            contentDescription = "Jeda",
                            tint = Color.White,
                            modifier = Modifier.size(
                                Tokens.OverlayPlayIconSize
                            )
                        )
                    } else {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(
                                Tokens.OverlayPlayIconSize
                            )
                        )
                    }
                }
                IconButton(
                    onClick = onNext,
                    enabled = hasNext,
                    modifier = Modifier
                        .size(Tokens.OverlayButtonSize)
                        .clip(CircleShape)
                        .background(Tokens.ControlScrim)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_skip_next),
                        contentDescription = "Video berikutnya",
                        tint = if (hasNext) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(Tokens.IconSize)
                    )
                }
            }
        }

        // Bawah overlay: waktu + fullscreen + seek bar tipis.
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = Tokens.SpaceMd)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (state.isLive) {
                        "Siaran langsung"
                    } else {
                        formatDuration(shownPositionMs / 1000) +
                            " / " +
                            formatDuration(state.durationMs / 1000)
                    },
                    color = Color.White,
                    fontSize = Tokens.TextCaption,
                    fontWeight = FontWeight.Medium
                )
                if (scrubFraction != null) {
                    Spacer(Modifier.width(Tokens.SpaceSm))
                    Text(
                        formatDuration(shownPositionMs / 1000),
                        color = Tokens.Accent,
                        fontSize = Tokens.TextCaption,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.size(Tokens.OverlayButtonSize)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_fullscreen),
                        contentDescription = "Layar penuh",
                        tint = Color.White,
                        modifier = Modifier.size(Tokens.IconSize)
                    )
                }
            }
            if (!state.isLive && state.durationMs > 0) {
                SeekBar(
                    fraction = fraction,
                    onScrub = { scrubFraction = it },
                    onScrubFinished = { target ->
                        PlayerController.seekTo(
                            (target * state.durationMs).toLong()
                        )
                        scrubFraction = null
                        showControls = true
                    }
                )
            } else {
                Spacer(Modifier.height(Tokens.SpaceSm))
            }
        }
    }
    }
}
}
