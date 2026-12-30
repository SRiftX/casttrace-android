package com.streamcap.mobile.ui.rooms

import android.graphics.Bitmap
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.streamcap.mobile.domain.model.LiveRoom
import com.streamcap.mobile.domain.model.LiveStatus
import com.streamcap.mobile.domain.model.TaskStatus
import com.streamcap.mobile.platform.PlatformCatalog
import com.streamcap.mobile.platform.PlatformLoginSite
import com.streamcap.mobile.platform.PlatformLoginSites
import com.streamcap.mobile.service.RecordingService
import com.streamcap.mobile.ui.common.activeRecordingStatuses
import com.streamcap.mobile.ui.common.rememberRecordingAction
import com.streamcap.mobile.ui.settings.configurePlatformLoginWebView
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private class BrowserPage(initial: HttpUrl) : WebViewClient() {
    var address by mutableStateOf(initial)
        private set
    var loading by mutableStateOf(true)
    var back by mutableStateOf(false)
    var forward by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var blocked by mutableStateOf(false)
    var rendererGone by mutableStateOf(false)
        private set
    var revision by mutableIntStateOf(0)
    val site get() = requireNotNull(RoomBrowserLinks.siteFor(address))

    private fun visit(view: WebView, url: String) {
        val next = url.toHttpUrlOrNull() ?: return
        if (RoomBrowserLinks.siteFor(next) == null) return
        address = next
        back = view.canGoBack()
        forward = view.canGoForward()
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        if (!request.isForMainFrame) return false
        val url = request.url.toString().toHttpUrlOrNull()
        if (url != null && RoomBrowserLinks.siteFor(url) != null) return false
        blocked = true
        return true
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        if (url.toHttpUrlOrNull()?.let(RoomBrowserLinks::siteFor) == null) {
            view.stopLoading()
            error = "仅支持已接入平台的 HTTPS 网页"
            loading = false
            return
        }
        visit(view, url)
        revision++
        error = null
        blocked = false
        loading = true
    }

    // Live sites also change rooms using pushState without starting a new document.
    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = visit(view, url)

    override fun onPageFinished(view: WebView, url: String) {
        if (view.url != url) return
        visit(view, url)
        loading = false
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, failure: WebResourceError) {
        if (request.isForMainFrame) {
            loading = false
            error = "网页加载失败，请检查网络后刷新"
        }
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
        if (request.isForMainFrame) {
            loading = false
            error = "平台返回 HTTP ${response.statusCode}，可刷新或返回首页"
        }
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        // The old WebView is no longer usable. Its AndroidView releases it on removal.
        rendererGone = true
        return true
    }
}

