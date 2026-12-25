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


/** Ukuran byte asli jadi MB satu desimal untuk panel update. */
fun formatMb(bytes: Long): String =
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

internal val AppTabSaver: Saver<AppTab, String> = Saver(
    save = { it.name },
    restore = { name ->
        AppTab.entries.firstOrNull { it.name == name }
            ?: AppTab.BERANDA
    }
)

internal val ChannelTargetSaver: Saver<ChannelTarget?, Any> =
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

internal val PlaylistItemSaver: Saver<PlaylistItem?, Any> =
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

val Categories = listOf(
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

