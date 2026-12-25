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