@Composable
internal fun RoomBrowserScreen(onBack: () -> Unit, onViewRoom: (Long) -> Unit, onSaved: () -> Unit) {
    val model: RoomBrowserViewModel = hiltViewModel()
    LaunchedEffect(model.addedRoom) { if (model.addedRoom) onSaved() }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var page by remember {
        val previous = model.lastPage?.toHttpUrlOrNull()?.takeIf { RoomBrowserLinks.siteFor(it) != null }
        mutableStateOf(BrowserPage(previous ?: requireNotNull(PlatformLoginSites.forPlatform("douyin")).home))
    }
    val browser = if (page.rendererGone) null else remember(context, page) {
        runCatching {
            WebView(context).apply {
                configurePlatformLoginWebView(this, model.desktop)
                webViewClient = page
                loadUrl(page.address.toString())
            }
        }.getOrNull()
    }
    DisposableEffect(model) {
        onDispose { model.lastPage = page.address.toString() }
    }
    BackHandler {
        if (browser?.canGoBack() == true) browser.goBack() else onBack()
    }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var showSites by remember { mutableStateOf(false) }
    var showRecent by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model.feedback, message, page.blocked) {
        val text = model.feedback ?: message ?: if (page.blocked) "此链接需要外部应用或其他网站" else return@LaunchedEffect
        snackbar.showSnackbar(text, duration = SnackbarDuration.Short)
        model.dismissFeedback()
        message = null
        page.blocked = false
    }

    fun navigate(url: HttpUrl) {
        if (RoomBrowserLinks.siteFor(url) == null) return
        focus.clearFocus()
        query = ""
        page.error = null
        if (browser == null) page = BrowserPage(url)
        else {
            if (page.loading) browser.stopLoading()
            browser.loadUrl(url.toString())
        }
    }
    fun search() {
        val target = RoomBrowserLinks.destination(page.site, query)
        if (target != null) navigate(target)
        else message = "请输入支持的平台网址，或使用网页内的搜索框"
    }
    val site = page.site
    val name = RoomBrowserLinks.shortcuts[site.platform] ?: PlatformCatalog.find(site.platform)?.name.orEmpty()
    Surface(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
            val wide = maxWidth >= 740.dp
            val compact = maxHeight < 480.dp
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回添加页") }
                    if (!compact || wide) {
                        Column(if (wide) Modifier.widthIn(max = 205.dp) else Modifier.weight(1f)) {
                            Text("查找直播间", style = MaterialTheme.typography.titleMedium)
                            Text(page.address.host, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (wide || compact) {
                        BrowserSearch(query, { query = it }, ::search, Modifier.weight(1f).padding(horizontal = 8.dp))
                    }
                    TextButton(onClick = { showSites = true }) {
                        Text(name, maxLines = 1, modifier = Modifier.widthIn(max = 100.dp), overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Outlined.ArrowDropDown, null)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "浏览器菜单") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(if (model.desktop) "切换到手机版" else "切换到电脑版") },
                                onClick = {
                                    menu = false
                                    model.desktop = !model.desktop
                                    if (browser != null) {
                                        // Changing the user agent mid-load can trigger an extra reload.
                                        browser.stopLoading()
                                        configurePlatformLoginWebView(browser, model.desktop)
                                        val target = if (model.desktop) RoomBrowserLinks.desktopAddress(page.address) else page.address
                                        if (target == page.address) browser.reload() else browser.loadUrl(target.toString())
                                    }
                                })
                            DropdownMenuItem(text = { Text("最近浏览") }, onClick = { menu = false; showRecent = true })
                        }
                    }
                }
                if (!wide && !compact) {
                    BrowserSearch(query, { query = it }, ::search, Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                }
                if (!compact && page.address.encodedPath == "/") {
                    val keys = RoomBrowserLinks.shortcuts.keys.toList() + "more"
                    keys.chunked(if (wide) 8 else 4).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                            row.forEach { key ->
                                TextButton(
                                    onClick = {
                                        val target = PlatformLoginSites.forPlatform(key)
                                        if (target == null) showSites = true else navigate(target.home)
                                    },
                                    contentPadding = PaddingValues(horizontal = 2.dp),
                                    modifier = Modifier.weight(1f),
                                ) { Text(RoomBrowserLinks.shortcuts[key] ?: "更多", maxLines = 1) }
                            }
                        }
                    }
                }
                if (browser == null) {
                    Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        Text(if (page.rendererGone) "网页进程已停止" else "系统 WebView 不可用，请返回粘贴链接")
                        TextButton(onClick = { page = BrowserPage(page.address) }) { Text("重新打开网页") }
                    }
                } else {
                    if (page.loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else HorizontalDivider()
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { browser },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        onRelease = { it.destroy() },
                    )
                    HorizontalDivider()
                    val controls: @Composable () -> Unit = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = if (wide) Modifier.wrapContentWidth() else Modifier.fillMaxWidth()) {
                            IconButton(enabled = page.back, onClick = { browser.goBack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "上一页") }
                            IconButton(enabled = page.forward, onClick = { browser.goForward() }) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "下一页") }
                            IconButton(onClick = { browser.reload() }) { Icon(Icons.Outlined.Refresh, "刷新网页") }
                            IconButton(onClick = { navigate(site.home) }) { Icon(Icons.Outlined.Home, "平台首页") }
                        }
                    }
                    if (!wide) controls()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (wide) controls()
                        Box(Modifier.weight(1f)) {
                            RoomDetection(page, browser, model, wide, onViewRoom)
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).padding(top = 52.dp))
        }
    }
    if (showSites) {
        BrowserSitePicker(onDismiss = { showSites = false }) { chosen ->
            showSites = false
            navigate(chosen.home)
        }
    }
    if (showRecent) {
        AlertDialog(
            onDismissRequest = { showRecent = false },
            title = { Text("最近浏览") },
            text = {
                if (model.recent.isEmpty()) Text("还没有浏览过的直播间")
                else LazyColumn {
                    items(model.recent, key = { it.address }) { item ->
                        ListItem(
                            headlineContent = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(item.address.substringAfter("://").substringBefore("/")) },
                            modifier = Modifier.clickable {
                                showRecent = false
                                item.address.toHttpUrlOrNull()?.let(::navigate)
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRecent = false }) { Text("关闭") } },
            dismissButton = { TextButton(onClick = { model.clearHistory() }, enabled = model.recent.isNotEmpty()) { Text("清空记录") } },
        )
    }
}

