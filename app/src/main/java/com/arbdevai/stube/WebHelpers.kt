package com.arbdevai.stube

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog


const val WEB_TAB_SARAN = "https://m.youtube.com/"
const val WEB_TAB_PROFIL = "https://m.youtube.com/feed/you"
internal const val WEB_FEED_HOME = WEB_TAB_SARAN
internal const val WEB_FEED_TAG = "STubeWeb"
internal const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

internal val INTERNAL_SUFFIXES = listOf(
    "youtube.com",
    "youtu.be",
    "google.com",
    "google.co.id",
    "gstatic.com",
    "googleapis.com",
    "googleusercontent.com",
    "ytimg.com"
)

internal val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,20}$")

/** Ambil video ID dari URL watch/shorts/live/embed/youtu.be, null bila bukan. */
internal fun extractWatchVideoId(uri: Uri): String? {
    val host = uri.host?.lowercase() ?: return null
    val segments = uri.pathSegments ?: emptyList()
    val candidate: String? = when {
        host == "youtu.be" -> segments.firstOrNull()
        host == "youtube.com" || host.endsWith(".youtube.com") -> when {
            segments.firstOrNull() == "watch" -> uri.getQueryParameter("v")
            segments.firstOrNull() in listOf("shorts", "live", "embed", "v") ->
                segments.getOrNull(1)
            else -> null
        }
        else -> null
    }
    return candidate?.takeIf { VIDEO_ID_REGEX.matches(it) }
}

internal fun isInternalHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val h = host.lowercase()
    return INTERNAL_SUFFIXES.any { suffix -> h == suffix || h.endsWith(".$suffix") }
}

internal fun cleanUserAgent(raw: String?): String {
    if (raw.isNullOrBlank()) return DEFAULT_USER_AGENT
    return raw
        .replace("; wv", "")
        .replace("Version/4.0 ", "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/** Log hanya host+path; query bisa berisi token, tidak pernah dicatat. */
internal fun logPage(url: String?) {
    if (url == null) return
    val uri = Uri.parse(url)
    Log.i(WEB_FEED_TAG, "halaman ${uri.host}${uri.path ?: ""}")
}

/** Penjaga anti dobel: tap/cegatan sama tidak memicu resolve dua kali. */
internal class WatchGate {
    private var lastId: String? = null
    private var lastAtMs: Long = 0

    @Synchronized
    fun accept(videoId: String): Boolean {
        val now = System.currentTimeMillis()
        if (videoId == lastId && now - lastAtMs < 3_000) return false
        lastId = videoId
        lastAtMs = now
        return true
    }
}

/**
 * Jembatan JS -> native, permukaan seminimal mungkin: satu method,
 * hanya menerima video ID tervalidasi, tidak mengembalikan data apa
 * pun ke halaman. Dipakai script penangkap klik agar navigasi SPA
 * watch dicegat SEBELUM halaman berpindah (feed tetap di tempat).
 */
internal class WatchBridge(
    private val gate: WatchGate,
    private val emit: (String) -> Unit
) {
    @JavascriptInterface
    fun onWatch(videoId: String) {
        if (!VIDEO_ID_REGEX.matches(videoId)) return
        if (!gate.accept(videoId)) return
        Log.i(WEB_FEED_TAG, "cegat watch (klik) $videoId")
        Handler(Looper.getMainLooper()).post { emit(videoId) }
    }
}

/**
 * Sembunyikan chrome YouTube mobile yang dobel dengan UI STube:
 * navbar bawah web (ytm-pivot-bar-renderer: Beranda/Shorts/
 * Subscription/Anda) dan header atas web (ytm-mobile-topbar-renderer:
 * logo + ikon cari/akun). Selector dari struktur DOM m.youtube.com
 * yang terdokumentasi (inventaris renderer FilterTube: shell
 * ytm-app > ytm-mobile-topbar-renderer#header-bar +
 * ytm-pivot-bar-renderer). Konten TIDAK disentuh: kartu, shelf
 * Shorts, dan chip kategori web tetap tampil (chip native hanya ada
 * di Beranda, jadi tidak dobel; chip web digeser ke atas mengisi
 * ruang header yang hilang). Fail-safe: selector tidak ketemu =
 * halaman tampil apa adanya, feed/login tidak rusak. MutationObserver
 * menjaga style tetap ada melewati navigasi SPA yang me-render ulang
 * shell; suntikan diulang tiap halaman selesai / URL SPA berubah.
 * Risiko: YouTube mengganti nama renderer -> chrome web muncul lagi
 * (dobel) sampai selector diperbarui, tidak lebih buruk dari itu.
 */
internal const val CHROME_HIDE_SCRIPT = """
(function(){
  var css = 'ytm-pivot-bar-renderer{display:none!important}'
    + 'ytm-mobile-topbar-renderer{display:none!important}'
    + 'ytm-app{padding-top:0!important;padding-bottom:0!important}'
    + 'body[has-pivot-bar="true"] ytm-app{padding-bottom:0!important}'
    + 'ytm-feed-filter-chip-bar-renderer{top:0!important}';
  function apply(){
    var el = document.getElementById('stube-chrome-hide');
    if (!el) {
      el = document.createElement('style');
      el.id = 'stube-chrome-hide';
      (document.head || document.documentElement).appendChild(el);
    }
    if (el.textContent !== css) el.textContent = css;
  }
  apply();
  if (!window.__stubeChromeObserver) {
    window.__stubeChromeObserver = new MutationObserver(apply);
    window.__stubeChromeObserver.observe(
      document.documentElement, {childList: true, subtree: false});
    if (document.head) {
      window.__stubeChromeObserver.observe(
        document.head, {childList: true});
    }
  }
})();
"""

internal const val CLICK_HOOK_SCRIPT = """
(function(){
  if (window.__stubeHook) return;
  window.__stubeHook = true;
  document.addEventListener('click', function(e){
    var a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
    if (!a) return;
    var h = a.href || '';
    var m = h.match(/[?&]v=([A-Za-z0-9_-]{6,20})/)
      || h.match(/\/(?:shorts|live|embed)\/([A-Za-z0-9_-]{6,20})/)
      || h.match(/youtu\.be\/([A-Za-z0-9_-]{6,20})/);
    if (m) {
      e.preventDefault();
      e.stopPropagation();
      STubeBridge.onWatch(m[1]);
    }
  }, true);
})();
"""

