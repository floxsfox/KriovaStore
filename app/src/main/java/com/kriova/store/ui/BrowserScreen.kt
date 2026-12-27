package com.kriova.store.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kriova.store.KriovaApp
import com.kriova.store.R
import com.kriova.store.core.ApkFile
import com.kriova.store.core.Bundles
import com.kriova.store.core.Release
import com.kriova.store.core.Rules
import com.kriova.store.core.SourceId
import com.kriova.store.core.StoreApp

/**
 * Browser sederhana untuk itch.io dan Uptodown. Pengguna mengunduh lewat halaman aslinya;
 * berkas Android yang diunduh ditangkap, dipindai, baru dipasang.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(url: String, app: StoreApp?, nav: Navigator) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var host by remember { mutableStateOf(Uri.parse(url).host.orEmpty()) }
    var loading by remember { mutableStateOf(true) }

    BackHandler { web?.takeIf { it.canGoBack() }?.goBack() ?: nav.back() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(R.drawable.ic_close, "Tutup", nav.back)
            Text(host, style = T.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconBtn(R.drawable.ic_refresh, "Muat ulang", { web?.reload() })
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = K.Violet, trackColor = K.Surface)
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    setBackgroundColor(0xFF050407.toInt())
                    webViewClient = object : WebViewClient() {
                        // hanya https; tautan intent:, market:, dan sejenisnya diabaikan
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.url.scheme != "https"

                        override fun onPageStarted(view: WebView, pageUrl: String, favicon: android.graphics.Bitmap?) {
                            loading = true
                            host = Uri.parse(pageUrl).host.orEmpty()
                        }

                        override fun onPageFinished(view: WebView, pageUrl: String) {
                            loading = false
                        }
                    }
                    setDownloadListener { link, userAgent, disposition, mime, length ->
                        val name = Bundles.safeName(URLUtil.guessFileName(link, disposition, mime))
                        val android = Rules.isInstallable(name) || name.endsWith(".zip", true) ||
                            mime == "application/vnd.android.package-archive"
                        if (!link.startsWith("https://") || !android) {
                            Toast.makeText(context, "Itu bukan berkas Android", Toast.LENGTH_SHORT).show()
                            return@setDownloadListener
                        }
                        val target = app ?: StoreApp(
                            key = "web:$host:$name",
                            source = if (host.endsWith("itch.io")) SourceId.ITCH else SourceId.WEB,
                            name = name.substringBeforeLast('.'),
                            isGame = host.endsWith("itch.io"),
                            pageUrl = this.url.orEmpty(),
                        )
                        KriovaApp.instance.catalog.remember(listOf(target))
                        val headers = mapOf(
                            "User-Agent" to userAgent,
                            "Cookie" to CookieManager.getInstance().getCookie(link).orEmpty(),
                        )
                        val file = ApkFile(name, link, size = length.coerceAtLeast(0L))
                        KriovaApp.instance.downloads.install(target, Release("", files = listOf(file)), file, headers)
                        Toast.makeText(context, "Mengunduh. Akan dipindai sebelum dipasang.", Toast.LENGTH_LONG).show()
                    }
                    loadUrl(url)
                    web = this
                }
            },
            onRelease = {
                web = null
                it.destroy()
            },
        )
    }
}
