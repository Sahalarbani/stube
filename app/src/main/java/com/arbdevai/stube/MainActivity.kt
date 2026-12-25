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

/**
 * Sembunyi/tampil status bar + navigation bar (v0.16.0).
 * Akar bug screenshot user 2026-12-25: fullscreen lama hanya
 * mengganti orientasi + layout, tidak pernah menyentuh
 * system bars, jadi status bar tetap tampil di atas video.
 * Sekarang satu jalur ini dipakai semua transisi: masuk
 * fullscreen = sembunyi (swipe tepi = tampil sesaat lalu
 * hilang sendiri, perilaku YouTube), keluar/back/dialog/
 * minimize = tampil lagi. Cutout ikut dipakai saat
 * immersive agar video tidak menyisakan strip hitam.
 */
private fun applyImmersive(activity: Activity, immersive: Boolean) {
    val window = activity.window
    val controller =
        WindowCompat.getInsetsController(window, window.decorView)
    if (immersive) {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat
                .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
    val attrs = window.attributes
    val cutout = if (immersive) {
        WindowManager.LayoutParams
            .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    } else {
        WindowManager.LayoutParams
            .LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
    }
    if (attrs.layoutInDisplayCutoutMode != cutout) {
        attrs.layoutInDisplayCutoutMode = cutout
        window.attributes = attrs
    }
    Log.i("STubePlayer", "immersive=$immersive")
}

class MainActivity : ComponentActivity() {

    // PiP sungguhan (v0.17.0): toggle Pengaturan DEFAULT
    // NONAKTIF (keputusan user), persist stube_player.pip_enabled.
    // pipActive dibaca Compose: UI PiP hanya permukaan video.
    val pipActive = mutableStateOf(false)
    private var pipEligible = false
    private var pipPlaying = false
    private var pipHasNext = false
    private var pipVideoWidth = 0
    private var pipVideoHeight = 0
    // Rect permukaan video di jendela (sourceRectHint):
    // transisi PiP mulus dari posisi video asli.
    var pipSourceRect: Rect? = null

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_PIP_PLAY_PAUSE ->
                    PlayerController.togglePlayPause()
                ACTION_PIP_NEXT -> PlayerController.next()
            }
            Log.i("STubePip", "aksi PiP: ${intent.action}")
        }
    }

    private fun pipRemoteAction(
        iconRes: Int,
        title: String,
        action: String,
        requestCode: Int
    ): RemoteAction {
        val intent = Intent(action).setPackage(packageName)
        val pending = PendingIntent.getBroadcast(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(
            Icon.createWithResource(this, iconRes),
            title, title, pending
        )
    }

    private fun buildPipParams(): PictureInPictureParams {
        val (w, h) = PipPolicy.aspectRatio(
            pipVideoWidth, pipVideoHeight
        )
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(w, h))
            .setActions(
                listOf(
                    pipRemoteAction(
                        if (pipPlaying) R.drawable.ic_pause
                        else R.drawable.ic_play,
                        if (pipPlaying) "Jeda" else "Putar",
                        ACTION_PIP_PLAY_PAUSE, 1
                    ),
                    pipRemoteAction(
                        R.drawable.ic_skip_next,
                        "Berikutnya", ACTION_PIP_NEXT, 2
                    ).apply { isEnabled = pipHasNext }
                )
            )
        pipSourceRect?.let { builder.setSourceRectHint(it) }
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            // Android 12+: sistem yang memasukkan PiP saat
            // user keluar, hanya bila layak (toggle nyala +
            // video main). Toggle mati = tidak pernah.
            builder.setAutoEnterEnabled(pipEligible)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    /**
     * Dipanggil Compose tiap keadaan relevan berubah agar
     * params selalu mutakhir saat user keluar aplikasi.
     */
    fun refreshPipParams(
        eligible: Boolean,
        playing: Boolean,
        hasNext: Boolean,
        videoWidth: Int,
        videoHeight: Int
    ) {
        pipEligible = eligible
        pipPlaying = playing
        pipHasNext = hasNext
        pipVideoWidth = videoWidth
        pipVideoHeight = videoHeight
        try {
            setPictureInPictureParams(buildPipParams())
        } catch (e: Exception) {
            Log.w("STubePip", "params gagal: ${e.message}")
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 10-11 (API 29-30): tidak ada auto-enter,
        // masuk PiP manual saat user meninggalkan aplikasi.
        if (android.os.Build.VERSION.SDK_INT < 31 &&
            pipEligible && !isInPictureInPictureMode
        ) {
            try {
                enterPictureInPictureMode(buildPipParams())
                Log.i("STubePip", "masuk PiP onUserLeaveHint")
            } catch (e: Exception) {
                Log.w("STubePip", "masuk PiP gagal: ${e.message}")
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(
            isInPictureInPictureMode, newConfig
        )
        pipActive.value = isInPictureInPictureMode
        Log.i(
            "STubePip",
            "mode PiP=$isInPictureInPictureMode " +
                "lifecycle=${lifecycle.currentState}"
        )
        if (!isInPictureInPictureMode &&
            lifecycle.currentState == Lifecycle.State.CREATED
        ) {
            // User menutup PiP (bukan memperbesar kembali):
            // stop jujur, bukan musik hantu tanpa jendela.
            Log.i("STubePip", "PiP ditutup user, stop")
            PlayerController.stop(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-edge: konten menggambar di bawah status/nav
        // bar, padding inset di Compose yang menjaga jarak
        // (statusBarsPadding/navigationBarsPadding). Tanpa ini
        // menyembunyikan bar di fullscreen menyisakan strip
        // kosong; dengan ini video benar-benar memenuhi layar.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Database lokal perilaku (sumber kebenaran Beranda personal).
        LocalDb.init(this)
        // Izin notifikasi (Android 13+): panel media/notifikasi
        // pemutaran butuh ini. Ditolak bukan berarti pemutaran
        // mati; state jujur ditampilkan di player.
        refreshNotificationPermission()
        // Minta izin hanya sekali seumur instalasi: user yang
        // sudah menolak tidak diganggu dialog tiap onCreate;
        // status jujur tetap tampil di player dan dicek ulang
        // tiap onResume (user bisa mengizinkan dari pengaturan).
        val prefs = getSharedPreferences(
            "stube_player", Context.MODE_PRIVATE
        )
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("notif_permission_asked", false)
        ) {
            prefs.edit()
                .putBoolean("notif_permission_asked", true).apply()
            requestPermissions(
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1
            )
        }
        // UI terhubung ke PlaybackService sebagai MediaController;
        // player + sesi dimiliki service (foreground saat memutar).
        PlayerController.connect(this)
        ContextCompat.registerReceiver(
            this, pipActionReceiver,
            IntentFilter().apply {
                addAction(ACTION_PIP_PLAY_PAUSE)
                addAction(ACTION_PIP_NEXT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Tokens.Accent,
                    background = Tokens.Background,
                    surface = Tokens.Surface,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                // JANGAN pasang pointerInput consume di root ini:
                // v0.4.0 melakukannya untuk mencegah sentuhan bocor
                // ke WebView tersembunyi, hasilnya SEMUA sentuhan
                // aplikasi tertelan (freeze sentuhan di HP user).
                // WebView tersembunyi dicegah menerima sentuhan di
                // WebFeed.kt lewat visibility GONE.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Tokens.BackgroundBrush)
                ) {
                    STubeApp()
                }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )
        if (requestCode == 1) {
            val granted = grantResults.firstOrNull() ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            Log.i(
                "STubePlayback",
                "izin notifikasi granted=$granted"
            )
            PlayerController.setNotificationPermissionDenied(!granted)
        }
    }

    override fun onResume() {
        super.onResume()
        // User mungkin baru mengizinkan/menolak dari pengaturan
        // sistem; state player harus mengikuti keadaan nyata.
        refreshNotificationPermission()
    }

    private fun refreshNotificationPermission() {
        // POST_NOTIFICATIONS hanya ada di Android 13+ (API 33);
        // di bawah itu notifikasi tidak butuh izin runtime.
        val denied = android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        PlayerController.setNotificationPermissionDenied(denied)
    }

    companion object {
        const val ACTION_PIP_PLAY_PAUSE =
            "com.arbdevai.stube.action.PIP_PLAY_PAUSE"
        const val ACTION_PIP_NEXT =
            "com.arbdevai.stube.action.PIP_NEXT"
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(pipActionReceiver)
        } catch (e: Exception) {
            Log.w("STubePip", "unregister gagal: ${e.message}")
        }
        // Lepas MediaController saja; PlaybackService yang sedang
        // memutar tetap foreground dan jalan di latar belakang.
        PlayerController.disconnect()
        super.onDestroy()
    }
}

/** Ukuran byte asli jadi MB satu desimal untuk panel update. */
private fun formatMb(bytes: Long): String =
    String.format(java.util.Locale("id", "ID"), "%.1f MB", bytes / 1_000_000.0)

/**
 * Riwayat pencarian lokal (SharedPreferences, tanpa dependensi baru):
 * maks 20, duplikat (abaikan kapital) naik ke atas. Hanya query yang
 * benar-benar dicari user yang disimpan; chip kategori tidak.
 */
object SearchHistoryStore {
    private const val PREFS = "stube_search"
    private const val KEY = "history"
    private const val MAX = 20

    fun holder.load(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return try {
            val array = org.json.JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                array.optString(i).takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, history: List<String>) {
        val array = org.json.JSONArray()
        history.take(MAX).forEach { array.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, array.toString()).apply()
    }

    fun add(context: Context, query: String): List<String> {
        val q = query.trim()
        if (q.isBlank()) return holder.load(context)
        val next = (listOf(q) + holder.load(context).filter {
            !it.equals(q, ignoreCase = true)
        }).take(MAX)
        save(context, next)
        return next
    }
}

fun formatSpeed(bytesPerSec: Long): String =
    if (bytesPerSec >= 1024 * 1024) {
        String.format(
            java.util.Locale.US, "%.1f MB/dtk",
            bytesPerSec / 1048576.0
        )
    } else {
        "${bytesPerSec / 1024} KB/dtk"
    }

data class Category(
    val label: String,
    val query: String?,
    val personal: Boolean = false
)

enum class AppTab(val label: String, val iconRes: Int, val webUrl: String?) {
    BERANDA("Beranda", R.drawable.ic_nav_home, null),
    SARAN("Saran", R.drawable.ic_nav_spark, WEB_TAB_SARAN),
    // Riwayat = halaman native riwayat lokal STube (v0.7.1,
    // permintaan user), bukan lagi history akun YouTube web.
    RIWAYAT("Riwayat", R.drawable.ic_nav_history, null),
    PROFIL("Profil", R.drawable.ic_nav_person, WEB_TAB_PROFIL)
}

private val AppTabSaver: Saver<AppTab, String> = Saver(
    save = { it.name },
    restore = { name ->
        AppTab.entries.firstOrNull { it.name == name }
            ?: AppTab.BERANDA
    }
)

private val ChannelTargetSaver: Saver<ChannelTarget?, Any> =
    listSaver(
        save = { target ->
            if (target == null) {
                emptyList()
            } else {
                listOf(
                    target.name,
                    target.avatar ?: "",
                    target.url ?: "",
                    target.sourceVideoUrl ?: ""
                )
            }
        },
        restore = { values ->
            if (values.isEmpty()) {
                null
            } else {
                ChannelTarget(
                    name = values[0],
                    avatar = values[1].ifBlank { null },
                    url = values[2].ifBlank { null },
                    sourceVideoUrl = values[3].ifBlank { null }
                )
            }
        }
    )

private val PlaylistItemSaver: Saver<PlaylistItem?, Any> =
    listSaver(
        save = { item ->
            if (item == null) {
                emptyList()
            } else {
                listOf(
                    item.url,
                    item.title,
                    item.thumbnail ?: "",
                    item.streamCount.toString(),
                    item.uploader,
                    item.uploaderUrl ?: ""
                )
            }
        },
        restore = { values ->
            if (values.isEmpty()) {
                null
            } else {
                PlaylistItem(
                    url = values[0],
                    title = values[1],
                    thumbnail = values[2].ifBlank { null },
                    streamCount = values[3].toLongOrNull() ?: 0L,
                    uploader = values[4],
                    uploaderUrl = values[5].ifBlank { null }
                )
            }
        }
    )

private val Categories = listOf(
    // Untukmu = Beranda personal dari database lokal (default).
    // Trending = jelajah umum lama, tetap ada, tidak dihapus diam-diam.
    Category("Untukmu", null, personal = true),
    Category("Trending", null),
    Category("Musik", "musik indonesia terbaru"),
    Category("Game", "gameplay indonesia"),
    Category("Live", "live streaming indonesia"),
    Category("Berita", "berita hari ini"),
    Category("Komedi", "komedi indonesia")
)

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
    var homeListEpoch by remember { mutableStateOf(0) }
    val homeListState = remember(homeListEpoch) { LazyListState() }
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Halaman pencarian punya search bar sendiri; header
            // global disembunyikan saat terbuka agar tidak dobel
            // (koreksi HP user 17:17).
            if (!fullscreen && !searchOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = Tokens.ScreenMargin,
                            vertical = Tokens.SpaceMd
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "STube",
                        fontSize = Tokens.TextLogo,
                        fontWeight = FontWeight.Bold,
                        color = Tokens.Accent
                    )
                    Spacer(Modifier.width(Tokens.SpaceMd))
                    // Pill pencarian hanya tombol membuka halaman
                    // pencarian sendiri; header bersih tanpa tombol
                    // Cek update (pindah ke Profil > Pengaturan).
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(Tokens.RadiusPill))
                            .background(Tokens.GlassFill)
                            .border(
                                Tokens.BorderWidth,
                                Tokens.GlassBorder,
                                RoundedCornerShape(Tokens.RadiusPill)
                            )
                            .clickable { searchOpen = true }
                            .padding(
                                horizontal = Tokens.SpaceLg,
                                vertical = Tokens.SpaceMd
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            query.ifBlank { "Cari video" },
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextBody,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = "Buka pencarian",
                            tint = Tokens.TextPrimary,
                            modifier = Modifier.size(Tokens.IconSize)
                        )
                    }
                }
                if (tab == AppTab.BERANDA && !searchOpen) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Tokens.ScreenMargin),
                    horizontalArrangement = Arrangement.spacedBy(Tokens.SpaceSm)
                ) {
                    items(Categories, key = { it.label }) { item ->
                        CategoryChip(
                            label = item.label,
                            selected = item == category
                        ) {
                            category = item
                            query = ""
                            holder.loadCategory(item)
                        }
                    }
                }
                Spacer(Modifier.height(Tokens.SpaceMd))
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                // Satu WebView bersama tetap hidup setelah tab web
                // pertama dibuka (sesi + halaman tidak hilang saat
                // mampir ke Beranda), ditutup lapisan Beranda yang
                // opak saat tidak terlihat dan di-pause di dalamnya.
                if (webOpened) {
                    WebFeedScreen(
                        targetUrl = (tab.webUrl ?: lastWebTab.webUrl) ?: WEB_TAB_SARAN,
                        visible = tab.webUrl != null && !searchOpen,
                        reloadSignal = webReloadSignal,
                        paused = playerMode == PlayerMode.EXPANDED,
                        backEnabled = tab.webUrl != null &&
                            !searchOpen &&
                            channelTarget == null &&
                            playlistItem == null &&
                            !channelResolving &&
                            channelError == null &&
                            settingsOpen.not() &&
                            update == null &&
                            updateCheckStatus == null &&
                            playerMode != PlayerMode.EXPANDED,
                        onWatchVideo = { holder.openVideoId(it) },
                        onExit = { tab = AppTab.BERANDA },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                // Gear Pengaturan melayang kecil
                                // di Profil, tidak lagi kartu
                                // besar yang makan ruang atas.
                                top = Tokens.SpaceXs,
                                bottom = Tokens.NavClearance
                            )
                    )
                }
                if (tab == AppTab.BERANDA && !searchOpen &&
                    channelTarget == null && playlistItem == null &&
                    playerMode != PlayerMode.EXPANDED) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Tokens.BackgroundBrush)
                ) {
                // Pull-to-refresh seperti YouTube: tarik ke
                // bawah saat daftar di paling atas (temuan HP
                // 2026-12-23 19:00 feed tidak bisa refresh).
                PullToRefreshBox(
                    isRefreshing = feedRefreshing,
                    onRefresh = { holder.refreshFeed() },
                    modifier = Modifier.fillMaxSize()
                ) {
                when {
                    loading -> SkeletonList()
                    // Error/kosong tetap LazyColumn agar
                    // pull-to-refresh bekerja juga di keadaan ini,
                    // bukan hanya daftar berisi.
                    error != null -> LazyColumn(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillParentMaxSize()
                                    .padding(Tokens.SpaceLg),
                                verticalArrangement =
                                    Arrangement.Center,
                                horizontalAlignment =
                                    Alignment.CenterHorizontally
                            ) {
                                Text(
                                    error ?: "",
                                    color = Tokens.TextPrimary,
                                    fontSize = Tokens.TextBody
                                )
                                TextButton(onClick = {
                                    holder.refreshFeed()
                                }) {
                                    Text(
                                        "Coba lagi",
                                        color = Tokens.Accent
                                    )
                                }
                            }
                        }
                    }
                    videos.isEmpty() -> LazyColumn(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Box(
                                modifier =
                                    Modifier.fillParentMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Tidak ada video ditemukan",
                                    color = Tokens.TextSecondary,
                                    fontSize = Tokens.TextBody
                                )
                            }
                        }
                    }
                    else -> {
                    val nearFeedEnd by remember(
                        homeListState, videos.size, feedReserve.size
                    ) {
                        derivedStateOf {
                            val info = homeListState.layoutInfo
                            val last = info.visibleItemsInfo
                                .lastOrNull()?.index ?: -1
                            feedReserve.isNotEmpty() &&
                                info.totalItemsCount > 0 &&
                                last >= info.totalItemsCount - 6
                        }
                    }
                    LaunchedEffect(nearFeedEnd, feedReserve) {
                        if (nearFeedEnd && feedReserve.isNotEmpty()) {
                            val append = feedReserve.take(
                                FeedVariantLimits.DISPLAY_SIZE
                            )
                            val shownUrls = videos.map { it.url }.toSet()
                            val fresh = append.filter {
                                it.url !in shownUrls
                            }
                            feedReserve = feedReserve.drop(append.size)
                            if (fresh.isNotEmpty()) {
                                videos = videos + fresh
                                holder.recordImpressionsOncePerSession(fresh)
                                Log.i(
                                    "STubeFeed",
                                    "append reserve +" + fresh.size +
                                        " tampil=" + videos.size +
                                        " sisaReserve=" +
                                        feedReserve.size
                                )
                            }
                        }
                    }
                    LazyColumn(
                        state = homeListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = Tokens.ScreenMargin,
                            vertical = Tokens.SpaceXs
                        ),
                        verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
                    ) {
                        if (feedNotice != null) {
                            item {
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically
                                ) {
                                    Text(
                                        feedNotice ?: "",
                                        color = Tokens.TextSecondary,
                                        fontSize = Tokens.TextBody,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = {
                                        holder.loadCategory(category)
                                    }) {
                                        Text(
                                            "Coba lagi",
                                            color = Tokens.Accent
                                        )
                                    }
                                }
                            }
                        }
                        items(videos, key = { it.url }) { video ->
                            VideoCard(
                                video = video,
                                onClick = { holder.openFromList(video) },
                                onChannelClick = {
                                    holder.openChannelOf(video)
                                },
                                onNotInterested = {
                                    videos = videos.filter { item ->
                                        item.url != video.url
                                    }
                                    feedReserve = feedReserve.filter {
                                        item -> item.url != video.url
                                    }
                                    val queuePos = queue
                                        .indexOfFirst { item ->
                                            item.url == video.url
                                        }
                                    if (queuePos > 0) {
                                        queue = queue.filterIndexed {
                                                index, item ->
                                            index == 0 ||
                                                item.url != video.url
                                        }
                                        if (queuePos <=
                                            queueDisplayCount
                                        ) {
                                            queueDisplayCount--
                                        }
                                        currentVideo?.let { current ->
                                            PlayerController.syncQueue(
                                                currentUrl = current.url,
                                                upcoming = queue.drop(1),
                                                autoplay = autoplay
                                            )
                                        }
                                    }
                                    scope.launch(Dispatchers.IO) {
                                        LocalDb.recordNotInterested(video)
                                    }
                                }
                            )
                        }
                        item { Spacer(Modifier.height(Tokens.BottomClearance)) }
                    }
                    }
                }
                }
                }
                }
                if (tab == AppTab.RIWAYAT && !searchOpen &&
                    channelTarget == null && playlistItem == null &&
                    playerMode != PlayerMode.EXPANDED) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Tokens.BackgroundBrush)
                ) {
                    PullToRefreshBox(
                        isRefreshing = historyRefreshing,
                        onRefresh = {
                            historyRefreshing = true
                            refreshHistory {
                                historyRefreshing = false
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                    HistoryPage(
                        records = historyRecords,
                        onOpen = { record ->
                            val picked = record.toVideoItem()
                            val rest = historyRecords
                                .map { rec -> rec.toVideoItem() }
                                .filter { it.url != picked.url }
                            holder.open(picked, PlaySource.HISTORY, rest)
                        },
                        onDelete = { record ->
                            scope.launch(Dispatchers.IO) {
                                LocalDb.deleteHistoryItem(record.videoId)
                                holder.refreshHistory()
                            }
                        },
                        onClearAll = {
                            scope.launch(Dispatchers.IO) {
                                LocalDb.clearHistory()
                                holder.refreshHistory()
                            }
                        },
                        onChannelClick = { record ->
                            holder.openChannel(
                                ChannelTarget(
                                    name = record.uploader,
                                    avatar = record.uploaderAvatar,
                                    url = record.uploaderUrl,
                                    sourceVideoUrl = record.url
                                )
                            )
                        }
                    )
                    }
                }
                }
                if (tab == AppTab.PROFIL && !searchOpen) {
                    // Cukup ikon gear kecil melayang (koreksi HP
                    // 17:17); isi Pengaturan (versi + Cek update)
                    // di dialog, bukan kartu teks memenuhi layar.
                    IconButton(
                        onClick = { settingsOpen = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(
                                horizontal = Tokens.ScreenMargin,
                                vertical = Tokens.SpaceSm
                            )
                            .clip(CircleShape)
                            .background(Tokens.GlassFillStrong)
                            .border(
                                Tokens.BorderWidth,
                                Tokens.GlassBorder,
                                CircleShape
                            )
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_settings),
                            contentDescription = "Pengaturan",
                            tint = Tokens.TextPrimary,
                            modifier = Modifier
                                .size(Tokens.IconSizeSmall)
                        )
                    }
                }
                if (searchOpen) {
                    SearchPage(
                        query = query,
                        suggestions = suggestions,
                        history = searchHistory,
                        onQueryChange = { query = it },
                        onSearch = { holder.submitSearch() },
                        onPick = { holder.submitSearch(it) },
                        onClearQuery = { query = "" },
                        onDeleteHistoryItem = { item ->
                            searchHistory = searchHistory
                                .filter { it != item }
                            SearchHistoryStore.save(
                                context, searchHistory
                            )
                        },
                        onClearHistory = {
                            searchHistory = emptyList()
                            SearchHistoryStore.save(
                                context, emptyList()
                            )
                        },
                        onClose = { searchOpen = false }
                    )
                }
            }
        }

        // Halaman channel/playlist di atas tab; ExpandedPlayer
        // dan MiniPlayer dirender sesudahnya = selalu di atas.
        // ChannelPage tetap ter-compose di bawah PlaylistPage
        // (tab/scroll/pagination tidak dibuang); channel dari
        // playlist jadi lapisan di atasnya. key menjaga state
        // saat urutan lapisan bertukar.
        val channelLayer: @Composable () -> Unit = {
            val activeChannel = channelTarget
            val activeChannelUrl = channelResolvedUrl
            if (activeChannel != null && activeChannelUrl != null) {
                key(activeChannelUrl) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .clickable(
                                interactionSource = remember {
                                    MutableInteractionSource()
                                },
                                indication = null
                            ) {}
                    ) {
                        ChannelPage(
                            target = activeChannel,
                            resolvedUrl = activeChannelUrl,
                            active = playlistItem == null ||
                                channelAbovePlaylist,
                            onBack = {
                                channelTarget = null
                                channelResolvedUrl = null
                                channelAbovePlaylist = false
                            },
                            onOpenVideo = { video, rest ->
                                holder.open(video, PlaySource.MANUAL, rest)
                            },
                            onOpenPlaylist = {
                                channelAbovePlaylist = false
                                playlistItem = it
                            }
                        )
                    }
                }
            }
        }
        val playlistLayer: @Composable () -> Unit = {
            val activePlaylist = playlistItem
            if (activePlaylist != null) {
                key(activePlaylist.url) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .clickable(
                                interactionSource = remember {
                                    MutableInteractionSource()
                                },
                                indication = null
                            ) {}
                    ) {
                        PlaylistPage(
                            item = activePlaylist,
                            active = channelTarget == null ||
                                !channelAbovePlaylist,
                            onBack = { playlistItem = null },
                            onPlay = { detail, order, index ->
                                holder.playPlaylist(detail, order, index)
                            },
                            onChannelClick = { target ->
                                holder.openChannel(
                                    target,
                                    abovePlaylist = true
                                )
                            }
                        )
                    }
                }
            }
        }
        if (channelAbovePlaylist) {
            playlistLayer()
            channelLayer()
        } else {
            channelLayer()
            playlistLayer()
        }
        if (channelResolving) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(Tokens.RadiusPill))
                    .background(Tokens.GlassFillStrong)
                    .border(
                        Tokens.BorderWidth,
                        Tokens.GlassBorder,
                        RoundedCornerShape(Tokens.RadiusPill)
                    )
                    .padding(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.SpaceMd
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Tokens.IconSizeSmall),
                    color = Tokens.Accent,
                    strokeWidth = Tokens.SpaceXs
                )
                Spacer(Modifier.width(Tokens.SpaceSm))
                Text(
                    "Membuka channel…",
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextBody
                )
            }
        }
        if (channelError != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.BottomClearance
                    )
                    .clip(RoundedCornerShape(Tokens.RadiusThumb))
                    .background(Tokens.GlassFillStrong)
                    .border(
                        Tokens.BorderWidth,
                        Tokens.Error,
                        RoundedCornerShape(Tokens.RadiusThumb)
                    )
                    .padding(Tokens.SpaceMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    channelError ?: "",
                    color = Tokens.Error,
                    fontSize = Tokens.TextMeta,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { channelError = null }) {
                    Text("Tutup", color = Tokens.Accent)
                }
            }
        }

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

    if (settingsOpen && !pipActive) {
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            title = { Text("Pengaturan") },
            text = {
                Column {
                    Text("STube ${BuildConfig.VERSION_NAME}")
                    Spacer(Modifier.height(Tokens.SpaceMd))
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Picture-in-Picture")
                            Text(
                                "Video melayang saat keluar " +
                                    "aplikasi. Mati = hanya " +
                                    "suara latar.",
                                fontSize = Tokens.TextCaption,
                                color = Tokens.TextSecondary
                            )
                        }
                        Switch(
                            checked = pipEnabled,
                            onCheckedChange = { enabled ->
                                pipEnabled = enabled
                                context.getSharedPreferences(
                                    "stube_player",
                                    Context.MODE_PRIVATE
                                ).edit()
                                    .putBoolean(
                                        "pip_enabled", enabled
                                    ).apply()
                                Log.i(
                                    "STubePip",
                                    "toggle PiP=$enabled"
                                )
                            }
                        )
                    }
                    Spacer(Modifier.height(Tokens.SpaceSm))
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Mode live / background musik")
                            Text(
                                "Musik tetap jalan berdampingan " +
                                    "aplikasi lain (mis. live " +
                                    "TikTok), tidak di-pause dan " +
                                    "tidak merebut mic.",
                                fontSize = Tokens.TextCaption,
                                color = Tokens.TextSecondary
                            )
                        }
                        Switch(
                            checked = playerLiveMode,
                            onCheckedChange = { enabled ->
                                PlayerController.setLiveMode(
                                    context, enabled
                                )
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        settingsOpen = false
                        holder.checkUpdate(manual = true)
                    }
                ) {
                    Text("Cek update", color = Tokens.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { settingsOpen = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    updateCheckStatus?.let { status ->
        AlertDialog(
            onDismissRequest = { updateCheckStatus = null },
            title = { Text("Update STube") },
            text = { Text(status) },
            confirmButton = {
                if (updateCheckFailed) {
                    TextButton(onClick = { holder.checkUpdate(manual = true) }) {
                        Text("Coba lagi")
                    }
                } else {
                    TextButton(onClick = { updateCheckStatus = null }) {
                        Text("Tutup")
                    }
                }
            },
            dismissButton = {
                if (updateCheckFailed) {
                    TextButton(onClick = { updateCheckStatus = null }) {
                        Text("Tutup")
                    }
                }
            }
        )
    }

    update?.let { state ->
        val info = state.info
        // Selama unduh/verifikasi panel tidak bisa ditutup tidak
        // sengaja (tap luar / tombol back); hanya Batal yang menghentikan.
        val busy = state is UpdateUiState.Downloading ||
            state is UpdateUiState.Verifying
        AlertDialog(
            onDismissRequest = { if (!busy) update = null },
            title = { Text("Update STube ${info.version}") },
            text = {
                Column {
                    when (state) {
                        is UpdateUiState.Available -> Text(
                            state.note ?: (
                                "Versi baru tersedia " +
                                    "(${formatMb(info.sizeBytes)}). " +
                                    "Unduh dan pasang sekarang?"
                                )
                        )
                        is UpdateUiState.Downloading -> {
                            val percent = if (state.totalBytes > 0) {
                                (state.downloadedBytes * 100 / state.totalBytes)
                                    .toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            Text(
                                "Mengunduh update... $percent% " +
                                    "(${formatMb(state.downloadedBytes)} dari " +
                                    "${formatMb(state.totalBytes)})" +
                                    if (state.bytesPerSec > 0) {
                                        " • " + formatSpeed(
                                            state.bytesPerSec
                                        )
                                    } else ""
                            )
                            Spacer(modifier = Modifier.height(Tokens.SpaceMd))
                            LinearProgressIndicator(
                                progress = {
                                    if (state.totalBytes > 0) {
                                        (state.downloadedBytes.toFloat() /
                                            state.totalBytes).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Tokens.ProgressHeight),
                                color = Tokens.Accent,
                                trackColor = Tokens.TrackInactive
                            )
                        }
                        is UpdateUiState.Verifying -> Text(
                            "Unduhan selesai. Memeriksa file update " +
                                "sebelum dipasang..."
                        )
                        is UpdateUiState.NeedPermission -> Text(
                            "Unduhan selesai dan file terverifikasi. " +
                                "Android butuh izin khusus agar STube boleh " +
                                "memasang update. Tap tombol di bawah, " +
                                "izinkan \"Install aplikasi tidak dikenal\" " +
                                "untuk STube, lalu kembali ke sini — " +
                                "pemasangan lanjut sendiri tanpa unduh ulang."
                        )
                        is UpdateUiState.Installing -> Text(
                            "Panel pemasang Android sudah dibuka. " +
                                "Selesaikan pemasangan di panel itu. " +
                                "Kalau panelnya tidak muncul atau kamu " +
                                "membatalkannya, tap \"Buka pemasang lagi\"."
                        )
                        is UpdateUiState.Failed -> Text(state.message)
                    }
                }
            },
            confirmButton = {
                when (state) {
                    is UpdateUiState.Available -> TextButton(
                        onClick = { holder.startUpdate(info) }
                    ) { Text("Update") }
                    is UpdateUiState.Downloading -> TextButton(
                        onClick = { updateJob?.cancel() }
                    ) { Text("Batal") }
                    is UpdateUiState.Verifying -> TextButton(
                        onClick = {},
                        enabled = false
                    ) { Text("Memeriksa...") }
                    is UpdateUiState.NeedPermission -> TextButton(
                        onClick = {
                            try {
                                Updater.openInstallSettings(context)
                            } catch (e: Exception) {
                                update = UpdateUiState.Failed(
                                    info,
                                    (e as? UpdateException)?.message
                                        ?: "Pengaturan izin gagal dibuka.",
                                    state.file
                                )
                            }
                        }
                    ) { Text("Buka pengaturan izin") }
                    is UpdateUiState.Installing -> TextButton(
                        onClick = { holder.tryInstall(info, state.file) }
                    ) { Text("Buka pemasang lagi") }
                    is UpdateUiState.Failed -> TextButton(
                        onClick = { holder.startUpdate(info, state.file) }
                    ) { Text("Coba lagi") }
                }
            },
            dismissButton = {
                when (state) {
                    is UpdateUiState.Available -> TextButton(
                        onClick = { update = null }
                    ) { Text("Nanti") }
                    is UpdateUiState.Downloading,
                    is UpdateUiState.Verifying -> Unit
                    is UpdateUiState.NeedPermission -> TextButton(
                        onClick = { update = null }
                    ) { Text("Nanti") }
                    is UpdateUiState.Installing,
                    is UpdateUiState.Failed -> TextButton(
                        onClick = { update = null }
                    ) { Text("Tutup") }
                }
            }
        )
    }
}

/**
 * Halaman pencarian sendiri (koreksi HP user 2026-12-23 17:02):
 * riwayat + saran tinggal di sini, Beranda bersih tanpa panel
 * melayang. Query kosong = riwayat lokal, mengetik = saran
 * extractor. Tap baris = cari; hasil tampil di daftar Beranda.
 */
