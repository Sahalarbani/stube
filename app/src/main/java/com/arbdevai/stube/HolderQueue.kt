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


internal fun STubeHolder.applyQueueResult(video: VideoItem, result: QueueResult) {
    // Bukti bocor berikutnya dari log: judul+sumber+komponen
    // skor 5 pertama + semua kena guard bocor (Rilis B).
    queueDiagnosticLogLines(result).forEach { line ->
        Log.i("STubeQueue", line)
    }
    queue = listOf(video) + result.playbackOrder
    queueDisplayCount = result.display.size
    if (result.playbackOrder.isNotEmpty()) {
        if (!queueNoticeSticky) queueNotice = null
    } else if (result.heldReserve.isNotEmpty()) {
        // Gerbang keras menahan semua kandidat provisional:
        // jujur menunggu related, bukan posisi 1 tebakan.
        queueNotice = "Menunggu related… kandidat lain " +
            "ditahan agar Berikutnya tetap nyambung."
    }
    // Antrean dimiliki PlaybackService: hasil ranker UI
    // diserahkan ke sana agar next/prev/autoplay panel,
    // headset, dan latar belakang bekerja tanpa activity.
    PlayerController.syncQueue(
        currentUrl = video.url,
        upcoming = result.playbackOrder,
        autoplay = autoplay
    )
}

/**
 * Bangun antrean campuran di latar belakang. Provisional dari
 * yang sudah ada (daftar yang dilihat + cache personal lokal +
 * cache trending segar) tampil dulu tanpa jaringan; related
 * video sekarang + related 2-3 video terakhir yang selesai +
 * trending (cache maks 3 jam) menyusul memperbarui EKOR saja,
 * 2 posisi teratas dibekukan begitu tampil. Semua ranking di
 * Dispatchers.Default, DB di IO: klik tidak pernah freeze
 * (ANR v0.8.0). Timeout per sumber 25 dtk, total 30 dtk
 * (nilai realistis jaringan packet-loss user, v0.8.2).
 */
