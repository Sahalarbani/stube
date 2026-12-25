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


suspend fun watchedExcludedSets(): Pair<Set<String>, Set<String>> =
    withContext(Dispatchers.IO) {
        LocalDb.history(200).map { it.videoId }.toSet() to
            LocalDb.notInterested().map { it.videoId }.toSet()
    }





















// Kembali dari pengaturan izin install: bila izin sudah diberikan,
// unduhan yang sudah ada langsung lanjut ke installer tanpa
// mengunduh ulang.
}
