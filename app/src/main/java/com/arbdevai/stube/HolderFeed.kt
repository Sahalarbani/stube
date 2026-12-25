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


internal fun STubeHolder.recordImpressionsOncePerSession(items: List<VideoItem>) {
    val fresh = items.filter { video ->
        val id = videoIdOf(video.url)
        id != null && impressionRecordedIds.add(id)
    }
    if (fresh.isNotEmpty()) {
        scope.launch(Dispatchers.IO) {
            LocalDb.recordImpressions(fresh)
        }
    }
}

/**
 * Terapkan hasil varian yang SUKSES: tukar daftar sekali,
 * simpan cache tampilan + pool + meta rotasi, catat impresi
 * hanya yang tampil, log overlap untuk bukti HP.
 */
internal fun STubeHolder.applyVariantResult(
    key: String,
    result: FeedVariantResult,
    source: String
) {
    feedVariantStates[key] = result.state
    videos = result.display
    feedReserve = result.reserve
    feedNotice = null
    FeedCache.save(context, key, result.display)
    FeedCache.saveVariant(context, key, result.state)
    recordImpressionsOncePerSession(result.display)
    Log.i(
        "STubeFeed",
        "varian key=$key sumber=$source " +
            "refresh=${result.state.refreshCount} " +
            "overlapTop10=${result.overlapTop10} " +
            "pool=${result.state.pool.size} " +
            "tampil=${result.display.size} " +
            "perluFetch=${result.state.needsFetch}"
    )
}

internal fun STubeHolder.load(
    cacheKey: String = "personal",
    pullRefresh: Boolean = false,
    variant: Boolean = true,
    block: suspend ((List<VideoItem>) -> Unit) -> List<VideoItem>
) {
    error = null
    feedRefreshing = pullRefresh
    val generation = ++loadGeneration
    loadJob?.cancel()
    val cached = FeedCache.load(context, cacheKey)
    // Cache tampil segera HANYA muat awal/ganti daftar.
    // Pull-refresh: daftar yang sedang tampil tetap, tukar
    // sekali saat hasil baru sukses (cache jujur Rilis B).
    if (cached.isNotEmpty() &&
        (!pullRefresh || videos.isEmpty())
    ) {
        videos = cached
        feedReserve = emptyList()
        loading = false
        feedNotice = "Memuat ulang… menampilkan daftar terakhir."
    } else if (pullRefresh && videos.isNotEmpty()) {
        // Refresh: daftar lama tetap tampil, tanpa skeleton.
        loading = false
        feedNotice = "Memuat ulang…"
    } else {
        loading = true
        feedNotice = null
        loadingElapsedSec = 0
    }
    loadJob = scope.launch {
        val deferred = CoroutineScope(
            Dispatchers.IO + SupervisorJob()
        ).async {
            block { partial ->
                // Hasil parsial tidak menukar daftar saat
                // pull-refresh: daftar sekarang tetap sampai
                // hasil akhir sukses, tukar sekali.
                if (generation == loadGeneration &&
                    partial.isNotEmpty() && !pullRefresh
                ) {
                    scope.launch {
                        if (generation == loadGeneration) {
                            videos = partial
                            feedReserve = emptyList()
                            loading = false
                            feedNotice =
                                "Memuat sisanya… jaringan lambat."
                        }
                    }
                }
            }
        }
        val result = try {
            withTimeoutOrNull(FeedTimeouts.UI_TOTAL_MS) {
                deferred.await()
            }
        } catch (e: CancellationException) {
            deferred.cancel()
            throw e
        } catch (e: Exception) {
            null
        }
        if (generation != loadGeneration) return@launch
        feedRefreshing = false
        when {
            !result.isNullOrEmpty() -> {
                if (variant) {
                    // Pool segar digabung reserve lama, lalu
                    // varian disusun (penalti/jitter/eksplorasi
                    // hanya saat pull-refresh menaikkan count).
                    val previous = variantStateFor(cacheKey)
                    val (watched, excluded) =
                        watchedExcludedSets()
                    if (generation != loadGeneration) {
                        return@launch
                    }
                    val now = System.currentTimeMillis()
                    val variantResult =
                        withContext(Dispatchers.Default) {
                        variantDisplay(
                        pool = mergeFeedPool(
                            result, previous.pool
                        ),
                        previous = previous,
                        refreshCount = previous.refreshCount +
                            if (pullRefresh) 1 else 0,
                        sessionSeed = sessionId,
                        watchedIds = watched,
                        excludedIds = excluded,
                        nowMs = now,
                        fetchedAtMs = now
                        )
                        }
                    if (generation != loadGeneration) {
                        return@launch
                    }
                    applyVariantResult(
                        cacheKey, variantResult, "jaringan"
                    )
                } else {
                    // Pencarian: urutan relevansi apa adanya,
                    // tidak dirotasi (query sama = hasil sama).
                    videos = result
                    feedReserve = emptyList()
                    feedNotice = null
                    FeedCache.save(context, cacheKey, result)
                }
            }
            videos.isNotEmpty() && !loading -> {
                // Gagal/lambat: daftar sekarang tetap, penanda
                // jujur, cache TIDAK ditimpa hasil gagal.
                deferred.cancel()
                feedNotice = if (pullRefresh) {
                    "Gagal memuat ulang — menampilkan " +
                        "daftar sebelumnya."
                } else {
                    "Jaringan lambat — menampilkan " +
                        "sebagian hasil."
                }
            }
            cached.isNotEmpty() -> {
                deferred.cancel()
                videos = cached
                feedReserve = emptyList()
                feedNotice = "Jaringan lambat — menampilkan " +
                    "daftar terakhir yang berhasil dimuat."
            }
            else -> {
                deferred.cancel()
                videos = emptyList()
                feedReserve = emptyList()
                error = "Gagal memuat, jaringan lambat " +
                    "atau terputus."
            }
        }
        loading = false
    }
    // Job mati karena exception apa pun tidak boleh
    // meninggalkan feedRefreshing=true abadi: tombol
    // Coba lagi/refresh berikutnya akan ditolak selamanya
    // dan UI terasa freeze (audit error UNPLAYABLE).
    loadJob?.invokeOnCompletion { cause ->
        if (cause != null &&
            cause !is CancellationException &&
            generation == loadGeneration
        ) {
            Log.w(
                "STubeFeed",
                "muat daftar gagal: ${cause.message}"
            )
            feedRefreshing = false
            loading = false
            if (videos.isEmpty()) {
                error = "Gagal memuat, jaringan lambat " +
                    "atau terputus."
            } else {
                feedNotice = "Gagal memuat ulang — " +
                    "menampilkan daftar sebelumnya."
            }
        }
    }
}