internal fun STubeHolder.startQueueBuild(
    video: VideoItem,
    existing: List<VideoItem>,
    clickAtMs: Long = System.currentTimeMillis(),
    resolved: Deferred<ResolvedVideo>? = null
) {
    val generation = ++queueGeneration
    queueJob?.cancel()
    queueBuilding = true
    queueNotice = null
    queueNoticeSticky = false
    queueFrozenTop = emptyList()
    queueRelatedArrived = false
    queueJob = scope.launch {
      try {
        val profile = withContext(Dispatchers.IO) {
            buildTasteProfile(
                history = LocalDb.history(200),
                searches = LocalDb.searches(50),
                nowMs = System.currentTimeMillis(),
                impressions = LocalDb.impressions(),
                notInterested = LocalDb.notInterested(),
                sessionId = sessionId,
                nowHour = java.util.Calendar.getInstance()
                    .get(java.util.Calendar.HOUR_OF_DAY)
            )
        }
        if (generation != queueGeneration) return@launch
        // Pool reserve personal lebih kaya dari tampilan;
        // cache tampilan cadangan untuk cache lama.
        val (personalCache, trendingCache, trendingAge) =
            withContext(Dispatchers.IO) {
                Triple(
                    FeedCache.load(context, "personal#pool")
                        .ifEmpty {
                            FeedCache.load(context, "personal")
                        },
                    FeedCache.load(context, "trending"),
                    FeedCache.ageMs(context, "trending")
                )
            }
        val trendingFresh = if (trendingAge != null &&
            trendingAge < QueueLimits.TRENDING_CACHE_MAX_AGE_MS
        ) {
            trendingCache
        } else {
            emptyList()
        }
        // Tenggat total dari klik 20 dtk (vonis roxmax):
        // terburuk lama resolve15+attempt8+jeda+search8
        // mendekati baseline 44 dtk, bukan perbaikan.
        val deadlineAtMs = clickAtMs +
            RelatedLimits.TOTAL_DEADLINE_MS
        fun remainingMs(): Long =
            (deadlineAtMs - System.currentTimeMillis())
                .coerceAtLeast(0L)
        var relatedPool = emptyList<VideoItem>()
        // Fallback pencarian pool TERPISAH: relatedRank
        // tetap -1, hanya kedekatan biasa (anti pintu
        // belakang bukti related).
        var searchPool = emptyList<VideoItem>()
        // Seed 2 video terakhir: CACHE SAJA, tidak fetch
        // jaringan berebut related video sekarang. Video
        // yang baru selesai biasanya sudah mengisi cache
        // saat resolve-nya jalan.
        val seedCachePool = recentCompleted
            .filter { item -> item.url != video.url }
            .take(2)
            .flatMap { RelatedCache.get(it.url).orEmpty() }
        var relatedArrived = false
        // Gagal related harus EKSPLISIT (job related selesai
        // error/timeout/kosong), bukan disimpulkan dari
        // related belum tiba: selama memuat, notice yang
        // benar "menunggu", bukan "gagal" (keduanya
        // bertabrakan bila timeout total mendahului related).
        var relatedFailed = false
        var trendingPool = trendingFresh
        fun currentPool(): List<QueueCandidate> =
            buildCandidatePool(
                related = relatedPool + seedCachePool,
                personal = personalCache,
                trending = trendingPool,
                list = existing,
                search = searchPool
            )
        val provisionalPool = currentPool()
        val provisional = withContext(Dispatchers.Default) {
            rankQueue(
                provisionalPool,
                QueueContext(
                    video, profile, queueMode, sessionSignals,
                    provisional = true
                )
            )
        }
        if (generation != queueGeneration) return@launch
        lastQueuePool = provisionalPool
        lastQueueProfile = profile
        // Provisional TIDAK dibekukan: isinya cache personal
        // yang bisa salah genre (bukti HP 17:02 pop punk ->
        // DJ). Pembekuan 2 teratas baru setelah related video
        // sekarang masuk dan genre antrean terkoreksi.
        queueFrozenTop = emptyList()
        applyQueueResult(video, provisional)
        Log.i(
            "STubeQueue",
            "provisional tampil=${provisional.display.size} " +
                "reserve=${provisional.reserve.size} " +
                "ditahan=${provisional.heldReserve.size} " +
                "mode=${queueMode.key}"
        )

        // Sumber jaringan paralel di scope lepas: membatalkan
        // build tidak menunggu panggilan memblokir selesai;
        // thread sisa mati oleh callTimeout OkHttp 30 dtk.
        val sourceScope = CoroutineScope(
            Dispatchers.IO + SupervisorJob()
        )
        // Job antrean mati (error/batal/ganti video) =
        // sumber lepas ikut batal, tidak terus fetch +
        // rerank di belakang dialog error (03:57).
        coroutineContext[Job]?.invokeOnCompletion {
            sourceScope.cancel()
        }
        // Related cepat v0.9.9: urutan sumber video sekarang
        // cache -> related dari resolve yang sedang jalan
        // (StreamInfo sama, TANPA fetch kedua) -> fetch
        // terpisah attempt 8 dtk retry sekali -> pencarian
        // benih artis/judul. Fallback pencarian BUKAN bukti
        // related: gerbang keras provisional tetap berlaku
        // dan notice jujur + Coba lagi tampil.
        suspend fun fetchCurrentRelated(): RelatedOutcome {
            RelatedCache.get(video.url)?.let {
                return RelatedOutcome(
                    it, RelatedSource.CACHE, 0
                )
            }
            // Pencarian benih SEJAJAR: mulai sesudah 4 dtk
            // bila resolve belum selesai, bukan menunggu
            // semua attempt habis. Hasilnya dibuang bila
            // related asli tiba; dipakai hanya fallback
            // dan tetap bukan bukti related.
            val seedQuery = searchSeedQuery(
                video.title, video.uploader
            )
            val searchDeferred = if (seedQuery == null) {
                null
            } else {
                sourceScope.async {
                    delay(
                        minOf(
                            RelatedLimits.SEARCH_START_DELAY_MS,
                            remainingMs()
                        )
                    )
                    if (remainingMs() <= 0L) {
                        emptyList()
                    } else {
                        try {
                            withTimeoutOrNull(
                                minOf(
                                    RelatedLimits
                                        .SEARCH_FALLBACK_MS,
                                    remainingMs()
                                )
                            ) {
                                ExtractorRepo.search(seedQuery)
                            }.orEmpty()
                                .filter { it.url != video.url }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(
                                "STubeQueue",
                                "fallback pencarian gagal: " +
                                    e.message
                            )
                            emptyList()
                        }
                    }
                }
            }
            if (resolved != null && remainingMs() > 0L) {
                val fromResolve = try {
                    withTimeoutOrNull(
                        minOf(
                            RelatedLimits.RESOLVE_WAIT_MS,
                            remainingMs()
                        )
                    ) { resolved.await() }?.relatedItems
                } catch (e: CancellationException) {
                    if (generation != queueGeneration) throw e
                    null
                } catch (e: Exception) {
                    null
                }
                if (!fromResolve.isNullOrEmpty()) {
                    searchDeferred?.cancel()
                    return RelatedOutcome(
                        fromResolve, RelatedSource.RESOLVE, 0
                    )
                }
            }
            val fetched = fetchRelatedFast(
                video.url, deadlineAtMs = deadlineAtMs
            ) {
                ExtractorRepo.related(it)
            }
            if (fetched.items.isNotEmpty()) {
                searchDeferred?.cancel()
                return fetched
            }
            val found = if (searchDeferred == null ||
                remainingMs() <= 0L
            ) {
                emptyList()
            } else {
                try {
                    withTimeoutOrNull(remainingMs()) {
                        searchDeferred.await()
                    }.orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
            }
            return if (found.isEmpty()) {
                fetched
            } else {
                RelatedOutcome(
                    found, RelatedSource.SEARCH,
                    fetched.attempts
                )
            }
        }
        val jobs = mutableListOf<kotlinx.coroutines.Deferred<
            Triple<String, List<VideoItem>?, RelatedSource>>>()
        jobs += sourceScope.async {
            val outcome = fetchCurrentRelated()
            Log.i(
                "STubeQueue",
                "related sumber=" +
                    outcome.source.name.lowercase() +
                    " waktuDariKlik=" +
                    (System.currentTimeMillis() - clickAtMs) +
                    "ms jumlah=${outcome.items.size} " +
                    "percobaan=${outcome.attempts}"
            )
            Triple(
                "related",
                outcome.items.ifEmpty { null },
                outcome.source
            )
        }
        if (trendingFresh.isEmpty()) {
            jobs += sourceScope.async {
                val fetched = try {
                    withTimeoutOrNull(
                        minOf(10_000L, remainingMs())
                    ) {
                        ExtractorRepo.trending()
                    } ?: emptyList()
                } catch (e: Exception) {
                    Log.w(
                        "STubeQueue",
                        "trending gagal: ${e.message}"
                    )
                    emptyList()
                }
                if (fetched.isNotEmpty()) {
                    FeedCache.save(context, "trending", fetched)
                }
                // Fetch gagal: cache basi tetap lebih baik
                // daripada kosong (bonus trending kecil saja).
                Triple(
                    "trending",
                    fetched.ifEmpty { trendingCache },
                    RelatedSource.NETWORK
                )
            }
        }
        var remaining = jobs.size
        fun finishIfDone() {
            if (remaining > 0) return
            if (generation != queueGeneration) return
            queueBuilding = false
            if (queue.size <= 1) {
                // Semua sumber gagal/kosong: jujur + coba lagi,
                // bukan skeleton abadi atau error senyap.
                // Nyambung tanpa related: kandidat asing tetap
                // ditahan, tidak dilepas diam-diam saat timeout.
                queueNotice = if (queueMode ==
                    QueueMode.CONNECTED && relatedFailed
                ) {
                    "Related gagal dimuat — antrean Nyambung " +
                        "ditahan agar tidak melompat genre. " +
                        "Coba lagi atau ganti mode Campuran."
                } else if (queueMode ==
                    QueueMode.CONNECTED && !relatedArrived
                ) {
                    // Timeout total mendahului related yang
                    // masih memuat: jujur menunggu, JANGAN
                    // simpulkan gagal dari belum tiba.
                    "Menunggu related… kandidat lain " +
                        "ditahan agar Berikutnya tetap nyambung."
                } else {
                    "Antrean kosong — related, personal, dan " +
                        "trending gagal dimuat (jaringan lambat?)."
                }
            }
            Log.i(
                "STubeQueue",
                "selesai tampil=$queueDisplayCount " +
                    "total=${queue.size - 1}"
            )
        }
        // Batas total build: provisional yang sudah tampil
        // tidak pernah ditarik; yang belum datang dibuang.
        launch {
            delay(remainingMs())
            if (generation == queueGeneration && queueBuilding) {
                // Tenggat 20 dtk dari klik: sumber yang
                // belum datang dibatalkan/dibuang, hasil
                // sesudah tenggat tidak rerank lagi.
                sourceScope.cancel()
                remaining = 0
                finishIfDone()
            }
        }
        for (job in jobs) {
            launch {
                val (kind, items, source) = try {
                    job.await()
                } catch (e: Exception) {
                    Triple(
                        "gagal", emptyList<VideoItem>(),
                        RelatedSource.FAILED
                    )
                }
                if (generation != queueGeneration ||
                    System.currentTimeMillis() > deadlineAtMs
                ) {
                    return@launch
                }
                when (kind) {
                    "related" -> {
                        if (items.isNullOrEmpty()) {
                            relatedFailed = true
                        } else if (source ==
                            RelatedSource.SEARCH
                        ) {
                            // Fallback pencarian masuk pool
                            // yang sama, tapi BUKAN bukti
                            // related: gerbang keras tetap,
                            // notice jujur + Coba lagi.
                            // Pool pencarian terpisah:
                            // relatedRank tetap -1.
                            searchPool = items
                            relatedFailed = true
                            queueNoticeSticky = true
                            queueNotice = "Related gagal " +
                                "dimuat — memakai pencarian " +
                                "mirip, kandidat asing tetap " +
                                "ditahan."
                        } else {
                            relatedPool = relatedPool + items
                            relatedArrived = true
                            queueRelatedArrived = true
                        }
                    }
                    "trending" -> trendingPool = items.orEmpty()
                }
                remaining--
                val pool = currentPool()
                lastQueuePool = pool
                val version = ++queuePoolVersion
                val frozen = queueFrozenTop
                val result = withContext(Dispatchers.Default) {
                    rankQueue(
                        pool,
                        QueueContext(
                            video, profile, queueMode,
                            sessionSignals, frozenTop = frozen,
                            // Trending tiba duluan bukan related:
                            // gerbang keras tetap sampai related.
                            provisional = !relatedArrived
                        )
                    )
                }
                if (generation == queueGeneration &&
                    version == queuePoolVersion
                ) {
                    applyQueueResult(video, result)
                    if (queueFrozenTop.isEmpty() &&
                        relatedArrived
                    ) {
                        queueFrozenTop = result.display
                            .take(QueueLimits.FROZEN_TOP)
                    }
                }
                finishIfDone()
            }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        // Build antrean tidak boleh mati senyap meninggalkan
        // "Menyiapkan antrean…" abadi.
        Log.w("STubeQueue", "build gagal: ${e.message}")
        if (generation == queueGeneration) {
            queueBuilding = false
            if (queue.size <= 1) {
                queueNotice = "Antrean gagal disusun: " +
                    (e.message ?: "sebab tidak diketahui")
            }
        }
      }
    }
}

/** Chip berubah = user mengubah: rerank tanpa pembekuan. */
internal fun STubeHolder.changeQueueMode(mode: QueueMode) {
    queueMode = mode
    context.getSharedPreferences(
        "stube_player", Context.MODE_PRIVATE
    ).edit().putString("queue_mode", mode.key).apply()
    queueFrozenTop = emptyList()
    val video = currentVideo ?: return
    val profile = lastQueueProfile ?: return
    if (lastQueuePool.isEmpty()) return
    val generation = queueGeneration
    val version = ++queuePoolVersion
    val pool = lastQueuePool
    val provisional = !queueRelatedArrived
    scope.launch {
        val result = withContext(Dispatchers.Default) {
            rankQueue(
                pool,
                QueueContext(
                    video, profile, mode, sessionSignals,
                    provisional = provisional
                )
            )
        }
        if (generation == queueGeneration &&
            version == queuePoolVersion
        ) {
            applyQueueResult(video, result)
            queueFrozenTop =
                result.display.take(QueueLimits.FROZEN_TOP)
        }
    }
}
