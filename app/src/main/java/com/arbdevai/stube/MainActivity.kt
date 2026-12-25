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
private object SearchHistoryStore {
    private const val PREFS = "stube_search"
    private const val KEY = "history"
    private const val MAX = 20

    fun load(context: Context): List<String> {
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
        if (q.isBlank()) return load(context)
        val next = (listOf(q) + load(context).filter {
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

private data class Category(
    val label: String,
    val query: String?,
    val personal: Boolean = false
)

private enum class AppTab(val label: String, val iconRes: Int, val webUrl: String?) {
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
    val playerState by PlayerController.state.collectAsState()

    var query by remember { mutableStateOf("") }
    // Query yang benar-benar disubmit: refresh hasil pencarian
    // memakai ini, bukan teks yang sedang diketik ulang.
    var submittedQuery by remember { mutableStateOf("") }
    // Pencarian halaman sendiri (koreksi HP 17:02): riwayat/saran
    // tidak lagi panel melayang menimpa Beranda.
    var searchOpen by remember { mutableStateOf(false) }
    // Dialog Pengaturan dari ikon gear kecil di Profil (koreksi
    // HP 17:17: kartu teks besar Pengaturan ditolak user).
    var settingsOpen by remember { mutableStateOf(false) }
    // PiP toggle Pengaturan, DEFAULT NONAKTIF (user
    // 2026-12-25), persist. Mati = keluar aplikasi hanya
    // background audio, tidak pernah auto-PiP.
    var pipEnabled by remember {
        mutableStateOf(
            context.getSharedPreferences(
                "stube_player", Context.MODE_PRIVATE
            ).getBoolean("pip_enabled", false)
        )
    }
    val pipActive = (context as? MainActivity)
        ?.pipActive?.value ?: false
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchHistory by remember {
        mutableStateOf(SearchHistoryStore.load(context))
    }
    val focusManager = LocalFocusManager.current
    var videos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var historyRecords by remember {
        mutableStateOf<List<WatchRecord>>(emptyList())
    }
    var handledCompletedUrl by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var feedNotice by remember { mutableStateOf<String?>(null) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var loadGeneration by remember { mutableStateOf(0) }
    var loadingElapsedSec by remember { mutableStateOf(0L) }
    var opening by remember { mutableStateOf(false) }
    var openingJob by remember { mutableStateOf<Job?>(null) }
    var openingGeneration by remember { mutableStateOf(0) }
    var openingTitle by remember { mutableStateOf("") }
    // Klik impresi menunggu bukti pemutaran (sekelas
    // recordPlayStart sesudah STATE_READY): stream gagal/403
    // tidak tercatat sebagai klik yang berhasil diputar.
    var pendingImpressionUrl by remember {
        mutableStateOf<String?>(null)
    }
    // Antrean Berikutnya campuran v0.9.0: queue = [video sekarang]
    // + daftar tampil pendek bersih + reserve tersembunyi autoplay.
    // Ranker murni di QueueRanker.kt; di sini hanya adapter tipis:
    // kumpulkan kandidat (related/personal lokal/trending cache),
    // provisional tampil dulu, ekor diperbarui, 2 teratas beku.
    var queue by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var queueDisplayCount by remember { mutableStateOf(0) }
    var currentVideo by remember { mutableStateOf<VideoItem?>(null) }
    var playHistory by remember {
        mutableStateOf<List<VideoItem>>(emptyList())
    }
    var queueMode by remember {
        mutableStateOf(
            QueueMode.fromKey(
                context.getSharedPreferences(
                    "stube_player", Context.MODE_PRIVATE
                ).getString("queue_mode", null)
            )
        )
    }
    // Sinyal sesi di memori saja, tidak ditulis ke DB permanen.
    var sessionSignals by remember { mutableStateOf(SessionSignals()) }
    var recentCompleted by remember {
        mutableStateOf<List<VideoItem>>(emptyList())
    }
    var queueNotice by remember { mutableStateOf<String?>(null) }
    // Notice fallback related (pencarian benih) tetap tampil
    // walau antrean terisi: user harus tahu related gagal dan
    // bisa Coba lagi; applyQueueResult tidak menghapusnya.
    var queueNoticeSticky by remember { mutableStateOf(false) }
    var queueBuilding by remember { mutableStateOf(false) }
    var queueJob by remember { mutableStateOf<Job?>(null) }
    var queueGeneration by remember { mutableStateOf(0) }
    var queuePoolVersion by remember { mutableStateOf(0) }
    var queueFrozenTop by remember {
        mutableStateOf<List<VideoItem>>(emptyList())
    }
    var lastQueuePool by remember {
        mutableStateOf<List<QueueCandidate>>(emptyList())
    }
    var lastQueueProfile by remember {
        mutableStateOf<TasteProfile?>(null)
    }
    // Related video sekarang sudah tiba untuk antrean ini?
    // Selama belum, mode Nyambung provisional bergerbang keras:
    // kandidat asing ditahan, tidak disinkronkan ke service,
    // autoplay/next tidak memutar tebakan (vonis roxmax v0.9.4).
    var queueRelatedArrived by remember { mutableStateOf(false) }
    var autoplay by remember {
        mutableStateOf(
            context.getSharedPreferences("stube_player", Context.MODE_PRIVATE)
                .getBoolean("autoplay", true)
        )
    }
    var openError by remember { mutableStateOf<String?>(null) }
    // Video yang gagal dibuka + boleh coba lagi atau permanen.
    // Error buka video TIDAK memakai state error feed: daftar
    // video harus tetap tampil dan bisa dipilih (bukti freeze
    // semu HP 2026-12-25, error UNPLAYABLE mengganti feed).
    var failedOpenVideo by remember {
        mutableStateOf<VideoItem?>(null)
    }
    var failedOpenSource by remember {
        mutableStateOf(PlaySource.MANUAL)
    }
    var failedOpenExisting by remember {
        mutableStateOf<List<VideoItem>>(emptyList())
    }
    var failedOpenPermanent by remember { mutableStateOf(false) }
    var webFallbackVideo by remember {
        mutableStateOf<VideoItem?>(null)
    }
    var update by remember { mutableStateOf<UpdateUiState?>(null) }
    var updateJob by remember { mutableStateOf<Job?>(null) }
    // Status cek update manual: selalu terlihat, tidak senyap.
    var updateCheckStatus by remember { mutableStateOf<String?>(null) }
    var updateCheckFailed by remember { mutableStateOf(false) }
    var updateCheckJob by remember { mutableStateOf<Job?>(null) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    // Sheet komentar Rilis D: state di-hoist agar matriks
    // back (BackPolicy.playerSheetOpen) sungguhan terisi,
    // bukan sheet komponen yang menebak back sendiri.
    var commentsOpen by remember { mutableStateOf(false) }
    // Sheet kualitas di ExpandedPlayer: di-hoist agar
    // immersive fullscreen lepas (bar tampil) saat dialog
    // terbuka, bukan sheet melayang di atas layar tanpa bar.
    var playerSettingsOpen by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(Categories.first()) }
    // Sesi aplikasi ini: minat sesaat dipisah dari profil jangka
    // panjang. Sumber daftar/putar dicatat sebagai sinyal selera.
    val sessionId = remember { java.util.UUID.randomUUID().toString() }
    var listSource by remember { mutableStateOf(PlaySource.MANUAL) }
    var currentSource by remember { mutableStateOf(PlaySource.MANUAL) }
    var playStartedAt by remember { mutableStateOf(0L) }
    var tab by rememberSaveable(stateSaver = AppTabSaver) {
        mutableStateOf(AppTab.BERANDA)
    }
    var webOpened by remember { mutableStateOf(false) }
    var lastWebTab by remember { mutableStateOf(AppTab.SARAN) }
    var webReloadSignal by remember { mutableStateOf(0) }
    // Epoch daftar: pencarian/kategori baru = LazyListState
    // BARU mulai dari atas. State lama yang dipakai bersama
    // mempertahankan posisi scroll daftar sebelumnya, sehingga
    // hasil pencarian tampil di tengah/bawah dan user harus
    // scroll ke atas dulu baru melihat semuanya (bug HP
    // 2026-12-23 19:00). Refresh tidak mengganti epoch:
    // posisi user tidak direnggut.
    var homeListEpoch by remember { mutableStateOf(0) }
    val homeListState = remember(homeListEpoch) { LazyListState() }
    var feedRefreshing by remember { mutableStateOf(false) }
    // Keadaan varian refresh per kunci feed (Rilis B): pool
    // reserve + umur tampil + refreshCount. Dimuat malas dari
    // cache agar rotasi lanjut sesudah aplikasi dibuka lagi.
    val feedVariantStates = remember {
        mutableMapOf<String, FeedVariantState>()
    }
    // Reserve varian untuk append saat scroll mendekati bawah:
    // tampil awal 20, scroll lanjut menambah dari reserve
    // sampai pool habis (bukan regresi dari daftar puluhan).
    var feedReserve by remember {
        mutableStateOf<List<VideoItem>>(emptyList())
    }
    // Impresi dibatasi sekali per video per sesi aplikasi:
    // refresh berulang dalam semenit bukan sinyal "dilihat
    // lalu dilewati" dan tidak boleh meracuni penalti ignored.
    val impressionRecordedIds = remember { mutableSetOf<String>() }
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
    var channelTarget by rememberSaveable(
        stateSaver = ChannelTargetSaver
    ) {
        mutableStateOf<ChannelTarget?>(null)
    }
    var channelResolvedUrl by rememberSaveable {
        mutableStateOf<String?>(null)
    }
    var channelResolving by remember { mutableStateOf(false) }
    var channelJob by remember { mutableStateOf<Job?>(null) }
    var channelError by remember { mutableStateOf<String?>(null) }
    var playlistItem by rememberSaveable(
        stateSaver = PlaylistItemSaver
    ) {
        mutableStateOf<PlaylistItem?>(null)
    }
    // Channel dibuka dari detail playlist = lapisan DI ATAS
    // playlist; back mengembalikan ke playlist, bukan pulang.
    var channelAbovePlaylist by rememberSaveable {
        mutableStateOf(false)
    }
    // Antrean manual playlist: TIDAK di-rerank ranker,
    // autoplay lanjut urutan sampai habis lalu berhenti.
    var manualQueueTitle by remember {
        mutableStateOf<String?>(null)
    }
    var manualOrder by remember {
        mutableStateOf<List<VideoItem>>(emptyList())
    }
    var manualPlaylistDetail by remember {
        mutableStateOf<PlaylistDetail?>(null)
    }
    var manualJob by remember { mutableStateOf<Job?>(null) }
    var manualGeneration by remember { mutableStateOf(0) }
    var historyRefreshing by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val showNavbar = BackPolicy.navbarVisible(
        fullscreen = fullscreen,
        keyboardOpen = imeBottom != 0,
        searchOpen = searchOpen,
        playerExpanded =
            playerState.mode == PlayerMode.EXPANDED,
        channelOpen = channelTarget != null,
        playlistOpen = playlistItem != null
    )

    // Pemuatan daftar (hotfix v0.8.1/v0.8.2): cache tampil
    // SEGERA sambil refresh di belakang; tanpa cache skeleton
    // berindikator detik berjalan dengan batas longgar jaringan
    // lambat; hasil parsial langsung tampil; gagal total ->
    // cache berpenanda / error + Coba lagi. Skeleton tidak abadi,
    // tapi juga tidak menukar menunggu jadi error cepat.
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
            val ticker = launch {
                val startedAt = System.currentTimeMillis()
                while (true) {
                    delay(1_000)
                    if (generation == loadGeneration && loading) {
                        loadingElapsedSec =
                            (System.currentTimeMillis() - startedAt) / 1000
                    }
                }
            }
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
                ticker.cancel()
                throw e
            } catch (e: Exception) {
                null
            }
            ticker.cancel()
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
                        val variantResult = variantDisplay(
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
        val generation = ++openingGeneration
        openingTitle = video.title
        openError = null
        failedOpenVideo = null
        currentSource = source
        playStartedAt = System.currentTimeMillis()
        val previous = currentVideo
        if (pushHistory && previous != null &&
            previous.url != video.url
        ) {
            playHistory = (playHistory + previous).takeLast(20)
        }
        currentVideo = video
        if (manualOrderArg != null) {
            // Antrean playlist manual apa adanya.
            queue = manualOrderArg
            queueDisplayCount = (manualOrderArg.size - 1)
                .coerceAtLeast(0)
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
        opening = true
        // Resolve jalan SEKALI; related antrean diambil dari
        // StreamInfo yang sama (v0.9.9), bukan fetch kedua
        // yang berebut jaringan. Antrean dibangun paralel,
        // membuka video tidak menunggu ranking.
        val clickAtMs = System.currentTimeMillis()
        val resolvedDeferred = scope.async {
            ExtractorRepo.resolve(video.url)
        }
        if (manualOrderArg == null) {
            startQueueBuild(
                video, existing, clickAtMs, resolvedDeferred
            )
        }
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
                openError = null
                // Catat ke database lokal + ambil posisi resume.
                // IO singkat; gagal DB = resume 0, video tetap jalan.
                // Resume dibaca saja; pencatatan putaran
                // dilakukan PlaybackService sesudah STATE_READY
                // agar stream 403 tidak tercatat tontonan.
                // Tap user (termasuk Riwayat) = pilihan eksplisit,
                // resume posisi tersimpan; transisi autoplay/next
                // di service selalu mulai dari nol.
                pendingImpressionUrl = video.url
                val resumeMs = withContext(Dispatchers.IO) {
                    LocalDb.resumePositionMs(
                        resolved.url, resolved.isLive
                    )
                }
                PlayerController.play(
                    context, resolved, resumeMs, source, sessionId
                )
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
                currentVideo = if (previous != null &&
                    PlayerController.state.value.url ==
                    previous.url
                ) previous else null
                if (currentVideo == null) {
                    queue = emptyList()
                    queueDisplayCount = 0
                }
                failedOpenVideo = video
                failedOpenSource = source
                failedOpenExisting = existing
                failedOpenPermanent = false
                openError = "Jaringan lambat, video belum " +
                    "terbuka dalam 25 detik. Coba lagi atau " +
                    "pilih video lain."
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
                currentVideo = if (previous != null &&
                    PlayerController.state.value.url ==
                    previous.url
                ) {
                    previous
                } else {
                    null
                }
                if (currentVideo == null) {
                    queue = emptyList()
                    queueDisplayCount = 0
                }
                if (failure.permanent) {
                    // Buang dari daftar tampil agar user langsung
                    // pilih lain, bukan ketuk video mati lagi.
                    videos = videos.filter { it.url != video.url }
                    feedReserve = feedReserve.filter {
                        it.url != video.url
                    }
                }
                failedOpenVideo = video
                failedOpenSource = source
                failedOpenExisting = existing
                failedOpenPermanent = failure.permanent
                // Selalu openError (banner player expanded /
                // dialog di luar player), TIDAK PERNAH error
                // feed yang mengganti seluruh daftar.
                openError = failure.message
            } finally {
                if (generation == openingGeneration) {
                    opening = false
                    openingJob = null
                }
            }
        }
    }

    fun cancelOpening() {
        if (!opening) return
        openingGeneration++
        openingJob?.cancel()
        openingJob = null
        opening = false
        queueGeneration++
        queueJob?.cancel()
        queueJob = null
        queueBuilding = false
        // Musik/video lama tetap jalan apa adanya; currentVideo
        // kembali ke yang benar-benar diputar service.
        val playingUrl = PlayerController.state.value.url
        if (currentVideo?.url != playingUrl) {
            currentVideo = playHistory.lastOrNull {
                it.url == playingUrl
            }
            if (currentVideo == null) {
                queue = emptyList()
                queueDisplayCount = 0
            }
        }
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
        if (playerState.mode == PlayerMode.EXPANDED) {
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
        if (opening) return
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
        focusManager.clearFocus()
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
    val currentUpdate by rememberUpdatedState(update)
    DisposableEffect(context) {
        val activity = context as? ComponentActivity
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                val state = currentUpdate
                if (state is UpdateUiState.NeedPermission &&
                    Updater.canInstall(context)
                ) {
                    tryInstall(state.info, state.file)
                }
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    LaunchedEffect(tab) {
        if (tab == AppTab.RIWAYAT) refreshHistory()
    }

    LaunchedEffect(Unit) {
        load("personal") { onPartial ->
            PersonalFeedRepo.load(
                sessionId,
                refreshCount =
                    variantStateFor("personal").refreshCount,
                onPartial = onPartial
            )
        }
        refreshHistory()
    }

    // Cek update TIDAK menunggu Beranda: efek terpisah, paralel,
    // panel muncul walau Beranda error/lambat.
    LaunchedEffect(Unit) {
        checkUpdate(manual = false)
    }

    // Posisi player diperbarui berkala untuk slider dan miniplayer.
    LaunchedEffect(playerState.mode) {
        while (playerState.mode != PlayerMode.NONE) {
            PlayerController.refreshPosition()
            delay(500)
        }
    }

    // Catat perilaku menonton ke database lokal: tiap detik yang
    // benar-benar diputar dihitung, disimpan berkala (posisi +
    // delta detik) dan saat video berganti/ditutup. Ditinggal
    // < 15 detik = skip cepat (sinyal negatif selera).
    LaunchedEffect(playerState.url) {
        val url = playerState.url
        if (url.isBlank()) return@LaunchedEffect
        val playingItem = VideoItem(
            url = url,
            title = playerState.title,
            uploader = playerState.uploader,
            durationSec = playerState.durationMs / 1000,
            viewCount = playerState.viewCount,
            thumbnail = playerState.thumbnail,
            isLive = playerState.isLive,
            uploaderAvatar = playerState.uploaderAvatar,
            uploaderUrl = playerState.uploaderUrl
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
            refreshHistory()
        }
    }

    // Klik impresi dicatat hanya sesudah video terbukti
    // benar-benar diputar (isPlaying dari service), bukan saat
    // resolve/play diminta.
    LaunchedEffect(
        playerState.url, playerState.isPlaying, pendingImpressionUrl
    ) {
        val pending = pendingImpressionUrl ?: return@LaunchedEffect
        if (!playerState.isPlaying) return@LaunchedEffect
        val pendingId = videoIdOf(pending)
        if (pendingId == null ||
            pendingId != videoIdOf(playerState.url)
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
    LaunchedEffect(playerState.ended, playerState.url) {
        if (playerState.ended && playerState.url.isNotBlank() &&
            handledCompletedUrl != playerState.url
        ) {
            handledCompletedUrl = playerState.url
            val url = playerState.url
            withContext(Dispatchers.IO) { LocalDb.recordCompleted(url) }
            refreshHistory()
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
    LaunchedEffect(playerState.url, opening) {
        val url = playerState.url
        // opening = UI sedang membuka video pilihan user;
        // URL lama yang masih tampil bukan transisi service.
        if (url.isBlank() || playerState.mode == PlayerMode.NONE ||
            opening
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
                title = playerState.title,
                uploader = playerState.uploader,
                durationSec = playerState.durationMs / 1000,
                viewCount = playerState.viewCount,
                thumbnail = playerState.thumbnail,
                isLive = playerState.isLive,
                uploaderAvatar = playerState.uploaderAvatar,
                uploaderUrl = playerState.uploaderUrl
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
        startQueueBuild(adopted, remaining)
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
    LaunchedEffect(
        pipEnabled, playerState.mode, playerState.playWhenReady,
        playerState.isPlaying, playerState.ended,
        playerState.hasNext, playerState.videoWidth,
        playerState.videoHeight, playerState.url
    ) {
        (context as? MainActivity)?.refreshPipParams(
            eligible = PipPolicy.shouldAutoPip(
                pipEnabled = pipEnabled,
                playerExpanded =
                    playerState.mode == PlayerMode.EXPANDED,
                playWhenReady = playerState.playWhenReady,
                ended = playerState.ended,
                hasVideo = playerState.url.isNotBlank()
            ),
            playing = playerState.isPlaying,
            hasNext = playerState.hasNext,
            videoWidth = playerState.videoWidth,
            videoHeight = playerState.videoHeight
        )
    }
    val immersive = !pipActive && fullscreen &&
        playerState.mode == PlayerMode.EXPANDED &&
        !playerSettingsOpen && !commentsOpen &&
        !settingsOpen && update == null &&
        updateCheckStatus == null &&
        !(openError != null &&
            playerState.mode != PlayerMode.EXPANDED)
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
    LaunchedEffect(playerState.mode, fullscreen) {
        if (playerState.mode != PlayerMode.EXPANDED) {
            playerSettingsOpen = false
        }
    }

    val backAction = BackPolicy.decide(
        BackState(
            dialogOpen = settingsOpen || update != null ||
                updateCheckStatus != null ||
                (openError != null &&
                    playerState.mode != PlayerMode.EXPANDED),
            fullscreen = fullscreen,
            playerSheetOpen = commentsOpen &&
                playerState.mode == PlayerMode.EXPANDED,
            playerExpanded =
                playerState.mode == PlayerMode.EXPANDED,
            opening = opening,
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
            (backAction != BackAction.CLOSE_DIALOG_OR_SHEET ||
                (openError != null &&
                    playerState.mode !=
                    PlayerMode.EXPANDED)) &&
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
            BackAction.CLOSE_DIALOG_OR_SHEET -> {
                // Overlay error satu jendela: back menutupnya
                // di sini; dialog jendela terpisah tetap
                // menangani back-nya sendiri.
                openError = null
                failedOpenVideo = null
            }
            BackAction.EXIT_FULLSCREEN -> {
                fullscreen = false
                (context as? Activity)?.requestedOrientation =
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            BackAction.CLOSE_PLAYER_SHEET ->
                commentsOpen = false
            BackAction.CANCEL_OPENING -> cancelOpening()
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
                            loadCategory(item)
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
                        paused = playerState.mode == PlayerMode.EXPANDED,
                        backEnabled = tab.webUrl != null &&
                            !searchOpen &&
                            channelTarget == null &&
                            playlistItem == null &&
                            !channelResolving &&
                            channelError == null &&
                            settingsOpen.not() &&
                            update == null &&
                            updateCheckStatus == null &&
                            playerState.mode != PlayerMode.EXPANDED,
                        onWatchVideo = { openVideoId(it) },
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
                if (tab == AppTab.BERANDA && !searchOpen) {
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
                    onRefresh = { refreshFeed() },
                    modifier = Modifier.fillMaxSize()
                ) {
                when {
                    loading -> SkeletonList(loadingElapsedSec)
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
                                    refreshFeed()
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
                                recordImpressionsOncePerSession(fresh)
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
                                        loadCategory(category)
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
                                onClick = { openFromList(video) },
                                onChannelClick = {
                                    openChannelOf(video)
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
                if (tab == AppTab.RIWAYAT && !searchOpen) {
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
                            open(picked, PlaySource.HISTORY, rest)
                        },
                        onDelete = { record ->
                            scope.launch(Dispatchers.IO) {
                                LocalDb.deleteHistoryItem(record.videoId)
                                refreshHistory()
                            }
                        },
                        onClearAll = {
                            scope.launch(Dispatchers.IO) {
                                LocalDb.clearHistory()
                                refreshHistory()
                            }
                        },
                        onChannelClick = { record ->
                            openChannel(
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
                        onSearch = { submitSearch() },
                        onPick = { submitSearch(it) },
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
                if (opening) {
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
                            if (openingTitle.isBlank()) {
                                "Membuka video…"
                            } else {
                                "Membuka video…"
                            },
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextBody,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(Tokens.SpaceSm))
                        Text(
                            "Batal",
                            color = Tokens.Accent,
                            fontSize = Tokens.TextBody,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(
                                    RoundedCornerShape(
                                        Tokens.RadiusPill
                                    )
                                )
                                .clickable { cancelOpening() }
                                .padding(
                                    horizontal = Tokens.SpaceSm,
                                    vertical = Tokens.SpaceXs
                                )
                        )
                    }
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
                                open(video, PlaySource.MANUAL, rest)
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
                                playPlaylist(detail, order, index)
                            },
                            onChannelClick = { target ->
                                openChannel(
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

        if (playerState.mode == PlayerMode.EXPANDED) {
            ExpandedPlayer(
                state = playerState,
                fullscreen = fullscreen,
                // Hanya daftar tampil yang dilihat user; reserve
                // tersembunyi untuk autoplay.
                upNext = queue.drop(1).take(queueDisplayCount),
                queueMode = queueMode,
                onQueueModeChange = { changeQueueMode(it) },
                queueNotice = queueNotice,
                queueBuilding = queueBuilding,
                onRetryQueue = {
                    currentVideo?.let { video ->
                        startQueueBuild(video, queue.drop(1))
                    }
                },
                autoplay = autoplay,
                // Satu sumber kebenaran: antrean service lewat
                // session extras. Queue/playHistory UI bisa beda
                // dari antrean service, tidak dipakai di sini.
                hasNext = playerState.hasNext,
                hasPrevious = playerState.hasPrevious,
                manualQueueTitle = manualQueueTitle,
                onChannelClick = {
                    openChannel(
                        ChannelTarget(
                            name = playerState.uploader,
                            avatar = playerState.uploaderAvatar,
                            url = playerState.uploaderUrl
                                ?: currentVideo?.uploaderUrl,
                            sourceVideoUrl = playerState.url
                        )
                    )
                },
                onOpenNextChannel = { video ->
                    openChannelOf(video)
                },
                onOpenNext = { video ->
                    val detail = manualPlaylistDetail
                    val pos = queue.indexOfFirst { item ->
                        item.url == video.url
                    }
                    val manualPos = manualOrder.indexOfFirst {
                        item -> item.url == video.url
                    }
                    if (manualQueueTitle != null &&
                        detail != null && manualPos >= 0
                    ) {
                        playPlaylist(detail, manualOrder, manualPos)
                    } else {
                        open(
                            video, PlaySource.MANUAL,
                            queue.drop(1)
                                .filter { it.url != video.url }
                        )
                    }
                },
                onNext = { playNext() },
                onPrevious = { playPrevious() },
                openError = openError,
                onDismissOpenError = { openError = null },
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
                onMinimize = { PlayerController.setMode(PlayerMode.MINI) },
                onBackground = {
                    PlayerController.setMode(PlayerMode.MINI)
                    (context as? Activity)?.moveTaskToBack(true)
                }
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
                onExpand = { PlayerController.setMode(PlayerMode.EXPANDED) },
                onClose = { PlayerController.stop(context) }
            )
        }

        if (showNavbar) {
        BottomNavbar(
            selected = tab,
            onSelect = { picked ->
                if (picked == tab) {
                    when (picked) {
                        AppTab.BERANDA -> scope.launch {
                            homeListState.animateScrollToItem(0)
                        }
                        AppTab.RIWAYAT -> refreshHistory()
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

    // Error membuka video di luar player expanded: overlay
    // SATU jendela di atas daftar utuh, BUKAN AlertDialog.
    // Bukti HP 2026-12-26 01:55 v0.18.0: dialog tampil tapi
    // tombol Putar lewat web/Tutup tidak merespons, musik
    // miniplayer jalan, playWhenReady toggle berulang di log
    // (sentuhan sampai ke activity, bukan tombol dialog),
    // tanpa ANR; user force-stop 01:56:39. Overlay ini
    // memegang sentuhnya sendiri: scrim ketuk = tutup,
    // kartu menelan ketuk, tombol besar, back ditangani
    // BackHandler utama (CLOSE_DIALOG_OR_SHEET + openError).
    if (openError != null &&
        playerState.mode != PlayerMode.EXPANDED
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember {
                        MutableInteractionSource()
                    },
                    indication = null
                ) {
                    Log.i("STubeExtract", "overlay error tutup scrim")
                    openError = null
                    failedOpenVideo = null
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = Tokens.SpaceXl)
                    .clip(RoundedCornerShape(Tokens.RadiusCard))
                    .background(Tokens.GlassFillStrong)
                    .border(
                        Tokens.BorderWidth,
                        Tokens.GlassBorder,
                        RoundedCornerShape(Tokens.RadiusCard)
                    )
                    .clickable(
                        interactionSource = remember {
                            MutableInteractionSource()
                        },
                        indication = null
                    ) {}
                    .padding(Tokens.SpaceXl)
            ) {
                Text(
                    "Video tidak bisa diputar",
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextTitle,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(Tokens.SpaceMd))
                Text(
                    (openError ?: "") +
                        "\n\nBisa dicoba lewat web YouTube " +
                        "di dalam STube (sesi login sama). " +
                        "Sebagian video anak memang hanya " +
                        "diizinkan di web/aplikasi resmi.",
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextBody
                )
                Spacer(Modifier.height(Tokens.SpaceLg))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val retryVideo = failedOpenVideo
                    if (failedOpenPermanent || retryVideo == null) {
                        TextButton(onClick = {
                            Log.i(
                                "STubeExtract",
                                "overlay error tutup tombol"
                            )
                            openError = null
                            failedOpenVideo = null
                        }) {
                            Text("Tutup", color = Tokens.Accent)
                        }
                    } else {
                        TextButton(onClick = {
                            val retrySource = failedOpenSource
                            val retryExisting = failedOpenExisting
                            openError = null
                            failedOpenVideo = null
                            open(
                                retryVideo, retrySource,
                                retryExisting
                            )
                        }) {
                            Text(
                                "Coba lagi",
                                color = Tokens.Accent
                            )
                        }
                    }
                    val fallbackVideo = failedOpenVideo
                    if (fallbackVideo != null) {
                        TextButton(onClick = {
                            Log.i(
                                "STubeExtract",
                                "overlay error putar lewat web"
                            )
                            openError = null
                            failedOpenVideo = null
                            if (playerState.isPlaying) {
                                PlayerController
                                    .togglePlayPause()
                            }
                            webFallbackVideo = fallbackVideo
                        }) {
                            Text(
                                "Putar lewat web",
                                color = Tokens.Accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    webFallbackVideo?.let { fallback ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Tokens.Background)
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = Tokens.SpaceMd,
                            vertical = Tokens.SpaceSm
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Web YouTube",
                        color = Tokens.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    android.net.Uri.parse(
                                        fallback.url
                                    )
                                )
                            )
                        }
                    }) {
                        Text(
                            "Buka YouTube",
                            color = Tokens.Accent
                        )
                    }
                    TextButton(onClick = {
                        webFallbackVideo = null
                    }) {
                        Text("Tutup", color = Tokens.Accent)
                    }
                }
                WebFallbackScreen(
                    videoUrl = fallback.url,
                    onClose = { webFallbackVideo = null },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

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
                            checked = playerState.liveMode,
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
                        checkUpdate(manual = true)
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
                    TextButton(onClick = { checkUpdate(manual = true) }) {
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
                        onClick = { startUpdate(info) }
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
                        onClick = { tryInstall(info, state.file) }
                    ) { Text("Buka pemasang lagi") }
                    is UpdateUiState.Failed -> TextButton(
                        onClick = { startUpdate(info, state.file) }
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
@Composable
fun SearchPage(
    query: String,
    suggestions: List<String>,
    history: List<String>,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPick: (String) -> Unit,
    onClearQuery: () -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClose: () -> Unit
) {
    val showHistory = query.isBlank()
    val rows = if (showHistory) history else suggestions
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Tokens.BackgroundBrush)
            .padding(horizontal = Tokens.ScreenMargin)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = Tokens.SpaceSm)
        ) {
            TextButton(onClick = onClose) {
                Text(
                    "Kembali",
                    color = Tokens.Accent,
                    fontSize = Tokens.TextBody
                )
            }
            SearchPill(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                onClear = onClearQuery,
                modifier = Modifier.weight(1f),
                autoFocus = true
            )
        }
        if (showHistory && history.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    horizontal = Tokens.SpaceSm
                )
            ) {
                Text(
                    "Riwayat pencarian",
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextMeta,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                // Teks klik padat, bukan TextButton 48dp yang
                // boros ruang (koreksi HP 17:17).
                Text(
                    "Hapus semua",
                    color = Tokens.Accent,
                    fontSize = Tokens.TextMeta,
                    modifier = Modifier
                        .clickable { onClearHistory() }
                        .padding(
                            horizontal = Tokens.SpaceSm,
                            vertical = Tokens.SpaceXs
                        )
                )
            }
        }
        if (rows.isEmpty()) {
            Text(
                if (showHistory) {
                    "Belum ada riwayat pencarian. " +
                        "Ketik kata kunci untuk mencari."
                } else {
                    "Tidak ada saran. Tekan Cari untuk mencari."
                },
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextBody,
                modifier = Modifier.padding(Tokens.SpaceLg)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(rows) { item ->
                    // Baris dense (koreksi HP 17:17): padding
                    // kecil, tombol hapus bukan IconButton 48dp.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(item) }
                            .padding(
                                horizontal = Tokens.SpaceSm,
                                vertical = Tokens.SpaceSm
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(
                                if (showHistory) {
                                    R.drawable.ic_nav_history
                                } else {
                                    R.drawable.ic_nav_spark
                                }
                            ),
                            contentDescription = null,
                            tint = Tokens.TextSecondary,
                            modifier = Modifier
                                .size(Tokens.IconSizeSmall)
                        )
                        Spacer(Modifier.width(Tokens.SpaceSm))
                        Text(
                            item,
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextBody,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (showHistory) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription =
                                    "Hapus riwayat $item",
                                tint = Tokens.TextSecondary,
                                modifier = Modifier
                                    .clickable {
                                        onDeleteHistoryItem(item)
                                    }
                                    .padding(Tokens.SpaceXs)
                                    .size(Tokens.IconSizeSmall)
                            )
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(Tokens.BottomClearance))
                }
            }
        }
    }
}

@Composable
fun SearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
        }
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RadiusPill))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth,
                Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusPill)
            )
            .padding(start = Tokens.SpaceLg, end = Tokens.SpaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .padding(vertical = Tokens.SpaceMd),
            singleLine = true,
            textStyle = TextStyle(
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextBody
            ),
            cursorBrush = SolidColor(Tokens.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text(
                        "Cari video",
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextBody
                    )
                }
                inner()
            }
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = onClear) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Bersihkan pencarian",
                    tint = Tokens.TextSecondary,
                    modifier = Modifier.size(Tokens.IconSizeSmall)
                )
            }
        }
        IconButton(onClick = onSearch) {
            Icon(
                Icons.Filled.Search,
                contentDescription = "Cari",
                tint = Tokens.TextPrimary,
                modifier = Modifier.size(Tokens.IconSize)
            )
        }
    }
}

@Composable
fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.White else Tokens.TextPrimary,
        fontSize = Tokens.TextMeta,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(Tokens.RadiusPill))
            .background(if (selected) Tokens.Accent else Tokens.GlassFill)
            .border(
                Tokens.BorderWidth,
                if (selected) Tokens.Accent else Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusPill)
            )
            .clickable { onClick() }
            .padding(horizontal = Tokens.SpaceMd, vertical = Tokens.SpaceSm)
    )
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RadiusCard))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth,
                Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusCard)
            )
            .padding(Tokens.SpaceSm)
    ) {
        content()
    }
}

