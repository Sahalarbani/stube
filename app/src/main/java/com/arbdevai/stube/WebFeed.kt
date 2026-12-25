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

/**
 * Lapisan feed hybrid WebView (Bagian 1, arsitektur dikunci user
 * 2026-12-23): WebView YouTube hanya untuk login / saran personal /
 * history. Memutar video SELALU player native; navigasi watch dicegat
 * di sini dan dilempar keluar lewat [onWatchVideo] sebagai video ID.
 *
 * File ini sengaja terpisah total dari player/extractor: kalau Google
 * suatu hari memblokir login WebView, lapisan ini yang diganti
 * (mis. token kode) tanpa menyentuh player.
 *
 * Cara login yang benar (pola terbukti SVIP Lite/Sclone): user-agent
 * dibersihkan dari penanda "; wv" yang ditolak Google sebagai
 * disallowed_useragent, cookie pihak ketiga diterima, popup
 * window.open/OAuth ditangani di dalam WebView, sesi persisten
 * (cookie di-flush). Login opsional; tanpa login feed umum tetap jalan.
 */
const val WEB_TAB_SARAN = "https://m.youtube.com/"
const val WEB_TAB_PROFIL = "https://m.youtube.com/feed/you"
private const val WEB_FEED_HOME = WEB_TAB_SARAN
private const val WEB_FEED_TAG = "STubeWeb"
private const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private val INTERNAL_SUFFIXES = listOf(
    "youtube.com",
    "youtu.be",
    "google.com",
    "google.co.id",
    "gstatic.com",
    "googleapis.com",
    "googleusercontent.com",
    "ytimg.com"
)

private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,20}$")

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

private fun isInternalHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val h = host.lowercase()
    return INTERNAL_SUFFIXES.any { suffix -> h == suffix || h.endsWith(".$suffix") }
}

