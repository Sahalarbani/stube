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
import kotlinx.coroutines.flow.map

import androidx.compose.runtime.MutableState


internal fun STubeHolder.open(
    video: VideoItem,
    source: PlaySource = PlaySource.MANUAL,
    existing: List<VideoItem> = videos,
    pushHistory: Boolean = true,
    manualOrderArg: List<VideoItem>? = null
) {
    // Tap video lain saat resolve berjalan = batalkan yang
    // lama, bukan kunci semua tap (kronologi freeze user
    // 2026-12-26 01:32: Membuka video macet, UI terkunci).
    openingJob?.cancel()
    openingDeferred?.cancel()
    // Hentikan kerja feed latar saat opening: fetch/
    // ranking feed tidak berebut CPU/jaringan dengan
    // resolve + frame indikator.
    loadJob?.cancel()
    loadGeneration++
    feedRefreshing = false
    loading = false
    val generation = ++openingGeneration
    Log.i(
        "STubeExtract",
        "membuka video mulai url=${video.url}"
    )
    openErrorState.clear()
    currentSource = source
    playStartedAt = System.currentTimeMillis()
    val previous = currentVideo
    if (pushHistory && previous != null &&
        previous.url != video.url
    ) {
        playHistory = (playHistory + previous).takeLast(20)
    }
    // JANGAN tulis currentVideo/queue/manual* di sini:
    // state itu dibaca root monolit, satu tap memaksa
    // recompose+draw seluruh feed (bukti gfxinfo
    // 04:20 p90 900ms, resolve gagal 228ms tapi UI
    // freeze). State root baru ditulis sesudah resolve
    // SUKSES; gagal/batal = root tidak berubah sama
    // sekali, video lama tetap apa adanya.
    openingState.active = true
    // Resolve jalan SEKALI; related antrean diambil dari
    // StreamInfo yang sama (v0.9.9), bukan fetch kedua
    // yang berebut jaringan. Antrean dibangun paralel,
    // membuka video tidak menunggu ranking.
    val clickAtMs = System.currentTimeMillis()
    val resolvedDeferred = scope.async {
        ExtractorRepo.resolve(video.url)
    }
    openingDeferred = resolvedDeferred
    // Antrean dibangun SESUDAH resolve sukses, bukan
    // paralel: bukti 03:56 kartun UNPLAYABLE tetap
    // membayar ranking+related search+log antrean
    // padahal video tidak pernah diputar, membebani
    // main thread saat indikator harus hilang dan
    // dialog error tampil. Related tetap dari
    // StreamInfo resolve yang sama (cache).
    openingJob = scope.launch {
        try {
            // Timeout UI 25 dtk: extractor IO yang macet di
            // jaringan jittery tidak boleh mengunci opening
            // selamanya. Thread IO mungkin selesai belakangan,
            // hasil basi dibuang guard generasi.
            val resolved = withTimeout(25_000L) {
                resolvedDeferred.await()
            }
            if (generation != openingGeneration) return@launch
            openErrorState.clear()
            // Catat ke database lokal + ambil posisi resume.
            // IO singkat; gagal DB = resume 0, video tetap jalan.
            // Resume dibaca saja; pencatatan putaran
            // dilakukan PlaybackService sesudah STATE_READY
            // agar stream 403 tidak tercatat tontonan.
            // Tap user (termasuk Riwayat) = pilihan eksplisit,
            // resume posisi tersimpan; transisi autoplay/next
            // di service selalu mulai dari nol.
            currentVideo = video
            if (manualOrderArg != null) {
                queue = manualOrderArg
                queueDisplayCount =
                    (manualOrderArg.size - 1).coerceAtLeast(0)
                queueNotice = null
                queueNoticeSticky = false
                queueBuilding = false
            } else {
                manualQueueTitle = null
                manualOrder = emptyList()
                manualPlaylistDetail = null
                manualGeneration++
                manualJob?.cancel()
                queue = listOf(video)
                queueDisplayCount = 0
            }
            pendingImpressionUrl = video.url
            val resumeMs = withContext(Dispatchers.IO) {
                LocalDb.resumePositionMs(
                    resolved.url, resolved.isLive
                )
            }
            PlayerController.play(
                context, resolved, resumeMs, source, sessionId
            )
            Log.i(
                "STubeExtract",
                "membuka video selesai " +
                    "${System.currentTimeMillis() - clickAtMs}ms"
            )
            if (manualOrderArg == null &&
                video.title.isNotBlank()
            ) {
                startQueueBuild(
                    video, existing,
                    System.currentTimeMillis(),
                    resolvedDeferred
                )
            }
            if (manualOrderArg != null) {
                PlayerController.syncQueue(
                    currentUrl = video.url,
                    upcoming = manualOrderArg.drop(1),
                    autoplay = autoplay
                )
            }
            refreshHistory()
            if (video.title.isBlank() && manualOrderArg == null) {
                // Dari WebView judul belum diketahui saat antrean
                // mulai dibangun; bangun ulang dengan judul asli
                // agar deteksi varian/kedekatan bekerja.
                val resolvedItem = VideoItem(
                    url = resolved.url,
                    title = resolved.title,
                    uploader = resolved.uploader,
                    durationSec = resolved.durationSec,
                    viewCount = resolved.viewCount,
                    thumbnail = resolved.thumbnail,
                    isLive = resolved.isLive,
                    uploaderAvatar = resolved.uploaderAvatar,
                    uploaderUrl = resolved.uploaderUrl
                )
                currentVideo = resolvedItem
                // Antrean manual playlist tidak boleh di-rerank
                // diam-diam hanya karena judul awal kosong.
                if (manualOrderArg == null) {
                    // Related sudah masuk cache dari resolve
                    // di atas: rebuild tidak fetch ulang.
                    startQueueBuild(
                        resolvedItem, existing, clickAtMs
                    )
                }
            }
        } catch (e: TimeoutCancellationException) {
            resolvedDeferred.cancel()
            if (generation != openingGeneration) return@launch
            pendingImpressionUrl = null
            Log.w(
                "STubeExtract",
                "timeout membuka url=${video.url} 25dtk"
            )
            if (manualOrderArg == null &&
                currentVideo?.url == video.url
            ) {
                queueGeneration++
                queueJob?.cancel()
                queueJob = null
                queueBuilding = false
            }
            openErrorState.show(
                "Jaringan lambat, video belum " +
                    "terbuka dalam 25 detik. Coba lagi " +
                    "atau pilih video lain.",
                video, source, existing, permanent = false
            )
        } catch (e: CancellationException) {
            pendingImpressionUrl = null
            throw e
        } catch (e: Exception) {
            if (generation != openingGeneration) return@launch
            pendingImpressionUrl = null
            val failure = VideoOpenError.classify(e.message)
            Log.w(
                "STubeExtract",
                "gagal membuka videoId=" +
                    video.url.substringAfter("v=")
                        .substringBefore("&") +
                    " url=${video.url} " +
                    "permanen=${failure.permanent}: " +
                    "${e.javaClass.simpleName} ${e.message}"
            )
            // Antrean video gagal ini dibatalkan: hasil
            // ranker-nya tidak boleh menyinkron antrean
            // untuk video yang tidak pernah diputar.
            if (manualOrderArg == null &&
                currentVideo?.url == video.url
            ) {
                queueGeneration++
                queueJob?.cancel()
                queueJob = null
                queueBuilding = false
            }
            // Pulihkan video sebelumnya bila player lama
            // masih itu; tanpa player lama, tidak ada video
            // sekarang (miniplayer lama tidak nyangkut ke
            // video gagal). Daftar feed TIDAK disentuh.
            if (failure.permanent) {
                // Buang dari daftar tampil agar user langsung
                // pilih lain, bukan ketuk video mati lagi.
                videos = videos.filter { it.url != video.url }
                feedReserve = feedReserve.filter {
                    it.url != video.url
                }
            }
            // Selalu overlay/banner error, TIDAK PERNAH
            // error feed yang mengganti seluruh daftar.
            openErrorState.show(
                failure.message, video, source, existing,
                permanent = failure.permanent
            )
        } finally {
            if (generation == openingGeneration) {
                openingState.active = false
                openingJob = null
                openingDeferred = null
            }
        }
    }
}

