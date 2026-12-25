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

/** Dialog Pengaturan + update: layer kecil membaca holder. */
@Composable
fun DialogLayer(
    holder: STubeHolder,
    pipActive: Boolean,
    playerLiveMode: Boolean
) {
    if (holder.settingsOpen && !pipActive) {
        AlertDialog(
            onDismissRequest = { holder.settingsOpen = false },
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
                            checked = holder.pipEnabled,
                            onCheckedChange = { enabled ->
                                holder.pipEnabled = enabled
                                holder.context.getSharedPreferences(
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
                                    holder.context, enabled
                                )
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        holder.settingsOpen = false
                        holder.checkUpdate(manual = true)
                    }
                ) {
                    Text("Cek holder.update", color = Tokens.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { holder.settingsOpen = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    holder.updateCheckStatus?.let { status ->
        AlertDialog(
            onDismissRequest = { holder.updateCheckStatus = null },
            title = { Text("Update STube") },
            text = { Text(status) },
            confirmButton = {
                if (holder.updateCheckFailed) {
                    TextButton(onClick = { holder.checkUpdate(manual = true) }) {
                        Text("Coba lagi")
                    }
                } else {
                    TextButton(onClick = { holder.updateCheckStatus = null }) {
                        Text("Tutup")
                    }
                }
            },
            dismissButton = {
                if (holder.updateCheckFailed) {
                    TextButton(onClick = { holder.updateCheckStatus = null }) {
                        Text("Tutup")
                    }
                }
            }
        )
    }

    holder.update?.let { state ->
        val info = state.info
        // Selama unduh/verifikasi panel tidak bisa ditutup tidak
        // sengaja (tap luar / tombol back); hanya Batal yang menghentikan.
        val busy = state is UpdateUiState.Downloading ||
            state is UpdateUiState.Verifying
        AlertDialog(
            onDismissRequest = { if (!busy) holder.update = null },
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
                                "Mengunduh holder.update... $percent% " +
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
                            "Unduhan selesai. Memeriksa file holder.update " +
                                "sebelum dipasang..."
                        )
                        is UpdateUiState.NeedPermission -> Text(
                            "Unduhan selesai dan file terverifikasi. " +
                                "Android butuh izin khusus agar STube boleh " +
                                "memasang holder.update. Tap tombol di bawah, " +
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
                        onClick = { holder.updateJob?.cancel() }
                    ) { Text("Batal") }
                    is UpdateUiState.Verifying -> TextButton(
                        onClick = {},
                        enabled = false
                    ) { Text("Memeriksa...") }
                    is UpdateUiState.NeedPermission -> TextButton(
                        onClick = {
                            try {
                                Updater.openInstallSettings(holder.context)
                            } catch (e: Exception) {
                                holder.update = UpdateUiState.Failed(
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
                        onClick = { holder.update = null }
                    ) { Text("Nanti") }
                    is UpdateUiState.Downloading,
                    is UpdateUiState.Verifying -> Unit
                    is UpdateUiState.NeedPermission -> TextButton(
                        onClick = { holder.update = null }
                    ) { Text("Nanti") }
                    is UpdateUiState.Installing,
                    is UpdateUiState.Failed -> TextButton(
                        onClick = { holder.update = null }
                    ) { Text("Tutup") }
                }
            }
        )
    }
}
