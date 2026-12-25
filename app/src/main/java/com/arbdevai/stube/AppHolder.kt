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

/**
 * State holder + logika aplikasi (refactor 2026-12-26):
 * feed, antrean, opening, channel, update. Root Compose
 * hanya navigasi/render tipis; membaca field holder di
 * layer anak menginvalidasi layer itu saja, bukan root.
 * Field saveable (tab/fullscreen/channel/playlist) tetap
 * dimiliki root lewat rememberSaveable dan diteruskan
 * sebagai MutableState agar restore sesudah recreate utuh.
 */
class STubeHolder(
    val context: Context,
    val scope: CoroutineScope,
    fullscreenState: MutableState<Boolean>,
    tabState: MutableState<AppTab>,
    channelTargetState: MutableState<ChannelTarget?>,
    channelResolvedUrlState: MutableState<String?>,
    playlistItemState: MutableState<PlaylistItem?>,
    channelAbovePlaylistState: MutableState<Boolean>,
    val clearFocus: () -> Unit
) {
    var fullscreen by fullscreenState
    var tab by tabState
    var channelTarget by channelTargetState
    var channelResolvedUrl by channelResolvedUrlState
    var playlistItem by playlistItemState
    var channelAbovePlaylist by channelAbovePlaylistState

var query by mutableStateOf("")
// Query yang benar-benar disubmit: refresh hasil pencarian
// memakai ini, bukan teks yang sedang diketik ulang.
var submittedQuery by mutableStateOf("")
// Pencarian halaman sendiri (koreksi HP 17:02): riwayat/saran
// tidak lagi panel melayang menimpa Beranda.
var searchOpen by mutableStateOf(false)
// Dialog Pengaturan dari ikon gear kecil di Profil (koreksi
// HP 17:17: kartu teks besar Pengaturan ditolak user).
var settingsOpen by mutableStateOf(false)
// PiP toggle Pengaturan, DEFAULT NONAKTIF (user
// 2026-12-25), persist. Mati = keluar aplikasi hanya
// background audio, tidak pernah auto-PiP.
var pipEnabled by mutableStateOf(
        context.getSharedPreferences(
            "stube_player", Context.MODE_PRIVATE
        ).getBoolean("pip_enabled", false)
    )
var suggestions by mutableStateOf<List<String>>(emptyList())
var searchHistory by mutableStateOf(SearchHistoryStore.load(context))
var videos by mutableStateOf<List<VideoItem>>(emptyList())
var historyRecords by mutableStateOf<List<WatchRecord>>(emptyList())
var handledCompletedUrl by mutableStateOf<String?>(null)
var loading by mutableStateOf(true)
var error by mutableStateOf<String?>(null)
var feedNotice by mutableStateOf<String?>(null)
var loadJob by mutableStateOf<Job?>(null)
var loadGeneration by mutableStateOf(0)
var loadingElapsedSec by mutableStateOf(0L)
// Holder terpisah: root hanya menulis, tidak membaca
// (OpeningOverlay.kt, bukti freeze 03:56 v0.18.3).
val openingState = OpeningState()
var openingJob by mutableStateOf<Job?>(null)
var openingDeferred by mutableStateOf<Deferred<ResolvedVideo>?>(null)
var openingGeneration by mutableStateOf(0)
// Klik impresi menunggu bukti pemutaran (sekelas
// recordPlayStart sesudah STATE_READY): stream gagal/403
// tidak tercatat sebagai klik yang berhasil diputar.
var pendingImpressionUrl by mutableStateOf<String?>(null)
// Antrean Berikutnya campuran v0.9.0: queue = [video sekarang]
// + daftar tampil pendek bersih + reserve tersembunyi autoplay.
// Ranker murni di QueueRanker.kt; di sini hanya adapter tipis:
// kumpulkan kandidat (related/personal lokal/trending cache),
// provisional tampil dulu, ekor diperbarui, 2 teratas beku.
var queue by mutableStateOf<List<VideoItem>>(emptyList())
var queueDisplayCount by mutableStateOf(0)
var currentVideo by mutableStateOf<VideoItem?>(null)
var playHistory by mutableStateOf<List<VideoItem>>(emptyList())
var queueMode by mutableStateOf(
        QueueMode.fromKey(
            context.getSharedPreferences(
                "stube_player", Context.MODE_PRIVATE
            ).getString("queue_mode", null)
        )
    )
// Sinyal sesi di memori saja, tidak ditulis ke DB permanen.
var sessionSignals by mutableStateOf(SessionSignals())
var recentCompleted by mutableStateOf<List<VideoItem>>(emptyList())
var queueNotice by mutableStateOf<String?>(null)
// Notice fallback related (pencarian benih) tetap tampil
// walau antrean terisi: user harus tahu related gagal dan
// bisa Coba lagi; applyQueueResult tidak menghapusnya.
var queueNoticeSticky by mutableStateOf(false)
var queueBuilding by mutableStateOf(false)
var queueJob by mutableStateOf<Job?>(null)
var queueGeneration by mutableStateOf(0)
var queuePoolVersion by mutableStateOf(0)
var queueFrozenTop by mutableStateOf<List<VideoItem>>(emptyList())
var lastQueuePool by mutableStateOf<List<QueueCandidate>>(emptyList())
var lastQueueProfile by mutableStateOf<TasteProfile?>(null)
// Related video sekarang sudah tiba untuk antrean ini?
// Selama belum, mode Nyambung provisional bergerbang keras:
// kandidat asing ditahan, tidak disinkronkan ke service,
// autoplay/next tidak memutar tebakan (vonis roxmax v0.9.4).
var queueRelatedArrived by mutableStateOf(false)
var autoplay by mutableStateOf(
        context.getSharedPreferences("stube_player", Context.MODE_PRIVATE)
            .getBoolean("autoplay", true)
    )
// Holder terpisah: root hanya menulis, tidak membaca
// (bukti freeze overlay 02:18, lihat OpenErrorOverlay.kt).
val openErrorState = OpenErrorState()
var update by mutableStateOf<UpdateUiState?>(null)
var updateJob by mutableStateOf<Job?>(null)
// Status cek update manual: selalu terlihat, tidak senyap.
var updateCheckStatus by mutableStateOf<String?>(null)
var updateCheckFailed by mutableStateOf(false)
var updateCheckJob by mutableStateOf<Job?>(null)
// Sheet komentar Rilis D: state di-hoist agar matriks
// back (BackPolicy.playerSheetOpen) sungguhan terisi,
// bukan sheet komponen yang menebak back sendiri.
var commentsOpen by mutableStateOf(false)
// Sheet kualitas di ExpandedPlayer: di-hoist agar
// immersive fullscreen lepas (bar tampil) saat dialog
// terbuka, bukan sheet melayang di atas layar tanpa bar.
var playerSettingsOpen by mutableStateOf(false)
var category by mutableStateOf(Categories.first())
var homeListEpoch by mutableStateOf(0)
// Sesi aplikasi ini: minat sesaat dipisah dari profil jangka
// panjang. Sumber daftar/putar dicatat sebagai sinyal selera.
val sessionId = java.util.UUID.randomUUID().toString()
var listSource by mutableStateOf(PlaySource.MANUAL)
var currentSource by mutableStateOf(PlaySource.MANUAL)
var playStartedAt by mutableStateOf(0L)
var webOpened by mutableStateOf(false)
var lastWebTab by mutableStateOf(AppTab.SARAN)
var webReloadSignal by mutableStateOf(0)
// Epoch daftar: pencarian/kategori baru = LazyListState
// BARU mulai dari atas. State lama yang dipakai bersama
// mempertahankan posisi scroll daftar sebelumnya, sehingga
// hasil pencarian tampil di tengah/bawah dan user harus
// scroll ke atas dulu baru melihat semuanya (bug HP
// 2026-12-23 19:00). Refresh tidak mengganti epoch:
// posisi user tidak direnggut.
var feedRefreshing by mutableStateOf(false)
// Keadaan varian refresh per kunci feed (Rilis B): pool
// reserve + umur tampil + refreshCount. Dimuat malas dari
// cache agar rotasi lanjut sesudah aplikasi dibuka lagi.
val feedVariantStates =
    mutableMapOf<String, FeedVariantState>()
// Reserve varian untuk append saat scroll mendekati bawah:
// tampil awal 20, scroll lanjut menambah dari reserve
// sampai pool habis (bukan regresi dari daftar puluhan).
var feedReserve by mutableStateOf<List<VideoItem>>(emptyList())
// Impresi dibatasi sekali per video per sesi aplikasi:
// refresh berulang dalam semenit bukan sinyal "dilihat
// lalu dilewati" dan tidak boleh meracuni penalti ignored.
val impressionRecordedIds = mutableSetOf<String>()
fun recordImpressionsOncePerSession(items: List<VideoItem>) {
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
// Halaman channel B + playlist (v0.11.0): overlay di atas
// tab, miniplayer tetap dirender di atasnya, back bertingkat
// playlist -> channel -> asal.
var channelResolving by mutableStateOf(false)
var channelJob by mutableStateOf<Job?>(null)
var channelError by mutableStateOf<String?>(null)
// Channel dibuka dari detail playlist = lapisan DI ATAS
// playlist; back mengembalikan ke playlist, bukan pulang.
// Antrean manual playlist: TIDAK di-rerank ranker,
// autoplay lanjut urutan sampai habis lalu berhenti.
var manualQueueTitle by mutableStateOf<String?>(null)
var manualOrder by mutableStateOf<List<VideoItem>>(emptyList())
var manualPlaylistDetail by mutableStateOf<PlaylistDetail?>(null)
var manualJob by mutableStateOf<Job?>(null)
var manualGeneration by mutableStateOf(0)
var historyRefreshing by mutableStateOf(false)

fun variantStateFor(key: String): FeedVariantState =
    feedVariantStates.getOrPut(key) {
        FeedCache.loadVariant(context, key)
            ?: FeedVariantState()
    }

/**
 * Terapkan hasil varian yang SUKSES: tukar daftar sekali,
 * simpan cache tampilan + pool + meta rotasi, catat impresi
 * hanya yang tampil, log overlap untuk bukti HP.
 */
fun applyVariantResult(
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

suspend fun watchedExcludedSets(): Pair<Set<String>, Set<String>> =
    withContext(Dispatchers.IO) {
        LocalDb.history(200).map { it.videoId }.toSet() to
            LocalDb.notInterested().map { it.videoId }.toSet()
    }

fun load(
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

fun refreshHistory(onDone: () -> Unit = {}) {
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
fun refreshFeed() {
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

fun loadCategory(item: Category) {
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

fun applyQueueResult(video: VideoItem, result: QueueResult) {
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
fun startQueueBuild(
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
fun changeQueueMode(mode: QueueMode) {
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

fun open(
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

fun cancelOpening() {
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

fun openFromList(video: VideoItem) {
    open(
        video, listSource,
        videos.filter { it.url != video.url }
    )
}

// Next/prev = perintah standar Player ke antrean milik
// service (sama persis dengan tombol panel/headset).
// Transisi yang terjadi direkonsiliasi efek di bawah.
fun playNext() {
    PlayerController.next()
}

fun playPrevious() {
    PlayerController.previous()
}

// Cegatan watch dari feed WebView: video ID dilempar ke jalur
// native yang sama dengan tap kartu beranda.
fun openVideoId(videoId: String) {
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

/**
 * Buka halaman channel dari avatar/nama. Kartu lama tanpa
 * uploaderUrl: resolve video sumber SEKALI dengan loading,
 * gagal = pesan jujur (tombol mati adalah bug pemicunya).
 */
fun openChannel(
    target: ChannelTarget,
    abovePlaylist: Boolean? = null
) {
    if (channelResolving) return
    channelError = null
    val previousAbove = channelAbovePlaylist
    // Default: di atas playlist bila playlist sedang terbuka
    // (mis. tap channel player), selain itu lapisan biasa.
    channelAbovePlaylist = abovePlaylist ?: (playlistItem != null)
    if (PlayerController.state.value.mode == PlayerMode.EXPANDED) {
        PlayerController.setMode(PlayerMode.MINI)
    }
    val known = canonicalChannelUrl(target.url)
    if (known != null) {
        channelTarget = target
        channelResolvedUrl = known
        return
    }
    val source = target.sourceVideoUrl
    if (source.isNullOrBlank()) {
        channelAbovePlaylist = previousAbove
        channelError = "Alamat channel tidak diketahui."
        return
    }
    channelResolving = true
    channelJob = scope.launch {
        try {
            val resolved = ExtractorRepo.resolve(source)
            val url = canonicalChannelUrl(resolved.uploaderUrl)
            if (url == null) {
                channelAbovePlaylist = previousAbove
                channelError =
                    "Alamat channel tidak ditemukan dari video ini."
            } else {
                channelTarget = target.copy(
                    name = target.name.ifBlank { resolved.uploader },
                    avatar = target.avatar
                        ?: resolved.uploaderAvatar,
                    url = url
                )
                channelResolvedUrl = url
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            channelAbovePlaylist = previousAbove
            channelError = "Channel gagal dibuka: " +
                (e.message ?: "sebab tidak diketahui")
        } finally {
            channelResolving = false
            channelJob = null
        }
    }
}

fun openChannelOf(video: VideoItem) {
    openChannel(
        ChannelTarget(
            name = video.uploader,
            avatar = video.uploaderAvatar,
            url = video.uploaderUrl,
            sourceVideoUrl = video.url
        )
    )
}

/**
 * Putar playlist sebagai antrean manual urutan [order]
 * mulai [index]. Halaman berikut dimuat di latar sampai
 * batas wajar (300) dan ditambahkan ke ekor antrean,
 * tanpa menunda video pertama.
 */
fun playPlaylist(
    detail: PlaylistDetail,
    order: List<VideoItem>,
    index: Int
) {
    if (order.isEmpty() || index !in order.indices) return
    if (openingState.active) return
    manualQueueTitle = detail.title
    manualOrder = order
    manualPlaylistDetail = detail
    val generation = ++manualGeneration
    manualJob?.cancel()
    open(
        order[index], PlaySource.MANUAL,
        order.drop(index + 1),
        manualOrderArg = order.drop(index)
    )
    if (detail.nextPage != null) {
        manualJob = scope.launch {
            var current = detail
            try {
                while (current.nextPage != null &&
                    manualOrder.size < 300 &&
                    generation == manualGeneration
                ) {
                    val (items, next) =
                        ChannelRepo.morePlaylistVideos(current)
                    if (generation != manualGeneration) break
                    current = current.copy(nextPage = next)
                    manualPlaylistDetail = current
                    val fresh = items.filter { item ->
                        manualOrder.none { it.url == item.url }
                    }.take(
                        (300 - manualOrder.size).coerceAtLeast(0)
                    )
                    if (fresh.isEmpty()) break
                    if (fresh.isNotEmpty()) {
                        manualOrder = manualOrder + fresh
                        val playing = currentVideo
                        val pos = manualOrder.indexOfFirst {
                            it.url == playing?.url
                        }
                        if (playing != null && pos >= 0) {
                            queue = manualOrder.drop(pos)
                            queueDisplayCount =
                                (queue.size - 1).coerceAtLeast(0)
                            PlayerController.syncQueue(
                                currentUrl = playing.url,
                                upcoming = queue.drop(1),
                                autoplay = autoplay
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(
                    "STubeChannel",
                    "muat lanjutan playlist gagal: ${e.message}"
                )
            }
        }
    }
}

fun submitSearch(raw: String = query) {
    val q = raw.trim()
    if (q.isBlank()) return
    searchOpen = false
    query = q
    submittedQuery = q
    suggestions = emptyList()
    searchHistory = SearchHistoryStore.add(context, q)
    scope.launch(Dispatchers.IO) { LocalDb.recordSearch(q) }
    clearFocus()
    homeListEpoch++
    listSource = PlaySource.SEARCH
    tab = AppTab.BERANDA
    category = Categories.first()
    load("search:$q", variant = false) {
        ExtractorRepo.search(q)
    }
}

// Saran pencarian: debounce 250 ms, permintaan basi dibatalkan
// oleh LaunchedEffect (key berubah) dan hasil basi dibuang dengan
// memeriksa query saat hasil tiba. Gagal = kosong, diam.
fun checkUpdate(manual: Boolean) {
    if (updateCheckJob?.isActive == true) {
        if (manual) {
            updateCheckStatus = "Sedang memeriksa update…"
            updateCheckFailed = false
        }
        return
    }
    if (manual) {
        updateCheckStatus = "Memeriksa update… " +
            "versi terpasang ${BuildConfig.VERSION_NAME}."
        updateCheckFailed = false
    }
    Log.i("STubeUpdate", "cek update dipicu manual=$manual")
    updateCheckJob = scope.launch {
        try {
            when (val result = Updater.checkWithRetry()) {
                is UpdateCheckResult.Available -> {
                    updateCheckStatus = null
                    updateCheckFailed = false
                    if (update == null) {
                        update = UpdateUiState.Available(result.info)
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    Log.i(
                        "STubeUpdate",
                        "sudah terbaru ${result.latestVersion}"
                    )
                    if (manual) {
                        updateCheckStatus = "Sudah versi terbaru " +
                            "(${BuildConfig.VERSION_NAME})."
                        updateCheckFailed = false
                    }
                }
                is UpdateCheckResult.Failed -> {
                    Log.w(
                        "STubeUpdate",
                        "cek update gagal tampil manual=$manual: " +
                            result.message
                    )
                    if (manual) {
                        updateCheckStatus = result.message
                        updateCheckFailed = true
                    }
                }
            }
        } catch (e: CancellationException) {
            Log.i("STubeUpdate", "cek update dibatalkan")
            throw e
        } catch (e: Exception) {
            Log.w(
                "STubeUpdate",
                "cek update gagal ${e.javaClass.simpleName}: " +
                    "${e.message}"
            )
            if (manual) {
                updateCheckStatus = "Cek update gagal " +
                    "(${e.javaClass.simpleName}). Coba lagi."
                updateCheckFailed = true
            }
        }
    }
}

// Alur update: panel tidak pernah hilang di tengah jalan. Tap Update
// mengubah panel jadi progres unduhan asli, lalu verifikasi, lalu
// izin install bila perlu, baru panel pemasang Android. Kegagalan
// tahap mana pun tampil di panel yang sama dengan sebabnya.
fun tryInstall(info: UpdateInfo, file: java.io.File) {
    try {
        if (!Updater.canInstall(context)) {
            update = UpdateUiState.NeedPermission(info, file)
            return
        }
        Updater.launchInstaller(context, file)
        update = UpdateUiState.Installing(info, file)
    } catch (e: Exception) {
        update = UpdateUiState.Failed(
            info,
            (e as? UpdateException)?.message
                ?: "Update gagal: ${e.message ?: "sebab tidak diketahui"}",
            file
        )
    }
}

fun startUpdate(info: UpdateInfo, existingFile: java.io.File? = null) {
    if (updateJob?.isActive == true) return
    updateJob = scope.launch {
        var file = existingFile?.takeIf { it.exists() && it.length() > 0 }
        try {
            if (file == null) {
                update = UpdateUiState.Downloading(info, 0L, info.sizeBytes)
                file = Updater.download(context, info) {
                        downloaded, total, speed ->
                    update = UpdateUiState.Downloading(
                        info, downloaded, total, speed
                    )
                }
            }
            update = UpdateUiState.Verifying(info, file)
            Updater.verify(context, info, file)
            tryInstall(info, file)
        } catch (e: CancellationException) {
            update = UpdateUiState.Available(
                info,
                "Unduhan dibatalkan. Tap Update untuk mengunduh lagi."
            )
        } catch (e: Exception) {
            update = UpdateUiState.Failed(
                info,
                (e as? UpdateException)?.message
                    ?: "Update gagal: ${e.message ?: "sebab tidak diketahui"}",
                file?.takeIf { it.exists() }
            )
        }
    }
}

// Kembali dari pengaturan izin install: bila izin sudah diberikan,
// unduhan yang sudah ada langsung lanjut ke installer tanpa
// mengunduh ulang.
}
