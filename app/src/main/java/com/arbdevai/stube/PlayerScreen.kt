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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandedPlayer(
    state: PlayerUiState,
    fullscreen: Boolean,
    upNext: List<VideoItem>,
    queueMode: QueueMode,
    onQueueModeChange: (QueueMode) -> Unit,
    queueNotice: String?,
    queueBuilding: Boolean,
    onRetryQueue: () -> Unit,
    autoplay: Boolean,
    hasNext: Boolean,
    hasPrevious: Boolean,
    manualQueueTitle: String? = null,
    onChannelClick: () -> Unit = {},
    onOpenNextChannel: (VideoItem) -> Unit = {},
    onOpenNext: (VideoItem) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    openErrorState: OpenErrorState,
    onToggleAutoplay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    commentsOpen: Boolean = false,
    onCommentsOpenChange: (Boolean) -> Unit = {},
    onSettingsOpenChange: (Boolean) -> Unit = {},
    onMinimize: () -> Unit,
    onBackground: () -> Unit
) {
    val context = LocalContext.current
    var showControls by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    // Posisi saat seek bar digeser: pratinjau waktu tampil, seek
    // sekali saat jari dilepas.
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    // Indikator double-tap: -1 kiri, +1 kanan, 0 tidak tampil.
    var seekIndicator by remember { mutableStateOf(0) }
    var dragDownPx by remember { mutableStateOf(0f) }
    // Gesture v0.16.0 (PlayerGestures murni): pinch zoom +
    // pan, geser vertikal kiri kecerahan, kanan volume,
    // tengah geser turun miniplayer / pan saat zoom.
    // Indikator glass: label + persen + track.
    var videoScale by remember { mutableStateOf(1f) }
    var videoPanX by remember { mutableStateOf(0f) }
    var videoPanY by remember { mutableStateOf(0f) }
    var gestureIndicator by remember {
        mutableStateOf<Pair<String, Float>?>(null)
    }
    var gestureTick by remember { mutableStateOf(0) }
    var volumeLevel by remember { mutableStateOf<Float?>(null) }
    var brightnessLevel by remember { mutableStateOf<Float?>(null) }
    // Mode gesture berjalan; direset sesudah jari diam
    // (detector transform tidak memberi callback selesai).
    var gestureMode by remember { mutableStateOf("") }
    // Kecerahan jendela asli sebelum gesture pertama,
    // dipulihkan saat player ditinggal agar aplikasi lain
    // di STube tidak ikut redup/terang.
    var originalBrightness by remember {
        mutableStateOf<Float?>(null)
    }
    LaunchedEffect(showSettings) {
        onSettingsOpenChange(showSettings)
    }
    // Indikator hilang + mode reset sesudah gesture berhenti.
    LaunchedEffect(gestureTick) {
        if (gestureTick > 0) {
            delay(900)
            gestureIndicator = null
            gestureMode = ""
            if (dragDownPx > 0f) dragDownPx = 0f
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val activity = context as? Activity
            val original = originalBrightness
            if (activity != null && original != null) {
                val attrs = activity.window.attributes
                attrs.screenBrightness = original
                activity.window.attributes = attrs
            }
            onSettingsOpenChange(false)
        }
    }

    // Kontrol hilang sendiri saat memutar; tetap tampil saat
    // pause/buffering/error/ended/scrub agar user tidak kehilangan
    // tombol yang sedang dibutuhkan.
    LaunchedEffect(
        showControls, state.isPlaying, state.buffering,
        state.error, state.ended, scrubFraction
    ) {
        if (showControls && state.isPlaying && !state.buffering &&
            state.error == null && !state.ended && scrubFraction == null
        ) {
            delay(3_000)
            showControls = false
        }
    }
    LaunchedEffect(seekIndicator) {
        if (seekIndicator != 0) {
            delay(600)
            seekIndicator = 0
        }
    }
    // Video baru: kontrol tampil lagi, zoom kembali normal
    // (zoom video lama tidak boleh menimpa video berikutnya).
    LaunchedEffect(state.url) {
        showControls = true
        videoScale = 1f
        videoPanX = 0f
        videoPanY = 0f
    }

    // Komentar Rilis D: kartu preview + sheet. Fetch halaman
    // pertama di latar 1,5 dtk sesudah video tampil (preview
    // ala YouTube ori pilihan user), tidak menahan ekstraksi/
    // playback; ganti video membatalkan lewat key LaunchedEffect
    // + state remember per URL. Sheet memakai data sama.
    var commentsData by remember(state.url) {
        mutableStateOf<CommentsData?>(null)
    }
    var commentsLoading by remember(state.url) {
        mutableStateOf(false)
    }
    var commentsError by remember(state.url) {
        mutableStateOf<String?>(null)
    }
    var commentsLoadingMore by remember(state.url) {
        mutableStateOf(false)
    }
    var commentsMoreError by remember(state.url) {
        mutableStateOf(false)
    }
    val commentsScope = rememberCoroutineScope()
    fun loadComments(force: Boolean = false) {
        if (commentsLoading) return
        val url = state.url
        if (url.isBlank()) return
        commentsLoading = true
        commentsError = null
        commentsScope.launch {
            try {
                val data = CommentsRepo.first(url, force)
                if (url == state.url) commentsData = data
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(
                    "STubeComments",
                    "first gagal: ${e.message}"
                )
                if (url == state.url) {
                    commentsError = "Komentar gagal dimuat."
                }
            } finally {
                if (url == state.url) commentsLoading = false
            }
        }
    }
    fun loadMoreComments() {
        val data = commentsData ?: return
        if (!CommentsMerge.shouldLoadMore(
                hasNextPage = data.nextPage != null,
                loadingMore = commentsLoadingMore,
                moreError = commentsMoreError,
                itemCount = data.items.size
            )
        ) return
        commentsLoadingMore = true
        commentsScope.launch {
            try {
                val updated = CommentsRepo.more(data)
                if (updated.url == state.url) {
                    commentsData = updated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(
                    "STubeComments",
                    "more gagal: ${e.message}"
                )
                if (data.url == state.url) {
                    commentsMoreError = true
                }
            } finally {
                if (data.url == state.url) {
                    commentsLoadingMore = false
                }
            }
        }
    }
    // Preview mengalah related (syarat merge roxmax):
    // fetch komentar latar tidak berebut jaringan jittery
    // dengan pembangunan antrean/related. Tunggu antrean
    // selesai, batas 20 dtk sejalan deadline related;
    // ketuk kartu manual tetap fetch langsung (niat user).
    val queueBuildingNow by rememberUpdatedState(queueBuilding)
    LaunchedEffect(state.url) {
        onCommentsOpenChange(false)
        val hit = CommentsRepo.cached(state.url)
        if (hit != null) {
            commentsData = hit
        } else {
            delay(1_500)
            var waitedMs = 0L
            while (queueBuildingNow && waitedMs < 20_000L) {
                delay(500)
                waitedMs += 500
            }
            if (waitedMs > 0L) {
                Log.i(
                    "STubeComments",
                    "preview mengalah related ${waitedMs}ms " +
                        "antreanMasihJalan=$queueBuildingNow"
                )
            }
            loadComments()
        }
    }

    val livePositionMs by PlayerController.positionMs
        .collectAsState()
    val fraction = if (state.durationMs > 0) {
        scrubFraction ?: (livePositionMs.toFloat() / state.durationMs)
            .coerceIn(0f, 1f)
    } else {
        0f
    }
    val shownPositionMs = (fraction * state.durationMs).toLong()

    // --- Adapter gesture: volume stream musik + kecerahan
    // jendela aplikasi saja (bukan Settings.System, tanpa
    // izin khusus). Nilai awal dibaca ulang tiap gesture
    // baru agar tombol volume fisik tidak ditimpa nilai basi.
    fun readVolumeLevel(): Float {
        val audio = context.getSystemService(
            Context.AUDIO_SERVICE
        ) as? AudioManager ?: return volumeLevel ?: 0.5f
        return PlayerGestures.volumeFraction(
            audio.getStreamVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamMinVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        )
    }
    fun applyVolumeLevel(level: Float) {
        val audio = context.getSystemService(
            Context.AUDIO_SERVICE
        ) as? AudioManager ?: return
        val index = PlayerGestures.volumeIndex(
            level,
            audio.getStreamMinVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        )
        // Tanpa FLAG_SHOW_UI: indikator glass sendiri yang
        // tampil, bukan panel volume sistem menimpa video.
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0)
        volumeLevel = PlayerGestures.volumeFraction(
            index,
            audio.getStreamMinVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        )
    }
    fun readBrightnessLevel(): Float {
        brightnessLevel?.let { return it }
        val activity = context as? Activity
        val windowLevel = activity?.window?.attributes
            ?.screenBrightness ?: -1f
        if (windowLevel >= 0f) return windowLevel.coerceIn(0f, 1f)
        val system = try {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS
            ) / 255f
        } catch (e: Exception) {
            0.5f
        }
        return system.coerceIn(0f, 1f)
    }
    fun applyBrightnessLevel(level: Float) {
        val activity = context as? Activity ?: return
        if (originalBrightness == null) {
            originalBrightness =
                activity.window.attributes.screenBrightness
        }
        val clamped = PlayerGestures.clampBrightness(level)
        val attrs = activity.window.attributes
        attrs.screenBrightness = clamped
        activity.window.attributes = attrs
        brightnessLevel = clamped
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Tokens.BackgroundBrush)
            .then(if (fullscreen) Modifier else Modifier.statusBarsPadding())
    ) {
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
                            .clickable { showSettings = true }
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

        if (!fullscreen) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    horizontal = Tokens.ScreenMargin,
                    vertical = Tokens.SpaceXs
                ),
                verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
            ) {
                item {
                    Column {
                        Text(
                            state.title,
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextTitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(Tokens.SpaceSm))
                        Row(
                            verticalAlignment =
                                Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                onChannelClick()
                            }
                        ) {
                            ChannelAvatar(
                                state.uploader,
                                state.uploaderAvatar,
                                Tokens.AvatarSizeSmall
                            )
                            Spacer(Modifier.width(Tokens.SpaceSm))
                            Text(
                                buildString {
                                    append(state.uploader)
                                    if (state.viewCount > 0) {
                                        append("  •  ")
                                        append(formatCount(state.viewCount))
                                        append(" x ditonton")
                                    }
                                    append("  •  ekstraksi ")
                                    append(state.extractionMs)
                                    append(" ms")
                                },
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextMeta,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        DescriptionBlock(state)
                        CommentsPreviewCard(
                            data = commentsData,
                            loading = commentsLoading,
                            error = commentsError
                        ) {
                                if (commentsData == null &&
                                    !commentsLoading
                                ) {
                                    loadComments(
                                        force = commentsError != null
                                    )
                                }
                                onCommentsOpenChange(true)
                            }
                        val openError = openErrorState.message
                        if (openError != null) {
                            Spacer(Modifier.height(Tokens.SpaceMd))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(
                                        RoundedCornerShape(
                                            Tokens.RadiusThumb
                                        )
                                    )
                                    .background(Tokens.GlassFill)
                                    .border(
                                        Tokens.BorderWidth,
                                        Tokens.Error,
                                        RoundedCornerShape(
                                            Tokens.RadiusThumb
                                        )
                                    )
                                    .padding(Tokens.SpaceMd),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    openError,
                                    color = Tokens.Error,
                                    fontSize = Tokens.TextMeta,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    openErrorState.clear()
                                    PlayerController.replay()
                                }) {
                                    Text("Putar lagi", color = Tokens.Accent)
                                }
                                TextButton(onClick = {
                                    openErrorState.clear()
                                }) {
                                    Text("Tutup", color = Tokens.Accent)
                                }
                            }
                        }
                        Spacer(Modifier.height(Tokens.SpaceMd))
                        LazyRow(
                            horizontalArrangement =
                                Arrangement.spacedBy(Tokens.SpaceSm)
                        ) {
                            item {
                                ActionPill(
                                    label = "Background",
                                    iconRes = R.drawable.ic_headphones
                                ) { onBackground() }
                            }
                            item {
                                ActionPill(
                                    label = "Bagikan",
                                    iconRes = R.drawable.ic_share
                                ) {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "${state.title}\n${state.url}"
                                        )
                                    }
                                    context.startActivity(
                                        Intent.createChooser(
                                            send, "Bagikan video"
                                        )
                                    )
                                }
                            }
                            item {
                                ActionPill(
                                    label = if (autoplay) {
                                        "Autoplay nyala"
                                    } else {
                                        "Autoplay mati"
                                    }
                                ) { onToggleAutoplay() }
                            }
                            item {
                                ActionPill(
                                    label = if (state.liveMode) {
                                        "Mode live nyala"
                                    } else {
                                        "Mode live mati"
                                    }
                                ) {
                                    PlayerController.setLiveMode(
                                        context, !state.liveMode
                                    )
                                }
                            }
                        }
                        if (state.notificationPermissionDenied) {
                            Spacer(Modifier.height(Tokens.SpaceSm))
                            Text(
                                "Izin notifikasi mati: panel media " +
                                    "di status bar mungkin tidak " +
                                    "tampil. Nyalakan di Pengaturan " +
                                    "aplikasi STube > Notifikasi.",
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextCaption
                            )
                        }
                    }
                }
                // Header Berikutnya + chip mode antrean campuran.
                // Chip selalu tampil agar mode bisa diganti walau
                // antrean sedang dibangun/kosong; pilihan diingat
                // (SharedPreferences) dan langsung me-rerank.
                item {
                    Column {
                        Row(
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            Text(
                                manualQueueTitle ?: "Berikutnya",
                                color = Tokens.TextPrimary,
                                fontSize = Tokens.TextBody,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (manualQueueTitle == null) {
                            QueueMode.entries.forEach { mode ->
                                CategoryChip(
                                    label = mode.label,
                                    selected = mode == queueMode
                                ) { onQueueModeChange(mode) }
                                Spacer(
                                    Modifier.width(Tokens.SpaceSm)
                                )
                            }
                            }
                        }
                        if (upNext.isEmpty() && queueBuilding) {
                            Spacer(Modifier.height(Tokens.SpaceSm))
                            Text(
                                "Menyiapkan antrean…",
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextMeta
                            )
                        }
                        if (queueNotice != null) {
                            Spacer(Modifier.height(Tokens.SpaceSm))
                            Row(
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Text(
                                    queueNotice,
                                    color = Tokens.TextSecondary,
                                    fontSize = Tokens.TextMeta,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRetryQueue) {
                                    Text(
                                        "Coba lagi",
                                        color = Tokens.Accent
                                    )
                                }
                            }
                        }
                    }
                }
                if (upNext.isNotEmpty()) {
                    items(upNext, key = { it.url }) { video ->
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenNext(video) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .width(Tokens.NextThumbWidth)
                                        .aspectRatio(16f / 9f)
                                        .clip(
                                            RoundedCornerShape(
                                                Tokens.RadiusThumb
                                            )
                                        )
                                        .background(Tokens.ThumbPlaceholder)
                                ) {
                                    Thumbnail(
                                        video.thumbnail,
                                        Modifier.fillMaxSize()
                                    )
                                    when {
                                        video.isLive -> LiveBadge(
                                            Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(Tokens.SpaceXs)
                                        )
                                        video.durationSec > 0 ->
                                            DurationBadge(
                                                formatDuration(
                                                    video.durationSec
                                                ),
                                                Modifier
                                                    .align(
                                                        Alignment.BottomEnd
                                                    )
                                                    .padding(Tokens.SpaceXs)
                                            )
                                    }
                                }
                                Spacer(Modifier.width(Tokens.SpaceMd))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        video.title,
                                        color = Tokens.TextPrimary,
                                        fontSize = Tokens.TextMeta,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(Tokens.SpaceXs))
                                    Text(
                                        buildString {
                                            append(video.uploader)
                                            if (video.viewCount > 0) {
                                                append("  •  ")
                                                append(
                                                    formatCount(video.viewCount)
                                                )
                                                append(" x ditonton")
                                            }
                                        },
                                        color = Tokens.TextSecondary,
                                        fontSize = Tokens.TextCaption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.clickable {
                                            onOpenNextChannel(video)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(Tokens.SpaceLg)) }
            }
        }
    }

    if (commentsOpen && !fullscreen) {
        CommentsSheet(
            data = commentsData,
            loading = commentsLoading,
            error = commentsError,
            loadingMore = commentsLoadingMore,
            moreError = commentsMoreError,
            onClose = { onCommentsOpenChange(false) },
            onRetry = {
                CommentsRepo.evict(state.url)
                loadComments(force = true)
            },
            onRetryMore = {
                commentsMoreError = false
                loadMoreComments()
            },
            onLoadMore = { loadMoreComments() },
            onSeek = { sec ->
                PlayerController.seekTo(sec * 1000L)
                onCommentsOpenChange(false)
            }
        )
    }

    if (showSettings) {
        ModalBottomSheet(
            onDismissRequest = { showSettings = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = Tokens.GlassFillStrong
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.SpaceMd
                    )
            ) {
                Text(
                    "Kualitas" +
                        if (state.actualQualityHeight > 0) {
                            " • aktual " +
                                "${state.actualQualityHeight}p"
                        } else {
                            ""
                        },
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextBody,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Manual terkunci persis pilihan; " +
                        "Auto menyesuaikan jaringan.",
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextCaption
                )
                Spacer(Modifier.height(Tokens.SpaceSm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Tokens.RadiusThumb))
                        .background(
                            if (state.qualityAuto) {
                                Tokens.Accent.copy(alpha = 0.18f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable {
                            showSettings = false
                            PlayerController.setAutoQuality(context)
                        }
                        .padding(
                            horizontal = Tokens.SpaceMd,
                            vertical = Tokens.SpaceMd
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Auto",
                        color = Tokens.TextPrimary,
                        fontSize = Tokens.TextBody,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.qualityAuto) {
                        Text(
                            "aktif",
                            color = Tokens.Accent,
                            fontSize = Tokens.TextMeta,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                state.qualities.forEach { quality ->
                    val active = !state.qualityAuto &&
                        quality.height == state.quality?.height
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Tokens.RadiusThumb))
                            .background(
                                if (active) {
                                    Tokens.Accent.copy(alpha = 0.18f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable {
                                showSettings = false
                                PlayerController.switchQuality(
                                    context, quality
                                )
                            }
                            .padding(
                                horizontal = Tokens.SpaceMd,
                                vertical = Tokens.SpaceMd
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            quality.label,
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextBody,
                            modifier = Modifier.weight(1f)
                        )
                        if (active) {
                            Text(
                                "aktif",
                                color = Tokens.Accent,
                                fontSize = Tokens.TextMeta,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Tokens.SpaceLg))
                Text(
                    "Kecepatan putar",
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextBody,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(Tokens.SpaceSm))
                LazyRow(
                    horizontalArrangement =
                        Arrangement.spacedBy(Tokens.SpaceSm)
                ) {
                    items(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)) { speed ->
                        val active = state.playbackSpeed == speed
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(Tokens.RadiusPill))
                                .background(
                                    if (active) {
                                        Tokens.Accent
                                    } else {
                                        Tokens.GlassFill
                                    }
                                )
                                .border(
                                    Tokens.BorderWidth,
                                    Tokens.GlassBorder,
                                    RoundedCornerShape(Tokens.RadiusPill)
                                )
                                .clickable {
                                    PlayerController.setPlaybackSpeed(speed)
                                }
                                .padding(
                                    horizontal = Tokens.SpaceMd,
                                    vertical = Tokens.SpaceSm
                                )
                        ) {
                            Text(
                                if (speed == 1f) {
                                    "Normal"
                                } else {
                                    "${speed}x".replace(".0", "")
                                },
                                color = Color.White,
                                fontSize = Tokens.TextMeta,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Tokens.SpaceXl))
            }
        }
    }
}

/**
 * Seek bar tipis merah ala YouTube: area sentuh tinggi, track 3dp,
 * thumb kecil. Tap = lompat, geser = scrub dengan pratinjau waktu
 * di overlay, seek sekali saat jari dilepas.
 */
@Composable
fun SeekBar(
    fraction: Float,
    onScrub: (Float) -> Unit,
    onScrubFinished: (Float) -> Unit
) {
    var widthPx by remember { mutableStateOf(1) }
    val latestFraction by rememberUpdatedState(fraction)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Tokens.SeekTouchHeight)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(widthPx) {
                detectTapGestures { offset ->
                    val target = (offset.x / widthPx).coerceIn(0f, 1f)
                    onScrub(target)
                    onScrubFinished(target)
                }
            }
            .pointerInput(widthPx) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onScrub((offset.x / widthPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = {
                        // Nilai terakhir dikirim lewat onScrub; selesai
                        // memakai fraction terkini dari pemanggil.
                        onScrubFinished(latestFraction)
                    },
                    onDragCancel = { onScrubFinished(latestFraction) }
                ) { change, _ ->
                    change.consume()
                    onScrub((change.position.x / widthPx).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Tokens.SeekTrackHeight)
                .clip(RoundedCornerShape(Tokens.RadiusPill))
                .background(Tokens.TrackInactive)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(Tokens.SeekTrackHeight)
                .clip(RoundedCornerShape(Tokens.RadiusPill))
                .background(Tokens.Accent)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.Start)
        ) {
            Box(
                modifier = Modifier
                    .offset(
                        x = with(LocalDensity.current) {
                            (widthPx * fraction).toDp() -
                                Tokens.SeekThumbSize / 2
                        }
                    )
                    .size(Tokens.SeekThumbSize)
                    .clip(CircleShape)
                    .background(Tokens.Accent)
            )
        }
    }
}

@Composable
fun androidx.compose.foundation.layout.BoxScope.PlayerLayer(
    fullscreen: Boolean,
    upNext: List<VideoItem>,
    queueMode: QueueMode,
    onQueueModeChange: (QueueMode) -> Unit,
    queueNotice: String?,
    queueBuilding: Boolean,
    onRetryQueue: () -> Unit,
    autoplay: Boolean,
    manualQueueTitle: String?,
    onChannelClick: () -> Unit,
    onOpenNextChannel: (VideoItem) -> Unit,
    onOpenNext: (VideoItem) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    openErrorState: OpenErrorState,
    onToggleAutoplay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    commentsOpen: Boolean,
    onCommentsOpenChange: (Boolean) -> Unit,
    onSettingsOpenChange: (Boolean) -> Unit,
    onMinimize: () -> Unit,
    onBackground: () -> Unit,
    showNavbar: Boolean,
    onExpand: () -> Unit,
    onCloseMini: () -> Unit
) {
    // Layer ini saja yang collect PlayerUiState penuh.
    val playerState by PlayerController.state.collectAsState()
        if (playerState.mode == PlayerMode.EXPANDED) {
            ExpandedPlayer(
                state = playerState,
                fullscreen = fullscreen,
                // Hanya daftar tampil yang dilihat user; reserve
                // tersembunyi untuk autoplay.
                upNext = upNext,
                queueMode = queueMode,
                onQueueModeChange = onQueueModeChange,
                queueNotice = queueNotice,
                queueBuilding = queueBuilding,
                onRetryQueue = onRetryQueue,
                autoplay = autoplay,
                // Satu sumber kebenaran: antrean service lewat
                // session extras. Queue/playHistory UI bisa beda
                // dari antrean service, tidak dipakai di sini.
                hasNext = playerState.hasNext,
                hasPrevious = playerState.hasPrevious,
                manualQueueTitle = manualQueueTitle,
                onChannelClick = onChannelClick,
                onOpenNextChannel = onOpenNextChannel,
                onOpenNext = onOpenNext,
                onNext = onNext,
                onPrevious = onPrevious,
                openErrorState = openErrorState,
                onToggleAutoplay = onToggleAutoplay,
                onToggleFullscreen = onToggleFullscreen,
                commentsOpen = commentsOpen,
                onCommentsOpenChange = onCommentsOpenChange,
                onSettingsOpenChange = onSettingsOpenChange,
                onMinimize = onMinimize,
                onBackground = onBackground
            )
        }

        if (playerState.mode == PlayerMode.MINI) {
            MiniPlayer(
                state = playerState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = Tokens.SpaceSm,
                        end = Tokens.SpaceSm,
                        top = Tokens.SpaceSm,
                        bottom = if (showNavbar) {
                            Tokens.NavClearance
                        } else {
                            Tokens.SpaceSm
                        }
                    ),
                onExpand = onExpand,
                onClose = onCloseMini
            )
        }

}