internal fun STubeHolder.cancelOpening() {
    if (!openingState.active) return
    openingGeneration++
    openingJob?.cancel()
    openingDeferred?.cancel()
    openingJob = null
    openingDeferred = null
    openingState.active = false
    queueGeneration++
    queueJob?.cancel()
    queueJob = null
    queueBuilding = false
    // currentVideo/queue belum ditulis sebelum sukses.
    Log.i("STubeExtract", "membuka video dibatalkan user")
}

internal fun STubeHolder.openFromList(video: VideoItem) {
    open(
        video, listSource,
        videos.filter { it.url != video.url }
    )
}

// Next/prev = perintah standar Player ke antrean milik
// service (sama persis dengan tombol panel/headset).
// Transisi yang terjadi direkonsiliasi efek di bawah.
internal fun STubeHolder.playNext() {
    PlayerController.next()
}

internal fun STubeHolder.playPrevious() {
    PlayerController.previous()
}

// Cegatan watch dari feed WebView: video ID dilempar ke jalur
// native yang sama dengan tap kartu beranda.
internal fun STubeHolder.openVideoId(videoId: String) {
    val current = VideoItem(
        url = "https://www.youtube.com/watch?v=$videoId",
        title = "",
        uploader = "",
        durationSec = 0,
        viewCount = 0,
        thumbnail = null
    )
    open(
        current, PlaySource.WEB,
        videos.filter { it.url != current.url }
    )
}
