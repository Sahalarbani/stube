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
    // Holder terpisah: root hanya menulis, tidak membaca
    // (OpeningOverlay.kt, bukti freeze 03:56 v0.18.3).
    val openingState = remember { OpeningState() }
    var openingJob by remember { mutableStateOf<Job?>(null) }
    var openingDeferred by remember {
        mutableStateOf<Deferred<ResolvedVideo>?>(null)
    }
    var openingGeneration by remember { mutableStateOf(0) }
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
    // Holder terpisah: root hanya menulis, tidak membaca
    // (bukti freeze overlay 02:18, lihat OpenErrorOverlay.kt).
    val openErrorState = remember { OpenErrorState() }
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
        // Jangan berebut CPU/jaringan dengan cold start+feed.
        delay(8_000)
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
    LaunchedEffect(playerState.url) {
        // Tunggu opening selesai tanpa membaca state-nya
        // di root: transisi service saat UI membuka video
        // tidak hilang, URL lama bukan transisi service.
        snapshotFlow { openingState.active }
            .first { !it }
        val url = playerState.url
        if (url.isBlank() ||
            playerState.mode == PlayerMode.NONE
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
    LaunchedEffect(playerState.mode, fullscreen) {
        if (playerState.mode != PlayerMode.EXPANDED) {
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
                playerState.mode == PlayerMode.EXPANDED,
            playerExpanded =
                playerState.mode == PlayerMode.EXPANDED,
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
                if (tab == AppTab.BERANDA && !searchOpen &&
                    channelTarget == null && playlistItem == null &&
                    playerState.mode != PlayerMode.EXPANDED) {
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
                if (tab == AppTab.RIWAYAT && !searchOpen &&
                    channelTarget == null && playlistItem == null &&
                    playerState.mode != PlayerMode.EXPANDED) {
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

    // Overlay error + fallback web: composable kecil
    // terpisah, state holder tidak dibaca root (freeze
    // overlay 02:18 v0.18.2, lihat OpenErrorOverlay.kt).
    OpeningOverlay(
        state = openingState,
        fullscreen = fullscreen,
        onCancel = { cancelOpening() }
    )
    OpenErrorOverlay(
        state = openErrorState,
        playerExpanded =
            playerState.mode == PlayerMode.EXPANDED,
        onRetry = { video, source, existing ->
            open(video, source, existing)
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
