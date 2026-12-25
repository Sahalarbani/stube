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
    val holder = remember { PlayerGestureState() }
    var showControls by holder::showControls
    var showSettings by remember { mutableStateOf(false) }
    // Posisi saat seek bar digeser: pratinjau waktu tampil, seek
    // sekali saat jari dilepas.
    var scrubFraction by holder::scrubFraction
    // Indikator double-tap: -1 kiri, +1 kanan, 0 tidak tampil.
    var seekIndicator by holder::seekIndicator
    var dragDownPx by holder::dragDownPx
    // Gesture v0.16.0 (PlayerGestures murni): pinch zoom +
    // pan, geser vertikal kiri kecerahan, kanan volume,
    // tengah geser turun miniplayer / pan saat zoom.
    // Indikator glass: label + persen + track.
    var videoScale by holder::videoScale
    var videoPanX by holder::videoPanX
    var videoPanY by holder::videoPanY
    var gestureIndicator by holder::gestureIndicator
    var gestureTick by holder::gestureTick
    var volumeLevel by holder::volumeLevel
    var brightnessLevel by holder::brightnessLevel
    // Mode gesture berjalan; direset sesudah jari diam
    // (detector transform tidak memberi callback selesai).
    var gestureMode by holder::gestureMode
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
        PlayerVideoBox(
            holder, state, fullscreen, fraction, shownPositionMs,
            hasNext, hasPrevious, onNext, onPrevious, onMinimize,
            onToggleFullscreen, { showSettings = true },
            { readVolumeLevel() }, { applyVolumeLevel(it) },
            { readBrightnessLevel() }, { applyBrightnessLevel(it) }
        )
        }

        if (!fullscreen) PlayerBelow(
            state, commentsData, commentsLoading, commentsError,
            openErrorState, autoplay, queueMode, queueNotice,
            queueBuilding, manualQueueTitle, upNext, onChannelClick,
            onCommentsOpenChange, onToggleAutoplay, onBackground,
            onQueueModeChange, onRetryQueue, onOpenNext,
            onOpenNextChannel, { loadComments(it) }, { loadMoreComments() }
        )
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

    if (showSettings) PlayerSettingsSheet(state) { showSettings = false }

