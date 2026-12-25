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

    AppEffects(holder, tab, fullscreen, pipActive, playerMode, playerUrl, playerEnded, playerPlaying, playerLiveMode)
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
