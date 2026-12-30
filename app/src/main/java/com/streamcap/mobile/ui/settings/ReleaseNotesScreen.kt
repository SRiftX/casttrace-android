package com.streamcap.mobile.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.streamcap.mobile.BuildConfig

internal object ReleaseNotes {
    const val VERSION = "0.2.24"
    const val DATE = "2026-12-10"
    val changes = listOf(
        "添加直播间页面新增粘贴链接、浏览器搜索和批量导入三种方式。",
        "内置浏览器支持多个直播平台，进入直播间后自动识别主播、平台和直播状态。",
        "支持添加直播间、添加开播提醒、查看已有房间和直接开始录制。",
        "支持电脑网页与手机版网页切换、最近浏览记录和连续添加多个主播。",
        "浏览器网页登录会话可以复用。",
        "录制按钮增加红色录制图标和文字状态。",
        "批量导入支持去重、进度显示和失败项重试。",
        "视频库多选操作会跟随当前筛选结果，录制模板删除增加确认提示。",
        "更新新手引导、使用说明和平台验证记录。",
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleaseNotesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("更新说明") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        ReleaseNotesContent(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 28.dp),
        )
    }
}

@Composable
internal fun ReleaseNotesDialog(
    onOpenDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("CastTrace ${BuildConfig.VERSION_NAME} 已更新") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReleaseNotes.changes.take(3).forEach { change ->
                    Text("• $change", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenDetails) { Text("查看完整说明") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        },
    )
}

@Composable
private fun ReleaseNotesContent(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("CastTrace ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.headlineSmall)
            Text(
                "更新日期 ${ReleaseNotes.DATE}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(ReleaseNotes.changes) { change ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(change, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