private fun WatchRecord.toVideoItem(): VideoItem = VideoItem(
    url = url,
    title = title,
    uploader = uploader,
    durationSec = durationSec,
    viewCount = 0,
    thumbnail = thumbnail,
    uploaderAvatar = uploaderAvatar,
    uploaderUrl = uploaderUrl
)

/**
 * Halaman tab Riwayat: riwayat lokal STube + lanjutkan menonton
 * (database lokal, bukan history akun YouTube; v0.7.1 permintaan
 * user, dipindah dari atas feed Beranda). Kartu vertikal dengan bar
 * progres posisi terakhir; tap = putar lagi lanjut dari posisi itu,
 * x = hapus satu, Hapus riwayat = semua + sinyal selera lokal.
 */
@Composable
fun HistoryPage(
    records: List<WatchRecord>,
    onOpen: (WatchRecord) -> Unit,
    onDelete: (WatchRecord) -> Unit,
    onClearAll: () -> Unit,
    onChannelClick: (WatchRecord) -> Unit = {}
) {
    if (records.isEmpty()) {
        // LazyColumn agar pull-to-refresh Riwayat bekerja
        // juga saat kosong.
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
        Column(
            modifier = Modifier
                .fillParentMaxSize()
                .padding(Tokens.SpaceLg),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Belum ada tontonan",
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextTitle,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(Tokens.SpaceSm))
            Text(
                "Video yang kamu putar di STube akan muncul di sini " +
                    "dan bisa dilanjutkan dari posisi terakhir.",
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextBody
            )
        }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Tokens.ScreenMargin,
            vertical = Tokens.SpaceXs
        ),
        verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
    ) {
        item(key = "riwayat-judul") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (records.any { it.resumable }) {
                        "Lanjutkan menonton"
                    } else {
                        "Riwayat lokal"
                    },
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextTitle,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClearAll) {
                    Text(
                        "Hapus riwayat",
                        color = Tokens.Accent,
                        fontSize = Tokens.TextMeta
                    )
                }
            }
        }
        items(records, key = { it.videoId }) { record ->
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(record) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(Tokens.RadiusThumb))
                        .background(Tokens.ThumbPlaceholder)
                ) {
                    Thumbnail(record.thumbnail, Modifier.fillMaxSize())
                    if (record.durationSec > 0) {
                        DurationBadge(
                            formatDuration(record.durationSec),
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(Tokens.SpaceSm)
                        )
                    }
                    if (record.progressFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(record.progressFraction)
                                .height(Tokens.ProgressHeight)
                                .background(Tokens.Accent)
                        )
                    }
                }
                Row(
                    modifier = Modifier.padding(
                        top = Tokens.SpaceMd,
                        start = Tokens.SpaceXs,
                        end = Tokens.SpaceXs,
                        bottom = Tokens.SpaceXs
                    ),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier.clickable {
                            onChannelClick(record)
                        }
                    ) {
                        ChannelAvatar(
                            record.uploader,
                            record.uploaderAvatar,
                            Tokens.AvatarSize
                        )
                    }
                    Spacer(Modifier.width(Tokens.SpaceMd))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            record.title,
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextBody,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(Tokens.SpaceXs))
                        Text(
                            record.uploader,
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextMeta,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                onChannelClick(record)
                            }
                        )
                    }
                    IconButton(onClick = { onDelete(record) }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Hapus dari riwayat",
                            tint = Tokens.TextSecondary,
                            modifier = Modifier.size(Tokens.IconSizeSmall)
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(Tokens.BottomClearance)) }
    }
}

