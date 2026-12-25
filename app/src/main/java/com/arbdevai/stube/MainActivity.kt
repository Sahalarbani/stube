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
