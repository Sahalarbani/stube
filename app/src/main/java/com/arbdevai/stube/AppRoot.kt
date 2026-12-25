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
import androidx.compose.runtime.MutableState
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
import kotlinx.coroutines.flow.distinctUntilChanged
import okhttp3.OkHttpClient
import okhttp3.Request


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun STubeApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Root TIDAK collect PlayerUiState penuh: perubahan
    // buffering/quality/isPlaying tidak boleh menginvalidasi
    // feed+navbar+channel. Root hanya membaca potongan
    // sempit yang benar-benar menentukan layout/back.
    val playerMode by remember {
        PlayerController.state.map { it.mode }
            .distinctUntilChanged()
    }.collectAsState(initial = PlayerMode.NONE)
    val playerUrl by remember {
        PlayerController.state.map { it.url }
            .distinctUntilChanged()
    }.collectAsState(initial = "")
    val playerEnded by remember {
        PlayerController.state.map { it.ended }
            .distinctUntilChanged()
    }.collectAsState(initial = false)
    val playerPlaying by remember {
        PlayerController.state.map { it.isPlaying }
            .distinctUntilChanged()
    }.collectAsState(initial = false)
    val playerLiveMode by remember {
        PlayerController.state.map { it.liveMode }
            .distinctUntilChanged()
    }.collectAsState(initial = false)

    val fullscreenState = rememberSaveable {
        mutableStateOf(false)
    }
    var fullscreen by fullscreenState
    val tabState = rememberSaveable(stateSaver = AppTabSaver) {
        mutableStateOf(AppTab.BERANDA)
    }
    var tab by tabState
    val channelTargetState = rememberSaveable(
        stateSaver = ChannelTargetSaver
    ) { mutableStateOf<ChannelTarget?>(null) }
    var channelTarget by channelTargetState
    val channelResolvedUrlState = rememberSaveable {
        mutableStateOf<String?>(null)
    }
    var channelResolvedUrl by channelResolvedUrlState
    val playlistItemState = rememberSaveable(
        stateSaver = PlaylistItemSaver
    ) { mutableStateOf<PlaylistItem?>(null) }
    var playlistItem by playlistItemState
    val channelAbovePlaylistState = rememberSaveable {
        mutableStateOf(false)
    }
    var channelAbovePlaylist by channelAbovePlaylistState
    val focusManager = LocalFocusManager.current
    val pipActive = (context as? MainActivity)
        ?.pipActive?.value ?: false
    val holder = remember {
        STubeHolder(
            context = context,
            scope = scope,
            fullscreenState = fullscreenState,
            tabState = tabState,
            channelTargetState = channelTargetState,
            channelResolvedUrlState = channelResolvedUrlState,
            playlistItemState = playlistItemState,
            channelAbovePlaylistState = channelAbovePlaylistState,
            clearFocus = { focusManager.clearFocus() }
        )
    }
    val openingState = holder.openingState
    val openErrorState = holder.openErrorState
    val sessionId = holder.sessionId
    var homeListEpoch by holder::homeListEpoch
    val homeListState = remember(homeListEpoch) { LazyListState() }
    var query by holder::query
    var submittedQuery by holder::submittedQuery
    var searchOpen by holder::searchOpen
    var settingsOpen by holder::settingsOpen
    var pipEnabled by holder::pipEnabled
    var suggestions by holder::suggestions
    var searchHistory by holder::searchHistory
    var videos by holder::videos
    var historyRecords by holder::historyRecords
    var handledCompletedUrl by holder::handledCompletedUrl
    var loading by holder::loading
    var error by holder::error
    var feedNotice by holder::feedNotice
    var loadJob by holder::loadJob
    var loadGeneration by holder::loadGeneration
    var loadingElapsedSec by holder::loadingElapsedSec
    var openingJob by holder::openingJob
    var openingDeferred by holder::openingDeferred
    var openingGeneration by holder::openingGeneration
    var pendingImpressionUrl by holder::pendingImpressionUrl
    var queue by holder::queue
    var queueDisplayCount by holder::queueDisplayCount
    var currentVideo by holder::currentVideo
    var playHistory by holder::playHistory
    var queueMode by holder::queueMode
    var sessionSignals by holder::sessionSignals
    var recentCompleted by holder::recentCompleted
    var queueNotice by holder::queueNotice
    var queueNoticeSticky by holder::queueNoticeSticky
    var queueBuilding by holder::queueBuilding
    var queueJob by holder::queueJob
    var queueGeneration by holder::queueGeneration
    var queuePoolVersion by holder::queuePoolVersion
    var queueFrozenTop by holder::queueFrozenTop
    var lastQueuePool by holder::lastQueuePool
    var lastQueueProfile by holder::lastQueueProfile
    var queueRelatedArrived by holder::queueRelatedArrived
    var autoplay by holder::autoplay
    var update by holder::update
    var updateJob by holder::updateJob
    var updateCheckStatus by holder::updateCheckStatus
    var updateCheckFailed by holder::updateCheckFailed
    var updateCheckJob by holder::updateCheckJob
    var commentsOpen by holder::commentsOpen
    var playerSettingsOpen by holder::playerSettingsOpen
    var category by holder::category
    var listSource by holder::listSource
    var currentSource by holder::currentSource
    var playStartedAt by holder::playStartedAt
    var webOpened by holder::webOpened
    var lastWebTab by holder::lastWebTab
    var webReloadSignal by holder::webReloadSignal
    var feedRefreshing by holder::feedRefreshing
    var feedReserve by holder::feedReserve
    var channelResolving by holder::channelResolving
    var channelJob by holder::channelJob
    var channelError by holder::channelError
    var manualQueueTitle by holder::manualQueueTitle
    var manualOrder by holder::manualOrder
    var manualPlaylistDetail by holder::manualPlaylistDetail
    var manualJob by holder::manualJob
    var manualGeneration by holder::manualGeneration
    var historyRefreshing by holder::historyRefreshing
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val showNavbar = BackPolicy.navbarVisible(
        fullscreen = fullscreen,
        keyboardOpen = imeBottom != 0,
        searchOpen = searchOpen,
        playerExpanded =
            playerMode == PlayerMode.EXPANDED,
        channelOpen = channelTarget != null,
        playlistOpen = playlistItem != null
    )

    // Pemuatan daftar (hotfix v0.8.1/v0.8.2): cache tampil
    // SEGERA sambil refresh di belakang; tanpa cache skeleton
    // berindikator detik berjalan dengan batas longgar jaringan
    // lambat; hasil parsial langsung tampil; gagal total ->
    // cache berpenanda / error + Coba lagi. Skeleton tidak abadi,
    // tapi juga tidak menukar menunggu jadi error cepat.
    val currentQuery by rememberUpdatedState(query)
    LaunchedEffect(query, searchOpen) {
        val q = query.trim()
        if (!searchOpen || q.isEmpty()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        val result = ExtractorRepo.suggestions(q)
        if (currentQuery.trim() == q) suggestions = result
    }

    // Cek update independen dari pemuatan Beranda: jalan paralel,
    // retry di Updater, kegagalan ter-log dan (manual) tampil.
    val currentUpdate by rememberUpdatedState(update)
    DisposableEffect(context) {
        val activity = context as? ComponentActivity
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                val state = currentUpdate
                if (state is UpdateUiState.NeedPermission &&
                    Updater.canInstall(context)
                ) {
                    holder.tryInstall(state.info, state.file)
                }
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    LaunchedEffect(tab) {
        if (tab == AppTab.RIWAYAT) holder.refreshHistory()
    }

    LaunchedEffect(Unit) {
        holder.load("personal") { onPartial ->
            PersonalFeedRepo.load(
                sessionId,
                refreshCount =
                    holder.variantStateFor("personal").refreshCount,
                onPartial = onPartial
            )
        }
        holder.refreshHistory()
    }

    // Cek update TIDAK menunggu Beranda: efek terpisah, paralel,
    // panel muncul walau Beranda error/lambat.
    LaunchedEffect(Unit) {
        // Jangan berebut CPU/jaringan dengan cold start+feed.
        delay(8_000)
        holder.checkUpdate(manual = false)
    }

    // Posisi player diperbarui berkala untuk slider dan miniplayer.
    LaunchedEffect(playerMode) {
        while (playerMode != PlayerMode.NONE) {
            PlayerController.refreshPosition()
            delay(500)
        }
    }

    // Catat perilaku menonton ke database lokal: tiap detik yang
    // benar-benar diputar dihitung, disimpan berkala (posisi +
    // delta detik) dan saat video berganti/ditutup. Ditinggal
    // < 15 detik = skip cepat (sinyal negatif selera).
    LaunchedEffect(playerUrl) {
        val url = playerUrl
        if (url.isBlank()) return@LaunchedEffect
        val playingItem = VideoItem(
            url = url,
            title = PlayerController.state.value.title,
            uploader = PlayerController.state.value.uploader,
            durationSec = PlayerController.state.value.durationMs / 1000,
            viewCount = PlayerController.state.value.viewCount,
            thumbnail = PlayerController.state.value.thumbnail,
            isLive = PlayerController.state.value.isLive,
            uploaderAvatar = PlayerController.state.value.uploaderAvatar,
            uploaderUrl = PlayerController.state.value.uploaderUrl
        )
        var sessionSec = 0L
        var persistedSec = 0L
        var lastKnownPositionMs = -1L
        try {
            while (true) {
                delay(1_000)
                val current = PlayerController.state.value
                if (current.url != url ||
                    current.mode == PlayerMode.NONE
                ) {
                    break
                }
                if (current.isPlaying) sessionSec++
                lastKnownPositionMs = PlayerController.positionMs.value
                if (sessionSec - persistedSec >= 5) {
                    val delta = sessionSec - persistedSec
                    persistedSec = sessionSec
                    val position = PlayerController.positionMs.value
                    withContext(Dispatchers.IO) {
                        LocalDb.recordProgress(url, position, delta)
                    }
                }
            }
        } finally {
            val position = PlayerController.state.value
                .takeIf { it.url == url }?.let { PlayerController.positionMs.value }
                ?: lastKnownPositionMs
            val delta = sessionSec - persistedSec
            val completed = handledCompletedUrl == url
            // Ditinggal sebelum selesai dan belum lama = skip,
            // detik persisnya dicatat (bukan cuma <15 detik).
            val skipped = !completed && sessionSec in 1..39
            // Sinyal SESI (memori saja, tidak ke DB permanen):
            // skip < 15 detik negatif kuat cluster/channel sesi
            // ini; tonton > 80% positif + jadi benih related
            // antrean berikutnya (2-3 terakhir yang selesai).
            val durationMs = PlayerController.state.value
                .takeIf { it.url == url }?.durationMs ?: 0L
            val fraction = when {
                completed -> 1.0
                durationMs > 0 && position > 0 ->
                    position.toDouble() / durationMs
                else -> 0.0
            }
            if (!completed && sessionSec in 1..14) {
                sessionSignals =
                    sessionSignals.recordSkip(playingItem, sessionSec)
            }
            if (fraction > 0.8) {
                sessionSignals = sessionSignals
                    .recordCompletion(playingItem, fraction)
                recentCompleted = (listOf(playingItem) +
                    recentCompleted.filter { it.url != url })
                    .take(3)
            }
            val source = currentSource
            val startedAt = playStartedAt
            withContext(NonCancellable + Dispatchers.IO) {
                if (position >= 0 || delta > 0) {
                    LocalDb.recordProgress(url, position, delta)
                }
                if (skipped) LocalDb.recordSkip(url, sessionSec)
                if (sessionSec > 0) {
                    LocalDb.recordPlayEvent(
                        url = url,
                        sessionId = sessionId,
                        source = source,
                        startedAt = startedAt,
                        watchedSec = sessionSec,
                        completed = completed,
                        skipAtSec = if (skipped) sessionSec else -1
                    )
                }
            }
            holder.refreshHistory()
        }
    }

    // Klik impresi dicatat hanya sesudah video terbukti
    // benar-benar diputar (isPlaying dari service), bukan saat
    // resolve/play diminta.
    LaunchedEffect(
        playerUrl, playerPlaying, pendingImpressionUrl
    ) {
        val pending = pendingImpressionUrl ?: return@LaunchedEffect
        if (!playerPlaying) return@LaunchedEffect
        val pendingId = videoIdOf(pending)
        if (pendingId == null ||
            pendingId != videoIdOf(playerUrl)
        ) {
            return@LaunchedEffect
        }
        pendingImpressionUrl = null
        withContext(Dispatchers.IO) {
            LocalDb.recordImpressionClick(pending)
        }
    }

    // Video habis sampai akhir: catat selesai (sekali per URL),
    // terlepas dari autoplay nyala/mati.
    LaunchedEffect(playerEnded, playerUrl) {
        if (playerEnded && playerUrl.isNotBlank() &&
            handledCompletedUrl != playerUrl
        ) {
            handledCompletedUrl = playerUrl
            val url = playerUrl
            withContext(Dispatchers.IO) { LocalDb.recordCompleted(url) }
            holder.refreshHistory()
        }
    }

    // Autoplay lanjut antrean + prefetch berikutnya dikerjakan
    // PlaybackService (pemilik antrean), bukan UI: tetap jalan
    // saat activity mati/latar belakang. Di sini hanya
    // rekonsiliasi tampilan bila service berpindah video
    // (next/prev/autoplay panel/headset/latar): antrean UI
    // digeser, lalu antrean dibangun ulang untuk video baru
    // dan disinkronkan kembali ke service.
    // opening masuk kunci: transisi service yang terjadi saat
    // UI membuka video tidak hilang permanen; begitu opening
    // selesai efek jalan lagi dan merekonsiliasi URL terakhir.
    LaunchedEffect(playerUrl) {
        // Tunggu opening selesai tanpa membaca state-nya
        // di root: transisi service saat UI membuka video
        // tidak hilang, URL lama bukan transisi service.
        snapshotFlow { openingState.active }
            .first { !it }
        val url = playerUrl
        if (url.isBlank() ||
            playerMode == PlayerMode.NONE
        ) {
            return@LaunchedEffect
        }
        val current = currentVideo
        if (current?.url == url) return@LaunchedEffect
        val index = queue.indexOfFirst { it.url == url }
        val adopted = if (index >= 0) {
            queue[index]
        } else {
            VideoItem(
                url = url,
                title = PlayerController.state.value.title,
                uploader = PlayerController.state.value.uploader,
                durationSec = PlayerController.state.value.durationMs / 1000,
                viewCount = PlayerController.state.value.viewCount,
                thumbnail = PlayerController.state.value.thumbnail,
                isLive = PlayerController.state.value.isLive,
                uploaderAvatar = PlayerController.state.value.uploaderAvatar,
                uploaderUrl = PlayerController.state.value.uploaderUrl
            )
        }
        val remaining = if (index >= 0) {
            queue.drop(index + 1)
        } else {
            emptyList()
        }
        if (current != null && current.url != url) {
            playHistory = (playHistory + current).takeLast(20)
        }
        currentSource = if (current != null &&
            handledCompletedUrl == current.url
        ) {
            PlaySource.AUTOPLAY
        } else {
            PlaySource.MANUAL
        }
        playStartedAt = System.currentTimeMillis()
        currentVideo = adopted
        queue = listOf(adopted) + remaining
        val manualPos = manualOrder.indexOfFirst { item ->
            item.url == url
        }
        if (manualQueueTitle != null && manualPos >= 0) {
            // Transisi antrean playlist manual (termasuk prev
            // ke item sebelumnya): urutan apa adanya dari
            // manualOrder penuh, ranker tidak ikut campur,
            // habis = berhenti.
            queue = manualOrder.drop(manualPos)
            queueDisplayCount = queue.size - 1
            queueNotice = null
            PlayerController.syncQueue(
                currentUrl = adopted.url,
                upcoming = queue.drop(1),
                autoplay = autoplay
            )
            return@LaunchedEffect
        }
        if (manualQueueTitle != null) {
            manualQueueTitle = null
            manualOrder = emptyList()
            manualPlaylistDetail = null
            manualGeneration++
            manualJob?.cancel()
        }
        queueDisplayCount =
            (queueDisplayCount - index.coerceAtLeast(0))
                .coerceAtLeast(0)
        holder.startQueueBuild(adopted, remaining)
    }

    // Matriks back resmi (BackPolicy murni + test): satu
    // handler mengikuti tabel, bukan handler per lapisan
    // yang urutannya bergantung registrasi. Dialog/sheet
    // komponen (AlertDialog/ModalBottomSheet kualitas)
    // menangani back-nya sendiri di jendelanya; aksi
    // CLOSE_DIALOG_OR_SHEET di tabel untuk dialog komponen;
    // CLOSE_PLAYER_SHEET = sheet komentar Rilis D (overlay
    // sendiri, ditutup handler ini sesuai tabel). WebFeed menangani
    // popup/goBack di dalam WebView hanya saat tidak ada
    // lapisan native di atasnya (backEnabled di bawah).
    // Fullscreen dipulihkan rememberSaveable sesudah recreate
    // wajib memulihkan orientasi juga (konfirmasi roxmax):
    // state true dengan orientasi portrait = layout salah
    // sampai user menekan back.
    LaunchedEffect(fullscreen, pipActive) {
        // Di PiP orientasi dilepas (jendela PiP yang mengatur);
        // keluar PiP memulihkan fullscreen/portrait semula.
        (context as? Activity)?.requestedOrientation =
            when {
                pipActive ->
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                fullscreen ->
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
    }

    // Immersive hanya saat fullscreen + player expanded +
    // tidak ada dialog/sheet: keluar fullscreen, back,
    // minimize/stop (mode berubah), atau dialog terbuka
    // semuanya mengembalikan status+nav bar lewat satu
    // boolean ini. Dialog komponen (update/pengaturan/
    // kualitas) tidak boleh tampil di layar tanpa bar.
    // Params PiP selalu mutakhir (auto-enter API31+ membaca
    // params terakhir saat user keluar; API29-30 memakai
    // eligible yang sama di onUserLeaveHint).
    LaunchedEffect(pipEnabled) {
        PlayerController.state.collect { s ->
            (context as? MainActivity)?.refreshPipParams(
                eligible = PipPolicy.shouldAutoPip(
                    pipEnabled = pipEnabled,
                    playerExpanded = s.mode == PlayerMode.EXPANDED,
                    playWhenReady = s.playWhenReady,
                    ended = s.ended,
                    hasVideo = s.url.isNotBlank()
                ),
                playing = s.isPlaying,
                hasNext = s.hasNext,
                videoWidth = s.videoWidth,
                videoHeight = s.videoHeight
            )
        }
    }
    val immersive = !pipActive && fullscreen &&
        playerMode == PlayerMode.EXPANDED &&
        !playerSettingsOpen && !commentsOpen &&
        !settingsOpen && update == null &&
        updateCheckStatus == null
    val immersiveNow by rememberUpdatedState(immersive)
    LaunchedEffect(immersive) {
        (context as? Activity)?.let { applyImmersive(it, immersive) }
    }
    // Kembali dari latar/chooser: sistem bisa menampilkan
    // bar lagi; terapkan ulang keadaan immersive terkini.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                (context as? Activity)?.let {
                    applyImmersive(it, immersiveNow)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            // Komposisi pergi (activity mati/recreate): jangan
            // tinggalkan jendela tanpa system bars.
            (context as? Activity)?.let { applyImmersive(it, false) }
        }
    }
    // Sheet kualitas tidak boleh nyangkut true sesudah
    // player minimize/fullscreen lepas (immersive terkunci).
    LaunchedEffect(playerMode, fullscreen) {
        if (playerMode != PlayerMode.EXPANDED) {
            playerSettingsOpen = false
        }
    }

    val backAction = BackPolicy.decide(
        BackState(
            // Overlay error punya BackHandler sendiri
            // (OpenErrorOverlay), root tidak membaca state-nya.
            dialogOpen = settingsOpen || update != null ||
                updateCheckStatus != null,
            fullscreen = fullscreen,
            playerSheetOpen = commentsOpen &&
                playerMode == PlayerMode.EXPANDED,
            playerExpanded =
                playerMode == PlayerMode.EXPANDED,
            // OpeningOverlay punya BackHandler sendiri,
            // root tidak membaca state opening.
            opening = false,
            searchOpen = searchOpen,
            channelResolving = channelResolving,
            channelErrorOpen = channelError != null,
            channelAbovePlaylist = channelAbovePlaylist,
            channelOpen = channelTarget != null,
            playlistOpen = playlistItem != null,
            webTabActive = tab.webUrl != null,
            homeTabActive = tab == AppTab.BERANDA
        )
    )
    BackHandler(
        enabled = backAction != BackAction.EXIT_APP &&
            backAction != BackAction.CLOSE_DIALOG_OR_SHEET &&
            backAction != BackAction.CLOSE_WEB_POPUP &&
            backAction != BackAction.WEB_GO_BACK &&
            // Tab web tanpa lapisan: WebFeed yang memutuskan
            // popup/goBack/pulang Beranda dari keadaan WebView.
            !(tab.webUrl != null &&
                backAction == BackAction.GO_HOME_TAB &&
                channelTarget == null && playlistItem == null &&
                !searchOpen && !channelResolving &&
                channelError == null)
    ) {
        when (backAction) {
            BackAction.CLOSE_DIALOG_OR_SHEET -> Unit
                // Dialog jendela terpisah menangani back-nya
                // sendiri; overlay error juga (handler-nya
                // terdaftar sesudah handler ini, jadi menang).
            BackAction.EXIT_FULLSCREEN -> {
                fullscreen = false
                (context as? Activity)?.requestedOrientation =
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            BackAction.CLOSE_PLAYER_SHEET ->
                commentsOpen = false
            BackAction.CANCEL_OPENING -> holder.cancelOpening()
            BackAction.MINIMIZE_PLAYER ->
                PlayerController.setMode(PlayerMode.MINI)
            BackAction.CLOSE_SEARCH -> searchOpen = false
            BackAction.CANCEL_CHANNEL_RESOLVING -> {
                channelJob?.cancel()
                channelJob = null
                channelResolving = false
                channelAbovePlaylist = playlistItem != null &&
                    channelTarget != null && channelAbovePlaylist
            }
            BackAction.CLOSE_CHANNEL_ERROR ->
                channelError = null
            BackAction.CLOSE_CHANNEL_ABOVE_PLAYLIST,
            BackAction.CLOSE_CHANNEL -> {
                channelTarget = null
                channelResolvedUrl = null
                channelAbovePlaylist = false
            }
            BackAction.CLOSE_PLAYLIST -> playlistItem = null
            BackAction.GO_HOME_TAB -> tab = AppTab.BERANDA
            else -> Unit
        }
    }

    // UI PiP: hanya permukaan video, tanpa navbar/kontrol/
    // daftar (cabang render, BUKAN early return: hook sesudah
    // titik ini harus tetap jalan agar urutan komposisi tidak
    // berubah saat masuk/keluar PiP). Keluar PiP memperbesar
    // = UI expanded kembali; tutup PiP = stop (MainActivity).
    if (pipActive) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            PlayerSurface(Modifier.fillMaxSize())
        }
    } else {
    Box(modifier = Modifier.fillMaxSize()) {
        HomeLayer(
            holder = holder,
            playerMode = playerMode,
            homeListState = homeListState
        )

        PlayerLayer(
            fullscreen = fullscreen,
            upNext = queue.drop(1).take(queueDisplayCount),
            queueMode = queueMode,
            onQueueModeChange = { holder.changeQueueMode(it) },
            queueNotice = queueNotice,
            queueBuilding = queueBuilding,
            onRetryQueue = {
                currentVideo?.let { video ->
                    holder.startQueueBuild(video, queue.drop(1))
                }
            },
            autoplay = autoplay,
            manualQueueTitle = manualQueueTitle,
            onChannelClick = {
                val s = PlayerController.state.value
                holder.openChannel(
                    ChannelTarget(
                        name = s.uploader,
                        avatar = s.uploaderAvatar,
                        url = s.uploaderUrl
                            ?: currentVideo?.uploaderUrl,
                        sourceVideoUrl = s.url
                    )
                )
            },
            onOpenNextChannel = { video -> holder.openChannelOf(video) },
            onOpenNext = { video ->
                val detail = manualPlaylistDetail
                val manualPos = manualOrder.indexOfFirst {
                    item -> item.url == video.url
                }
                if (manualQueueTitle != null &&
                    detail != null && manualPos >= 0
                ) {
                    holder.playPlaylist(detail, manualOrder, manualPos)
                } else {
                    holder.open(
                        video, PlaySource.MANUAL,
                        queue.drop(1)
                            .filter { it.url != video.url }
                    )
                }
            },
            onNext = { holder.playNext() },
            onPrevious = { holder.playPrevious() },
            openErrorState = openErrorState,
            onToggleAutoplay = {
                autoplay = !autoplay
                context.getSharedPreferences(
                    "stube_player", Context.MODE_PRIVATE
                ).edit().putBoolean("autoplay", autoplay).apply()
                Log.i(
                    "STubeQueue",
                    "toggle autoplay=$autoplay " +
                        "upcoming=${queue.size - 1}"
                )
                currentVideo?.let { video ->
                    PlayerController.syncQueue(
                        currentUrl = video.url,
                        upcoming = queue.drop(1),
                        autoplay = autoplay
                    )
                }
            },
            onToggleFullscreen = {
                fullscreen = !fullscreen
                (context as? Activity)?.requestedOrientation =
                    if (fullscreen) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
            },
            commentsOpen = commentsOpen,
            onCommentsOpenChange = { commentsOpen = it },
            onSettingsOpenChange = { playerSettingsOpen = it },
            onMinimize = {
                PlayerController.setMode(PlayerMode.MINI)
            },
            onBackground = {
                PlayerController.setMode(PlayerMode.MINI)
                (context as? Activity)?.moveTaskToBack(true)
            },
            showNavbar = showNavbar,
            onExpand = {
                PlayerController.setMode(PlayerMode.EXPANDED)
            },
            onCloseMini = { PlayerController.stop(context) }
        )

        if (showNavbar) {
        BottomNavbar(
            selected = tab,
            onSelect = { picked ->
                if (picked == tab) {
                    when (picked) {
                        AppTab.BERANDA -> scope.launch {
                            homeListState.animateScrollToItem(0)
                        }
                        AppTab.RIWAYAT -> holder.refreshHistory()
                        else -> webReloadSignal++
                    }
                } else {
                    tab = picked
                    if (picked.webUrl != null) {
                            webOpened = true
                            lastWebTab = picked
                        }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    horizontal = Tokens.SpaceLg,
                    vertical = Tokens.SpaceMd
                )
        )
    }
}
    }

    // Overlay error + fallback web: composable kecil
    // terpisah, state holder tidak dibaca root (freeze
    // overlay 02:18 v0.18.2, lihat OpenErrorOverlay.kt).
    OpeningOverlay(
        state = openingState,
        fullscreen = fullscreen,
        onCancel = { holder.cancelOpening() }
    )
    OpenErrorOverlay(
        state = openErrorState,
        playerExpanded =
            playerMode == PlayerMode.EXPANDED,
        onRetry = { video, source, existing ->
            holder.open(video, source, existing)
        }
    )
    WebFallbackOverlay(state = openErrorState)

    DialogLayer(
        holder = holder,
        pipActive = pipActive,
        playerLiveMode = playerLiveMode
    )
}