@Composable
private fun BrowserSearch(query: String, onChange: (String) -> Unit, onSearch: () -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = query, onValueChange = onChange, singleLine = true, modifier = modifier,
        placeholder = { Text("搜索主播名称或输入网址", maxLines = 1) },
        shape = MaterialTheme.shapes.large,
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = onSearch) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "搜索或打开") }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
    )
}

@Composable
private fun BrowserSitePicker(onDismiss: () -> Unit, onChoose: (PlatformLoginSite) -> Unit) {
    var filter by remember { mutableStateOf("") }
    val sites = PlatformLoginSites.sites.filter { site ->
        val entry = PlatformCatalog.find(site.platform)
        site.platform.contains(filter, true) || entry?.name?.contains(filter, true) == true ||
            entry?.aliases?.any { it.contains(filter, true) } == true
    }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("选择平台") },
        text = {
            Column {
                OutlinedTextField(filter, { filter = it }, label = { Text("搜索平台") }, singleLine = true)
                if (sites.isEmpty()) Text("没有匹配的平台", Modifier.padding(top = 12.dp))
                LazyColumn {
                    items(sites, key = { it.platform }) { site ->
                        ListItem(
                            headlineContent = { Text(PlatformCatalog.find(site.platform)?.name ?: site.platform) },
                            supportingContent = { Text(site.home.host) },
                            modifier = Modifier.clickable { onChoose(site) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun RoomDetection(
    page: BrowserPage,
    browser: WebView,
    model: RoomBrowserViewModel,
    wide: Boolean,
    onViewRoom: (Long) -> Unit,
) {
    val address = page.address
    var manual by remember(address, page.revision) { mutableStateOf(false) }
    var retry by remember(address) { mutableIntStateOf(0) }
    val candidate = RoomBrowserLinks.candidate(address, manual)
    val rooms by model.rooms.collectAsStateWithLifecycle(emptyList())
    val reminders by model.reminders.collectAsStateWithLifecycle(emptyList())
    val settings by model.settings.collectAsStateWithLifecycle(null)
    var checking by remember(candidate, page.revision, retry) { mutableStateOf(candidate != null) }
    var result by remember(candidate, page.revision, retry) { mutableStateOf<BrowserRoom?>(null) }
    LaunchedEffect(candidate, page.revision, retry) {
        if (candidate != null) {
            result = model.recognize(candidate)
            checking = false
        }
    }
    val detected = result
    val roomUrl = detected?.info?.normalizedUrl ?: candidate
    val existing = rooms.find { it.normalizedUrl.sameRoomAs(roomUrl) }
    val error = page.error
    when {
        checking -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("正在识别直播间…", Modifier.padding(start = 10.dp))
        }
        detected != null -> {
            val info = detected.info
            val reminder = reminders.find { it.normalizedUrl.sameRoomAs(info.normalizedUrl) }
            val summary: @Composable () -> Unit = {
                RoomSummary(detected, existing?.quality ?: settings?.defaultQuality)
            }
            Column(Modifier.fillMaxWidth()) {
                if (!wide) summary()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (wide) Box(Modifier.weight(1f)) { summary() }
                    val buttonWidth = if (wide) Modifier else Modifier.weight(1f)
                    OutlinedButton(
                        onClick = { if (browser.url?.toHttpUrlOrNull() == address) model.save(info, reminder = true) },
                        enabled = reminder == null && !model.saving,
                        modifier = buttonWidth, contentPadding = PaddingValues(horizontal = 12.dp),
                    ) { Text(when (reminder?.enabled) {
                        true -> "已在提醒中"
                        false -> "提醒已暂停"
                        null -> "添加提醒"
                    }) }
                    if (existing != null) {
                        Button(onClick = { onViewRoom(existing.id) }, modifier = buttonWidth,
                            contentPadding = PaddingValues(horizontal = 10.dp)) { Text("查看直播间") }
                        BrowserRecordingButton(existing, detected.status)
                    } else {
                        Button(onClick = { if (browser.url?.toHttpUrlOrNull() == address) model.save(info, reminder = false) },
                            enabled = !model.saving, modifier = buttonWidth) { Text("添加直播间") }
                    }
                }
            }
        }
        existing != null -> Button(onClick = { onViewRoom(existing.id) }) { Text("查看直播间") }
        candidate != null -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("未能识别房间，请确认地址或登录态", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { retry++ }) { Text("重新识别") }
        }
        error != null -> Text(error, color = MaterialTheme.colorScheme.error)
        else -> {
            val available = RoomBrowserLinks.candidate(address, manual = true) != null
            Button(enabled = available, onClick = { manual = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Add, null)
                Text(if (available) "添加当前直播间" else "进入直播间后自动识别")
            }
        }
    }
}

private fun String.sameRoomAs(address: String?): Boolean {
    if (address == null) return false
    if (this == address) return true
    // Older YY entries saved via pasted links can have a trailing slash.
    if (!address.startsWith("https://www.yy.com/")) return false
    return toHttpUrlOrNull()?.let { RoomBrowserLinks.candidate(it) } == address
}

@Composable
private fun RoomSummary(room: BrowserRoom, quality: String?) {
    val info = room.info
    val (label, color) = when (room.status) {
        LiveStatus.LIVE -> "直播中" to MaterialTheme.colorScheme.primary
        LiveStatus.OFFLINE -> "未开播" to MaterialTheme.colorScheme.onSurfaceVariant
        else -> "状态未知" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center) {
            Text(info.anchorName.take(1), color = MaterialTheme.colorScheme.onSecondaryContainer)
            if (info.coverUrl?.startsWith("https://") == true) {
                AsyncImage(model = info.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f)) {
            Text(info.anchorName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            val platform = PlatformCatalog.find(info.platform)?.name ?: info.platform
            Text(platform + (quality?.let { " · 录制 $it" } ?: ""), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
private fun BrowserRecordingButton(room: LiveRoom, status: LiveStatus) {
    val context = LocalContext.current
    val requestRecording = rememberRecordingAction()
    val active = room.taskStatus in activeRecordingStatuses
    if (status == LiveStatus.LIVE || active) {
        val label = when (room.taskStatus) {
            TaskStatus.STARTING -> "启动中"
            TaskStatus.RECORDING -> "录制中"
            TaskStatus.RECONNECTING -> "重连中"
            TaskStatus.FINALIZING -> "保存中"
            else -> "录制"
        }
        FilledTonalButton(
            enabled = room.enabled && !active && room.taskStatus != TaskStatus.CHECKING,
            contentPadding = PaddingValues(horizontal = 8.dp),
            onClick = { requestRecording { RecordingService.start(context, room.id, null) } },
        ) {
            Icon(Icons.Filled.FiberManualRecord, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
            Text(label)
        }
    }
}