private fun cleanUserAgent(raw: String?): String {
    if (raw.isNullOrBlank()) return DEFAULT_USER_AGENT
    return raw
        .replace("; wv", "")
        .replace("Version/4.0 ", "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/** Log hanya host+path; query bisa berisi token, tidak pernah dicatat. */
private fun logPage(url: String?) {
    if (url == null) return
    val uri = Uri.parse(url)
    Log.i(WEB_FEED_TAG, "halaman ${uri.host}${uri.path ?: ""}")
}

/** Penjaga anti dobel: tap/cegatan sama tidak memicu resolve dua kali. */
private class WatchGate {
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
private class WatchBridge(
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
private const val CHROME_HIDE_SCRIPT = """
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

private const val CLICK_HOOK_SCRIPT = """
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

@Composable
fun WebFeedScreen(
    targetUrl: String,
    visible: Boolean,
    reloadSignal: Int,
    paused: Boolean,
    backEnabled: Boolean,
    onWatchVideo: (String) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnWatch by rememberUpdatedState(onWatchVideo)
    val currentTargetUrl by rememberUpdatedState(targetUrl)
    // Tujuan tab yang sedang dipilih; dipakai mengembalikan halaman
    // ke tab-nya bila login me-redirect ke beranda web (kasus nyata
    // v0.4.1: login di Profil berhasil tapi mendarat di feed beranda).
    var restoredForTarget by remember { mutableStateOf<String?>(null) }
    val gate = remember { WatchGate() }
    var progress by remember { mutableStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var popup by remember { mutableStateOf<WebView?>(null) }

    fun emitWatch(videoId: String) {
        currentOnWatch(videoId)
    }

    fun closePopup() {
        popup?.let { view ->
            view.stopLoading()
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        popup = null
    }

    // Client dipakai WebView utama dan popup OAuth; cegatan watch sama.
    fun makeClient(isPopup: Boolean): WebViewClient = object : WebViewClient() {

        private fun interceptWatch(view: WebView, uri: Uri): Boolean {
            val videoId = extractWatchVideoId(uri) ?: return false
            if (gate.accept(videoId)) {
                Log.i(WEB_FEED_TAG, "cegat watch (navigasi) $videoId")
                emitWatch(videoId)
            }
            if (isPopup) closePopup()
            return true
        }

        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest
        ): Boolean = handleNavigation(view, request.url)

        @Deprecated("Deprecated in Java")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
            handleNavigation(view, Uri.parse(url))

        private fun handleNavigation(view: WebView, uri: Uri): Boolean {
            if (interceptWatch(view, uri)) return true
            val scheme = uri.scheme?.lowercase() ?: return true
            return when (scheme) {
                "http", "https" -> {
                    if (isInternalHost(uri.host)) {
                        false
                    } else {
                        // Tautan luar (mis. di deskripsi) ke browser,
                        // bukan menelan WebView feed.
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        } catch (e: Exception) {
                            Log.w(WEB_FEED_TAG, "tautan luar gagal dibuka")
                        }
                        true
                    }
                }
                // intent://, market://, skema aplikasi lain: blokir.
                // Feed tidak boleh melempar user keluar aplikasi.
                else -> true
            }
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            // Fallback SPA: navigasi watch yang lolos dari klik dan
            // shouldOverride (redirect JS) ketahuan di sini; hentikan
            // sebelum media web sempat bunyi, kembali ke feed.
            val uri = url?.let { Uri.parse(it) }
            val videoId = uri?.let { extractWatchVideoId(it) }
            if (videoId != null) {
                view.stopLoading()
                if (gate.accept(videoId)) {
                    Log.i(WEB_FEED_TAG, "cegat watch (pageStarted) $videoId")
                    emitWatch(videoId)
                }
                if (isPopup) {
                    closePopup()
                } else if (view.canGoBack()) {
                    view.goBack()
                } else {
                    view.loadUrl(WEB_FEED_HOME)
                }
                return
            }
            logPage(url)
            errorMessage = null
        }

        // Chrome web disembunyikan hanya di host YouTube; halaman
        // login Google tidak disentuh sama sekali.
        private fun injectChromeHide(view: WebView, url: String?) {
            val host = url?.let { Uri.parse(it).host } ?: return
            if (host == "youtube.com" || host.endsWith(".youtube.com")) {
                view.evaluateJavascript(CHROME_HIDE_SCRIPT, null)
            }
        }

        // Login Google me-redirect kembali ke beranda web, bukan ke
        // halaman tab yang dipilih. Bila tab aktif Profil tapi
        // halaman mendarat di "/", muat ulang tujuan tab SEKALI per
        // pemilihan tab (guard anti-loop bila rute tujuan memang
        // selalu redirect ke beranda). Chrome web yang bisa membawa
        // user ke beranda secara sengaja sudah disembunyikan, jadi
        // mendarat di "/" pada tab ini praktis selalu redirect.
        private fun restoreDesiredTab(view: WebView, url: String?) {
            if (isPopup) return
            val desired = currentTargetUrl
            val desiredPath = Uri.parse(desired).path?.trimEnd('/').orEmpty()
            if (desiredPath != "/feed/you") return
            val landedPath = url?.let { Uri.parse(it).path }
                ?.trimEnd('/').orEmpty()
            if (landedPath.isNotEmpty()) return
            if (restoredForTarget == desired) return
            restoredForTarget = desired
            Log.i(WEB_FEED_TAG, "mendarat beranda, kembali ke $desiredPath")
            view.loadUrl(desired)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            // SPA YouTube mobile berpindah halaman via pushState tanpa
            // load penuh; callback ini yang melihat URL barunya.
            val uri = url?.let { Uri.parse(it) } ?: return
            val videoId = extractWatchVideoId(uri)
            if (videoId == null) {
                injectChromeHide(view, url)
                restoreDesiredTab(view, url)
                return
            }
            view.stopLoading()
            if (gate.accept(videoId)) {
                Log.i(WEB_FEED_TAG, "cegat watch (history SPA) $videoId")
                emitWatch(videoId)
            }
            if (isPopup) {
                closePopup()
            } else if (view.canGoBack()) {
                view.goBack()
            } else {
                view.loadUrl(WEB_FEED_HOME)
            }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            // Sesi login harus selamat dari restart aplikasi.
            CookieManager.getInstance().flush()
            val host = url?.let { Uri.parse(it).host }
            if (host != null && (host == "youtube.com" || host.endsWith(".youtube.com"))) {
                view.evaluateJavascript(CLICK_HOOK_SCRIPT, null)
                injectChromeHide(view, url)
                restoreDesiredTab(view, url)
            }
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError
        ) {
            if (request.isForMainFrame) {
                Log.w(WEB_FEED_TAG, "gagal muat kode ${error.errorCode}")
                errorMessage = "Feed gagal dimuat. Periksa jaringan lalu coba lagi."
            }
        }

        override fun onReceivedSslError(
            view: WebView,
            handler: SslErrorHandler,
            error: android.net.http.SslError
        ) {
            // Sertifikat tidak valid selalu diblokir, tidak pernah dilanjutkan.
            handler.cancel()
            Log.w(WEB_FEED_TAG, "sertifikat tidak valid, halaman diblokir")
            errorMessage = "Sertifikat keamanan situs tidak valid, halaman diblokir."
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(view: WebView) {
        val settings = view.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        // Keamanan: tidak ada akses file/konten lokal, tidak ada mixed
        // content, media web tidak autoplay (watch selalu dicegat).
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.mediaPlaybackRequiresUserGesture = true
        settings.safeBrowsingEnabled = true
        settings.userAgentString = cleanUserAgent(settings.userAgentString)
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(view, true)
        view.addJavascriptInterface(WatchBridge(gate) { emitWatch(it) }, "STubeBridge")
    }

    val webView = remember {
        WebView(context).apply {
            configure(this)
            webViewClient = makeClient(isPopup = false)
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress
                }

                override fun onCreateWindow(
                    view: WebView,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message
                ): Boolean {
                    // Popup OAuth/login tetap di dalam aplikasi.
                    val popupView = WebView(view.context)
                    configure(popupView)
                    popupView.webViewClient = makeClient(isPopup = true)
                    popupView.webChromeClient = object : WebChromeClient() {
                        override fun onCloseWindow(window: WebView) = closePopup()
                    }
                    popup = popupView
                    val transport = resultMsg.obj as WebView.WebViewTransport
                    transport.webView = popupView
                    resultMsg.sendToTarget()
                    return true
                }

                override fun onCloseWindow(window: WebView) = closePopup()
            }
            loadUrl(targetUrl)
        }
    }

    // Satu WebView bersama untuk tab Saran/Profil: sesi login
    // sama persis (cookie yang sama) dan RAM hanya satu WebView.
    // Pindah tab web memuat halaman tab tujuan; posisi scroll tab
    // sebelumnya tidak dipertahankan.
    LaunchedEffect(targetUrl) {
        // Pemilihan tab baru memberi satu kesempatan pemulihan lagi.
        restoredForTarget = null
        val current = webView.url?.let { Uri.parse(it) }
        val target = Uri.parse(targetUrl)
        val currentPath = current?.path?.trimEnd('/').orEmpty()
        val targetPath = target.path?.trimEnd('/').orEmpty()
        if (current == null || currentPath != targetPath) {
            webView.loadUrl(targetUrl)
        }
    }

    // Tap tab yang sedang aktif: kembali ke atas + muat ulang halaman
    // tab itu (atau kembali ke halaman tab bila sedang masuk halaman
    // lain di dalam WebView, mis. halaman channel).
    LaunchedEffect(reloadSignal) {
        if (reloadSignal == 0) return@LaunchedEffect
        restoredForTarget = null
        val currentPath = webView.url?.let { Uri.parse(it).path }
            ?.trimEnd('/').orEmpty()
        val targetPath = Uri.parse(targetUrl).path?.trimEnd('/').orEmpty()
        webView.scrollTo(0, 0)
        if (currentPath == targetPath) webView.reload()
        else webView.loadUrl(targetUrl)
    }

    // Player expanded menutupi feed: WebView tidur, tidak makan CPU
    // dan tidak mungkin bunyi di belakang player native.
    LaunchedEffect(paused, visible) {
        if (paused || !visible) webView.onPause() else webView.onResume()
    }

    DisposableEffect(Unit) {
        onDispose {
            CookieManager.getInstance().flush()
            closePopup()
            webView.stopLoading()
            webView.removeJavascriptInterface("STubeBridge")
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    BackHandler(enabled = backEnabled) {
        when {
            popup != null -> closePopup()
            webView.canGoBack() -> webView.goBack()
            else -> onExit()
        }
    }

    Box(modifier = modifier.background(Tokens.BackgroundBrush)) {
        // Saat tab Beranda aktif WebView benar-benar GONE: tidak
        // digambar dan tidak bisa menerima sentuhan, jadi tap di
        // Beranda tidak mungkin bocor ke halaman web tersembunyi.
        // (v0.4.0 mencegah bocor dengan consume sentuhan di root
        // aplikasi — itu menelan semua sentuhan, jangan ulangi.)
        AndroidView(
            factory = { webView },
            update = { view ->
                view.visibility = if (visible) View.VISIBLE else View.GONE
            },
            modifier = Modifier.fillMaxSize()
        )
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(Tokens.ProgressHeight),
                color = Tokens.Accent,
                trackColor = Color.Transparent
            )
        }
        errorMessage?.let { message ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(Tokens.SpaceLg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    message,
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextBody
                )
                TextButton(onClick = {
                    errorMessage = null
                    webView.reload()
                }) {
                    Text("Coba lagi", color = Tokens.Accent)
                }
            }
        }
    }

    popup?.let { popupView ->
        Dialog(onDismissRequest = { closePopup() }) {
            Surface(
                shape = RoundedCornerShape(Tokens.RadiusCard),
                color = Tokens.GlassFillStrong
            ) {
                AndroidView(
                    factory = { popupView },
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.85f)
                )
            }
        }
    }
}

/**
 * Fallback resmi video UNPLAYABLE (mis. made-for-kids yang
 * ditolak client extractor, pola user 2026-12-26: semua
 * kartun gagal, lagu bisa). Putar lewat web YouTube di
 * dalam STube dengan sesi login yang sama; watch TIDAK
 * dicegat khusus layar ini. Bukan impersonasi client
 * Kids, bukan bypass umur: halaman web resmi yang
 * memutuskan bisa/tidak, termasuk bila akhirnya hanya
 * bisa di aplikasi YouTube/Kids.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebFallbackScreen(
    videoUrl: String,
    onClose: () -> Unit,
    onPageReady: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pageReadyFired = remember(videoUrl) {
        java.util.concurrent.atomic.AtomicBoolean(false)
    }
    val watchUrl = videoUrl.replace(
        "www.youtube.com", "m.youtube.com"
    )
    val webView = remember(videoUrl) {
        WebView(context).apply {
            val settings = settings
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode =
                WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.mediaPlaybackRequiresUserGesture = false
            settings.safeBrowsingEnabled = true
            settings.userAgentString =
                cleanUserAgent(settings.userAgentString)
            val cookies = CookieManager.getInstance()
            cookies.setAcceptCookie(true)
            cookies.setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val uri = request.url
                    val scheme = uri.scheme?.lowercase()
                    if (scheme != "http" && scheme != "https") {
                        return true
                    }
                    return if (isInternalHost(uri.host)) {
                        false
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, uri)
                            )
                        }
                        true
                    }
                }

                override fun onPageFinished(
                    view: WebView,
                    url: String?
                ) {
                    CookieManager.getInstance().flush()
                    if (pageReadyFired.compareAndSet(false, true)) {
                        onPageReady()
                    }
                    Log.i(
                        WEB_FEED_TAG,
                        "fallback web selesai host=" +
                            (url?.let { Uri.parse(it).host } ?: "?")
                    )
                }

                override fun onReceivedSslError(
                    view: WebView,
                    handler: SslErrorHandler,
                    error: android.net.http.SslError
                ) {
                    handler.cancel()
                }
            }
            webChromeClient = WebChromeClient()
            Log.i(WEB_FEED_TAG, "fallback web buka $watchUrl")
            loadUrl(watchUrl)
        }
    }
    DisposableEffect(videoUrl) {
        onDispose {
            CookieManager.getInstance().flush()
            webView.stopLoading()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }
    BackHandler {
        if (webView.canGoBack()) webView.goBack() else onClose()
    }
    AndroidView(
        factory = { webView },
        modifier = modifier
    )
}