internal fun STubeHolder.refreshHistory(onDone: () -> Unit = {}) {
    scope.launch(Dispatchers.IO) {
        val records = LocalDb.history(30)
        withContext(Dispatchers.Main) {
            historyRecords = records
            onDone()
        }
    }
}

// Pull-to-refresh Beranda: muat ulang sumber yang sedang
// tampil (hasil pencarian tetap pencarian, bukan lompat
// ke kategori), daftar lama tetap terlihat selama memuat.
internal fun STubeHolder.refreshFeed() {
    if (feedRefreshing) return
    // Refresh selalu kembali ke atas daftar.
    homeListEpoch++
    val q = refreshSearchQuery(
        listSource == PlaySource.SEARCH, submittedQuery
    )
    if (q != null) {
        // Pencarian di-refresh sebagai query yang sama,
        // urutan relevansi tidak dirotasi.
        load("search:$q", pullRefresh = true, variant = false) {
            ExtractorRepo.search(q)
        }
        return
    }
    val item = category
    listSource = PlaySource.MANUAL
    val key = when {
        item.personal -> "personal"
        item.query == null -> "trending"
        else -> "category:${item.label}"
    }
    // Refresh 1-2 dari pool lokal instan; fetch jaringan
    // hanya bila pool menipis / umur lewat TTL.
    val state = variantStateFor(key)
    if (state.canRefreshLocally(System.currentTimeMillis())) {
        feedRefreshing = true
        error = null
        val generation = ++loadGeneration
        loadJob?.cancel()
        loadJob = scope.launch {
            val (watched, excluded) = watchedExcludedSets()
            if (generation != loadGeneration) return@launch
            val result = variantDisplay(
                pool = state.pool,
                previous = state,
                refreshCount = state.refreshCount + 1,
                sessionSeed = sessionId,
                watchedIds = watched,
                excludedIds = excluded,
                nowMs = System.currentTimeMillis(),
                fetchedAtMs = state.fetchedAtMs
            )
            applyVariantResult(key, result, "lokal")
            feedRefreshing = false
            loading = false
        }
        loadJob?.invokeOnCompletion { cause ->
            if (cause != null &&
                cause !is CancellationException &&
                generation == loadGeneration
            ) {
                Log.w(
                    "STubeFeed",
                    "refresh lokal gagal: ${cause.message}"
                )
                feedRefreshing = false
                loading = false
            }
        }
        return
    }
    when {
        item.personal -> load(
            "personal", pullRefresh = true
        ) { onPartial ->
            PersonalFeedRepo.load(
                sessionId,
                refreshCount = state.refreshCount + 1,
                onPartial = onPartial
            )
        }
        item.query == null -> load(
            "trending", pullRefresh = true
        ) { ExtractorRepo.trending() }
        else -> load(
            "category:${item.label}", pullRefresh = true
        ) { ExtractorRepo.search(item.query) }
    }
}

internal fun STubeHolder.loadCategory(item: Category) {
    homeListEpoch++
    listSource = PlaySource.MANUAL
    val q = item.query
    when {
        item.personal -> load("personal") { onPartial ->
            PersonalFeedRepo.load(
                sessionId,
                refreshCount =
                    variantStateFor("personal").refreshCount,
                onPartial = onPartial
            )
        }
        q == null -> load("trending") { ExtractorRepo.trending() }
        else -> load("category:${item.label}") {
            ExtractorRepo.search(q)
        }
    }
}