@Composable
fun VideoCard(
    video: VideoItem,
    onClick: () -> Unit,
    onNotInterested: (() -> Unit)? = null,
    onChannelClick: (() -> Unit)? = null
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(Tokens.RadiusThumb))
                .background(Tokens.ThumbPlaceholder)
        ) {
            Thumbnail(video.thumbnail, Modifier.fillMaxSize())
            when {
                video.isLive -> LiveBadge(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(Tokens.SpaceSm)
                )
                video.durationSec > 0 -> DurationBadge(
                    formatDuration(video.durationSec),
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(Tokens.SpaceSm)
                )
            }
        }
        Row(
            modifier = Modifier.padding(
                top = Tokens.SpaceMd,
                start = Tokens.SpaceXs,
                end = Tokens.SpaceXs,
                bottom = Tokens.SpaceXs
            )
        ) {
            Box(
                modifier = if (onChannelClick != null) {
                    Modifier.clickable { onChannelClick() }
                } else {
                    Modifier
                }
            ) {
                ChannelAvatar(
                    video.uploader,
                    video.uploaderAvatar,
                    Tokens.AvatarSize
                )
            }
            Spacer(Modifier.width(Tokens.SpaceMd))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    video.title,
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextBody,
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
                            append(formatCount(video.viewCount))
                            append(" x ditonton")
                        }
                    },
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextMeta,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onChannelClick != null) {
                        Modifier.clickable { onChannelClick() }
                    } else {
                        Modifier
                    }
                )
                if (video.reason != null) {
                    Spacer(Modifier.height(Tokens.SpaceXs))
                    Text(
                        video.reason,
                        color = Tokens.Accent,
                        fontSize = Tokens.TextCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onNotInterested != null) {
                TextButton(onClick = onNotInterested) {
                    Text(
                        "Tidak tertarik",
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextCaption
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelAvatar(
    name: String,
    avatarUrl: String?,
    size: androidx.compose.ui.unit.Dp
) {
    val initial = name.trim().firstOrNull()?.uppercase() ?: "S"
    val color = Tokens.AvatarPalette[
        (name.hashCode() and Int.MAX_VALUE) % Tokens.AvatarPalette.size
    ]
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initial,
            color = Color.White,
            fontSize = Tokens.TextBody,
            fontWeight = FontWeight.Bold
        )
        // Avatar asli channel bila extractor memberikannya; inisial
        // berwarna tetap jadi fallback di belakangnya.
        if (avatarUrl != null) {
            Thumbnail(avatarUrl, Modifier.fillMaxSize())
        }
    }
}

@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Text(
        "LIVE",
        color = Color.White,
        fontSize = Tokens.TextBadge,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RadiusBadge))
            .background(Tokens.Accent)
            .padding(horizontal = Tokens.SpaceSm, vertical = Tokens.SpaceXs)
    )
}

