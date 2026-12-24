package com.streamcap.mobile.ui.settings

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.streamcap.mobile.platform.PlatformLoginSite
import com.streamcap.mobile.platform.resolver.DESKTOP_USER_AGENT
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun PlatformWebLoginDialog(
    name: String,
    site: PlatformLoginSite,
    error: String?,
    onDismiss: () -> Unit,
    onManual: () -> Unit,
    onImport: (Map<String, String>) -> Unit,
) {
    val context = LocalContext.current
    var loadedPage by remember { mutableStateOf<String?>(null) }
    var host by remember { mutableStateOf(site.home.host) }
    var loading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var pageError by remember { mutableStateOf<String?>(null) }
    val browser = remember(context, site) {
        runCatching {
            WebView(context).apply {
                configurePlatformLoginWebView(this)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame || site.allowsNavigation(request.url.toString())) return false
                        pageError = "此登录方式需要打开外部页面。可返回官网选择其他方式，或改用手动粘贴。"
                        return true
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                        loadedPage = null
                        if (!site.allowsNavigation(url)) {
                            view.stopLoading()
                            loading = false
                            pageError = "无法在此打开该页面，请重新打开官网。"
                            return
                        }
                        host = url.toHttpUrlOrNull()?.host ?: site.home.host
                        loading = true
                        pageError = null
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        if (view.url != url || !site.allowsNavigation(url)) return
                        loading = false
                        canGoBack = view.canGoBack()
                        if (pageError == null) loadedPage = url
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) showLoadError()
                    }

                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                        if (request.isForMainFrame) showLoadError()
                    }

                    private fun showLoadError() {
                        loadedPage = null
                        loading = false
                        pageError = "平台官网暂时打不开。可以重试，或改用手动粘贴。"
                    }
                }
                loadUrl(site.home.toString())
            }
        }.getOrNull()
    }
    DisposableEffect(browser) {
        onDispose {
            browser?.stopLoading()
            browser?.destroy()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("$name · 电脑网页登录", style = MaterialTheme.typography.titleMedium)
                        Text(host, style = MaterialTheme.typography.bodySmall)
                    }
                    if (canGoBack) TextButton(onClick = { browser?.goBack() }) { Text("上一页") }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                if (browser != null) {
                    if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    AndroidView(factory = { browser }, modifier = Modifier.fillMaxWidth().weight(1f))
                } else {
                    Text(
                        "此设备的系统 WebView 不可用，可以改用手动粘贴。",
                        modifier = Modifier.weight(1f).padding(16.dp),
                    )
                }
                val message = error ?: pageError
                if (message != null) {
                    Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp))
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pageError != null && browser != null) {
                        TextButton(onClick = { browser.loadUrl(site.home.toString()) }) { Text("重开官网") }
                    }
                    TextButton(onClick = onManual) { Text("手动粘贴") }
                    Button(
                        enabled = loadedPage?.let(site::allowsImport) == true,
                        onClick = {
                            if (browser?.url?.let(site::allowsImport) == true) {
                                val cookies = runCatching {
                                    site.captureCookies(CookieManager.getInstance()::getCookie)
                                }.getOrDefault(emptyMap())
                                if (site.hasImportableCookies(cookies)) onImport(cookies)
                                else pageError = "未检测到可导入的登录态。请先登录并回到平台页面，再点一次导入。"
                            }
                        },
                    ) { Text("登录完成，导入") }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
internal fun configurePlatformLoginWebView(webView: WebView, desktop: Boolean = true) {
    with(webView.settings) {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        mediaPlaybackRequiresUserGesture = true
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        userAgentString = if (desktop) DESKTOP_USER_AGENT else WebSettings.getDefaultUserAgent(webView.context)
        useWideViewPort = true
        loadWithOverviewMode = desktop
        builtInZoomControls = true
        displayZoomControls = false
    }
}
