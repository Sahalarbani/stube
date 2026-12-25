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



@Composable
internal fun AppEffects(
    holder: STubeHolder,
    tab: AppTab,
    fullscreen: Boolean,
    pipActive: Boolean,
    playerMode: PlayerMode,
    playerUrl: String,
    playerEnded: Boolean,
    playerPlaying: Boolean,
    playerLiveMode: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionId = holder.sessionId
    val openingState = holder.openingState
    val openErrorState = holder.openErrorState
    var homeListEpoch by holder::homeListEpoch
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

    AppPlayerEffects(holder, tab, fullscreen, pipActive, playerMode, playerUrl, playerEnded, playerPlaying, playerLiveMode)
}