@Composable
fun DurationBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        fontSize = Tokens.TextCaption,
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RadiusBadge))
            .background(Tokens.BadgeScrim)
            .padding(horizontal = Tokens.SpaceSm, vertical = Tokens.SpaceXs)
    )
}

@Composable
fun SkeletonList(elapsedSec: Long = 0) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Tokens.ScreenMargin,
            vertical = Tokens.SpaceXs
        ),
        verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
    ) {
        item {
            Text(
                if (elapsedSec >= 5) {
                    "Memuat… $elapsedSec detik — jaringan lambat, " +
                        "tetap dicoba."
                } else {
                    "Memuat… $elapsedSec detik"
                },
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextBody
            )
        }
        items(4) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(Tokens.RadiusThumb))
                        .background(Color.White.copy(alpha = 0.08f * alpha))
                )
                Spacer(Modifier.height(Tokens.SpaceMd))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(Tokens.SpaceLg)
                        .clip(RoundedCornerShape(Tokens.RadiusBadge))
                        .background(Color.White.copy(alpha = 0.10f * alpha))
                )
                Spacer(Modifier.height(Tokens.SpaceSm))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(Tokens.SpaceMd)
                        .clip(RoundedCornerShape(Tokens.RadiusBadge))
                        .background(Color.White.copy(alpha = 0.08f * alpha))
                )
            }
        }
    }
}

@Composable
fun Thumbnail(url: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(url) {
        mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            ImageCache.load(context, url)?.asImageBitmap()
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(modifier = modifier.background(Tokens.ThumbPlaceholder))
    }
}

@Composable
fun PlayerSurface(modifier: Modifier = Modifier) {
    // PlayerView menempel ke MediaController; ExoPlayer asli
    // dimiliki PlaybackService. Controller belum terhubung =
    // permukaan hitam sesaat, bukan player kedua buatan UI.
    val player by PlayerController.playerFlow.collectAsState()
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setBackgroundColor(android.graphics.Color.BLACK)
                this.player = player
            }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        },
        modifier = modifier
    )
}

@Composable
fun ActionPill(
    label: String,
    iconRes: Int? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(Tokens.RadiusPill))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth,
                Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusPill)
            )
            .clickable { onClick() }
            .padding(horizontal = Tokens.SpaceMd, vertical = Tokens.SpaceSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconRes != null) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = Tokens.TextPrimary,
                modifier = Modifier.size(Tokens.IconSizeSmall)
            )
            Spacer(Modifier.width(Tokens.SpaceSm))
        }
        Text(
            label,
            color = Tokens.TextPrimary,
            fontSize = Tokens.TextMeta,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Blok deskripsi Rilis C: meta tanggal+like, preview 2 baris,
 * ketuk expand/tutup, timestamp di teks penuh bisa ditekan
 * (seek). Link eksternal teks biasa tahap 1.
 */
@Composable
private fun DescriptionBlock(state: PlayerUiState) {
    val desc = state.description
    val relatif = DescriptionText.relativeUpload(
        state.uploadDateMs, System.currentTimeMillis()
    )
    if (desc.isNullOrBlank() && relatif == null &&
        state.likeCount < 0
    ) return
    var expanded by remember(state.url) { mutableStateOf(false) }
    var layout by remember(state.url) {
        mutableStateOf<TextLayoutResult?>(null)
    }
    Spacer(Modifier.height(Tokens.SpaceSm))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Tokens.RadiusThumb))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth, Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusThumb)
            )
            .padding(Tokens.SpaceMd)
    ) {
        val meta = listOfNotNull(
            relatif,
            if (state.likeCount >= 0) {
                "\u2665 " + formatCount(state.likeCount)
            } else null
        ).joinToString("  \u2022  ")
        if (meta.isNotEmpty()) {
            Text(
                meta,
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextMeta,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !desc.isNullOrBlank()) {
                        expanded = !expanded
                    }
            )
        }
        if (!desc.isNullOrBlank()) {
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(Tokens.SpaceXs))
            }
            val annotated = remember(desc, expanded, state.durationMs) {
                buildAnnotatedString {
                    append(desc)
                    if (expanded) {
                        DescriptionText.timestamps(desc, state.durationMs).forEach { ts ->
                            addStyle(
                                SpanStyle(color = Tokens.Accent),
                                ts.start, ts.end
                            )
                            addStringAnnotation(
                                "ts", ts.ms.toString(),
                                ts.start, ts.end
                            )
                        }
                    }
                }
            }
            Text(
                annotated,
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextMeta,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout = it },
                modifier = if (expanded) {
                    // Teks penuh HANYA timestamp; toggle lewat
                    // meta + baris Tutup eksplisit (roxmax:
                    // jangan bergantung urutan konsumsi tap).
                    Modifier.pointerInput(desc) {
                        detectTapGestures { pos ->
                            val l = layout ?: return@detectTapGestures
                            val offset = l.getOffsetForPosition(pos)
                            annotated.getStringAnnotations(
                                "ts", offset, offset
                            ).firstOrNull()?.item?.toLongOrNull()
                                ?.let { ts ->
                                    val max = state.durationMs
                                    PlayerController.seekTo(
                                        if (max > 0) {
                                            ts.coerceAtMost(max)
                                        } else ts
                                    )
                                }
                        }
                    }
                } else {
                    Modifier.clickable { expanded = true }
                }
            )
            Text(
                if (expanded) "Tutup" else "\u2026selengkapnya",
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextMeta,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(top = Tokens.SpaceXs)
            )
        }
    }
}

/**
 * Kartu preview komentar Rilis D (pilihan user: seperti
 * YouTube ori): header jumlah (hanya sesudah fetch, API
 * tidak memberi count gratis), komentar teratas 2 baris,
 * ketuk kartu = sheet semua komentar. Keadaan muat/gagal/
 * dinonaktifkan/kosong jujur, kartu tidak pernah mati diam.
 */
@Composable
private fun CommentsPreviewCard(
    data: CommentsData?,
    loading: Boolean,
    error: String?,
    onOpen: () -> Unit
) {
    Spacer(Modifier.height(Tokens.SpaceSm))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Tokens.RadiusThumb))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth, Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusThumb)
            )
            .clickable { onOpen() }
            .padding(Tokens.SpaceMd)
    ) {
        Text(
            buildString {
                append("Komentar")
                if (data != null && data.count > 0) {
                    append("  ")
                    append(formatCount(data.count.toLong()))
                }
            },
            color = Tokens.TextPrimary,
            fontSize = Tokens.TextMeta,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(Tokens.SpaceSm))
        val preview = CommentsMerge.preview(data)
        when {
            preview != null -> Row(
                verticalAlignment = Alignment.Top
            ) {
                ChannelAvatar(
                    preview.author, preview.avatar,
                    Tokens.AvatarSizeSmall
                )
                Spacer(Modifier.width(Tokens.SpaceSm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        preview.author,
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        preview.text,
                        color = Tokens.TextPrimary,
                        fontSize = Tokens.TextMeta,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            data?.disabled == true -> Text(
                "Komentar dinonaktifkan untuk video ini.",
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextMeta
            )
            error != null -> Text(
                "Komentar gagal dimuat. Ketuk untuk coba lagi.",
                color = Tokens.Error,
                fontSize = Tokens.TextMeta
            )
            data != null -> Text(
                "Belum ada komentar.",
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextMeta
            )
            else -> Text(
                if (loading) {
                    "Memuat komentar\u2026"
                } else {
                    "Ketuk untuk melihat komentar."
                },
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextMeta
            )
        }
    }
}

@Composable
private fun CommentRow(
    item: CommentItem,
    onSeek: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        ChannelAvatar(
            item.author, item.avatar, Tokens.AvatarSizeSmall
        )
        Spacer(Modifier.width(Tokens.SpaceSm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                buildString {
                    append(item.author)
                    item.textualDate?.let {
                        append("  \u2022  ")
                        append(it)
                    }
                    if (item.edited) append("  (diedit)")
                    if (item.pinned) append("  \u2022  disematkan")
                    if (item.channelOwner) {
                        append("  \u2022  pemilik channel")
                    }
                },
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.text.isNotBlank()) {
                Text(
                    item.text,
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextMeta
                )
            }
            val meta = buildString {
                if (item.likeCount > 0) {
                    append("\u2665 ")
                    append(formatCount(item.likeCount.toLong()))
                }
                if (item.heartedByUploader) {
                    if (isNotEmpty()) append("  \u2022  ")
                    append("disukai pembuat")
                }
                if (item.replyCount > 0) {
                    if (isNotEmpty()) append("  \u2022  ")
                    append(formatCount(item.replyCount.toLong()))
                    append(" balasan")
                }
            }
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextCaption
                )
            }
            if (item.streamPositionSec > 0) {
                Spacer(Modifier.height(Tokens.SpaceXs))
                Text(
                    "\u25b6 " + formatDuration(
                        item.streamPositionSec.toLong()
                    ),
                    color = Tokens.Accent,
                    fontSize = Tokens.TextCaption,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(
                            RoundedCornerShape(Tokens.RadiusPill)
                        )
                        .background(Tokens.GlassFill)
                        .clickable {
                            onSeek(item.streamPositionSec)
                        }
                        .padding(
                            horizontal = Tokens.SpaceSm,
                            vertical = Tokens.SpaceXs
                        )
                )
            }
        }
    }
}

/**
 * Sheet semua komentar: overlay sendiri (bukan
 * ModalBottomSheet) agar back mengikuti matriks BackPolicy
 * (CLOSE_PLAYER_SHEET) dan video tetap terlihat di atas
 * seperti YouTube ori. Scrim ketuk / geser header ke bawah
 * / tombol tutup / back = tutup. Pagination scroll dekat
 * bawah, satu request, dedup id, error baris Coba lagi.
 */
@Composable
private fun CommentsSheet(
    data: CommentsData?,
    loading: Boolean,
    error: String?,
    loadingMore: Boolean,
    moreError: Boolean,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onRetryMore: () -> Unit,
    onLoadMore: () -> Unit,
    onSeek: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
                ?.index ?: 0
            info.totalItemsCount > 0 &&
                last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(
        nearEnd, data?.items?.size, data?.nextPage,
        loadingMore, moreError
    ) {
        if (nearEnd) onLoadMore()
    }
    var dragDownPx by remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Tokens.ControlScrim)
                .clickable { onClose() }
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .graphicsLayer {
                    translationY = dragDownPx.coerceAtLeast(0f)
                }
                .clip(
                    RoundedCornerShape(
                        topStart = Tokens.RadiusCard,
                        topEnd = Tokens.RadiusCard
                    )
                )
                .background(Tokens.Surface)
                .border(
                    Tokens.BorderWidth, Tokens.GlassBorder,
                    RoundedCornerShape(
                        topStart = Tokens.RadiusCard,
                        topEnd = Tokens.RadiusCard
                    )
                )
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragDownPx > with(density) {
                                        Tokens.SwipeDownThreshold
                                            .toPx()
                                    }
                                ) {
                                    onClose()
                                }
                                dragDownPx = 0f
                            },
                            onDragCancel = { dragDownPx = 0f }
                        ) { change, dragAmount ->
                            if (dragAmount > 0 ||
                                dragDownPx > 0
                            ) {
                                change.consume()
                                dragDownPx = (dragDownPx +
                                    dragAmount).coerceAtLeast(0f)
                            }
                        }
                    }
                    .padding(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.SpaceMd
                    )
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(Tokens.SpaceXl)
                        .height(Tokens.SpaceXs)
                        .clip(
                            RoundedCornerShape(Tokens.RadiusPill)
                        )
                        .background(Tokens.TrackInactive)
                )
                Spacer(Modifier.height(Tokens.SpaceSm))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        buildString {
                            append("Komentar")
                            if (data != null && data.count > 0) {
                                append("  ")
                                append(
                                    formatCount(
                                        data.count.toLong()
                                    )
                                )
                            }
                        },
                        color = Tokens.TextPrimary,
                        fontSize = Tokens.TextBody,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(Tokens.OverlayButtonSize)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Tutup komentar",
                            tint = Tokens.TextPrimary,
                            modifier = Modifier
                                .size(Tokens.IconSize)
                        )
                    }
                }
            }
            when {
                data?.disabled == true -> Text(
                    "Komentar dinonaktifkan untuk video ini.",
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextMeta,
                    modifier = Modifier.padding(Tokens.SpaceLg)
                )
                data == null && error != null -> Column(
                    modifier = Modifier.padding(Tokens.SpaceLg)
                ) {
                    Text(
                        error,
                        color = Tokens.Error,
                        fontSize = Tokens.TextMeta
                    )
                    TextButton(onClick = onRetry) {
                        Text("Coba lagi", color = Tokens.Accent)
                    }
                }
                data == null -> Row(
                    modifier = Modifier.padding(Tokens.SpaceLg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(Tokens.IconSizeSmall),
                        color = Tokens.Accent,
                        strokeWidth = Tokens.SpaceXs
                    )
                    Spacer(Modifier.width(Tokens.SpaceSm))
                    Text(
                        "Memuat komentar\u2026",
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextMeta
                    )
                }
                data.items.isEmpty() -> Text(
                    "Belum ada komentar.",
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextMeta,
                    modifier = Modifier.padding(Tokens.SpaceLg)
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.SpaceSm
                    ),
                    verticalArrangement =
                        Arrangement.spacedBy(Tokens.SpaceMd)
                ) {
                    items(data.items, key = { it.id }) { item ->
                        CommentRow(item, onSeek)
                    }
                    if (loadingMore) {
                        item {
                            Text(
                                "Memuat komentar berikut\u2026",
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextMeta
                            )
                        }
                    }
                    if (moreError) {
                        item {
                            Row(
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Text(
                                    "Komentar berikut gagal " +
                                        "dimuat.",
                                    color = Tokens.Error,
                                    fontSize = Tokens.TextMeta,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRetryMore) {
                                    Text(
                                        "Coba lagi",
                                        color = Tokens.Accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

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
    openError: String?,
    onDismissOpenError: () -> Unit,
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
                                    onDismissOpenError()
                                    PlayerController.replay()
                                }) {
                                    Text("Putar lagi", color = Tokens.Accent)
                                }
                                TextButton(onClick = onDismissOpenError) {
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
fun MiniPlayer(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
    onExpand: () -> Unit,
    onClose: () -> Unit
) {
    var dragX by remember { mutableStateOf(0f) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Tokens.RadiusMini))
            .background(Tokens.GlassFillStrong)
            .border(
                Tokens.BorderWidth,
                Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusMini)
            )
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        if (kotlin.math.abs(dragX) > 180f) onClose()
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f }
                ) { change, dragAmount ->
                    change.consume()
                    dragX += dragAmount.x
                }
            }
            .clickable { onExpand() }
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Tokens.MiniHeight)
                    .padding(Tokens.SpaceSm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(Tokens.MiniThumbWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(Tokens.RadiusThumb))
                        .background(Color.Black)
                ) {
                    PlayerSurface(Modifier.fillMaxSize())
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = Tokens.SpaceMd)
                ) {
                    Text(
                        state.title,
                        color = Tokens.TextPrimary,
                        fontSize = Tokens.TextMeta,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(Tokens.SpaceXs))
                    Text(
                        if (state.isLive) "LIVE  •  ${state.uploader}"
                        else state.uploader,
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { PlayerController.togglePlayPause() }) {
                    if (state.isPlaying) {
                        Icon(
                            painterResource(R.drawable.ic_pause),
                            contentDescription = "Jeda",
                            tint = Color.White,
                            modifier = Modifier.size(Tokens.IconSize)
                        )
                    } else {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(Tokens.IconSize)
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Tutup miniplayer",
                        tint = Color.White,
                        modifier = Modifier.size(Tokens.IconSize)
                    )
                }
            }
            // Progress tipis di dasar pill; live tanpa progress palsu.
            val miniPositionMs by PlayerController.positionMs
                .collectAsState()
            if (!state.isLive && state.durationMs > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Tokens.ProgressHeight)
                        .background(Tokens.TrackInactive)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                (miniPositionMs.toFloat() /
                                    state.durationMs.toFloat())
                                    .coerceIn(0f, 1f)
                            )
                            .height(Tokens.ProgressHeight)
                            .background(Tokens.Accent)
                    )
                }
            }
        }
    }
}

fun formatDuration(totalSec: Long): String {
    if (totalSec <= 0) return "0:00"
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%d:%02d".format(m, s)
    }
}

fun formatCount(count: Long): String = when {
    count >= 1_000_000 -> "%.1f jt".format(count / 1_000_000.0)
    count >= 1_000 -> "%.1f rb".format(count / 1_000.0)
    else -> count.toString()
}

/**
 * Navbar bawah pill glass melayang (mockup B pilihan user 2026-12-23):
 * Beranda / Saran / Riwayat / Profil. Fake glass translucent + border,
 * tab aktif aksen merah solid. Miniplayer melayang di atasnya.
 */
@Composable
private fun BottomNavbar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Tokens.NavHeight)
            .clip(RoundedCornerShape(Tokens.RadiusPill))
            .background(Tokens.GlassFillStrong)
            .border(
                Tokens.BorderWidth,
                Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusPill)
            )
            .padding(horizontal = Tokens.SpaceSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppTab.entries.forEach { item ->
            val active = item == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(Tokens.RadiusPill))
                    .background(
                        if (active) {
                            Tokens.Accent.copy(alpha = 0.16f)
                        } else {
                            Color.Transparent
                        }
                    )
                    .clickable { onSelect(item) }
                    .padding(vertical = Tokens.SpaceSm),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    painter = painterResource(item.iconRes),
                    contentDescription = item.label,
                    tint = if (active) Tokens.Accent else Tokens.TextSecondary,
                    modifier = Modifier.size(Tokens.NavIconSize)
                )
                Text(
                    item.label,
                    fontSize = Tokens.TextCaption,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) Tokens.TextPrimary else Tokens.TextSecondary
                )
            }
        }
    }
}
