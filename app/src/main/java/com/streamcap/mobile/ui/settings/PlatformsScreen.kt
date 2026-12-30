package com.streamcap.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.streamcap.mobile.platform.AndroidSupportStatus
import com.streamcap.mobile.platform.PlatformCatalog
import com.streamcap.mobile.platform.PlatformCatalogEntry
import com.streamcap.mobile.platform.PlatformLoginSites
import com.streamcap.mobile.ui.theme.LiveTeal
import com.streamcap.mobile.ui.theme.WarningAmber
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlatformsScreen(onBack: () -> Unit) {
    val viewModel: PlatformsViewModel = hiltViewModel()
    val entries = PlatformCatalog.entries
    val resolverIds = viewModel.resolverIds
    val evidenceEntries = PlatformCatalog.entriesWithEvidence
    val available = entries.count { it.status in setOf(AndroidSupportStatus.AVAILABLE, AndroidSupportStatus.FIRST_BATCH) }
    val needsReview = entries.count { it.resolverId in resolverIds && it.status == AndroidSupportStatus.NEEDS_REVIEW }
    val passedRecordingSamples = PlatformCatalog.entriesWithPassingRecordingSamples.size
    var showAllPlatforms by remember { mutableStateOf(true) }
    var credentialPlatform by remember { mutableStateOf<PlatformCatalogEntry?>(null) }
    var credentialRevision by remember { mutableIntStateOf(0) }
    val visibleEntries = remember(showAllPlatforms, entries, evidenceEntries) {
        if (showAllPlatforms) evidenceEntries + entries.filter { it.verification == null } else evidenceEntries
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("平台适配") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    "平台目录更新于 ${PlatformCatalog.LAST_UPDATED}。当前 $available 个解析器标记可用、$needsReview 个待复核；${evidenceEntries.size} 个平台有设备实测记录，其中 $passedRecordingSamples 个有录制通过样本。各条实测日期单独列出，弹幕能力单独核对。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showAllPlatforms,
                        onClick = { showAllPlatforms = false },
                        label = { Text("仅看实测 ${evidenceEntries.size}") },
                    )
                    FilterChip(
                        selected = showAllPlatforms,
                        onClick = { showAllPlatforms = true },
                        label = { Text("全部平台 ${entries.size}") },
                    )
                }
            }
            items(visibleEntries, key = { it.key }) { entry ->
                val hasCredential = remember(entry.key, credentialRevision) { viewModel.hasCredential(entry.key) }
                PlatformRow(viewModel, entry, entry.resolverId in resolverIds, hasCredential) { credentialPlatform = entry }
            }
        }
    }
    credentialPlatform?.let { entry ->
        PlatformCredentialDialog(
            viewModel, entry,
            onDismiss = { credentialPlatform = null },
            onChanged = { credentialRevision++; credentialPlatform = null },
        )
    }
}

@Composable
private fun PlatformRow(
    viewModel: PlatformsViewModel,
    entry: PlatformCatalogEntry,
    resolverAvailable: Boolean,
    hasCredential: Boolean,
    onOpenCredentials: () -> Unit,
) {
    val verification = entry.verification
    val color = when (entry.status) {
        AndroidSupportStatus.AVAILABLE, AndroidSupportStatus.FIRST_BATCH -> LiveTeal
        AndroidSupportStatus.NEEDS_REVIEW -> WarningAmber
        AndroidSupportStatus.PLANNED -> MaterialTheme.colorScheme.onSurfaceVariant
        AndroidSupportStatus.DISCONTINUED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val verificationColor = when {
        verification?.level?.hasPassingRecordingSample == true -> LiveTeal
        verification?.level == null -> MaterialTheme.colorScheme.onSurfaceVariant
        verification.level == com.streamcap.mobile.platform.PlatformEvidenceLevel.PREFLIGHT -> WarningAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    entry.domains.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val chat = viewModel.danmakuCapability(entry.key)
                Text(
                    if (chat.enabled) "文字弹幕：${chat.identityQuality}" else "文字弹幕：暂未接入",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (verification != null) {
                    Text(
                        "设备实测 ${verification.testedOn} · ${verification.level.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = verificationColor,
                    )
                    Text(
                        verification.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text("设备媒体实测：暂无记录", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (entry.status == AndroidSupportStatus.NEEDS_REVIEW && resolverAvailable) "已接入 · 待复核"
                    else entry.status.displayName(),
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                )
                if (PlatformLoginSites.forPlatform(entry.key) != null) {
                    TextButton(onClick = onOpenCredentials) {
                        Text(if (hasCredential) "管理登录态" else "设置登录态")
                    }
                }
            }
        }
    }
}

private fun AndroidSupportStatus.displayName(): String = when (this) {
    AndroidSupportStatus.AVAILABLE -> "解析可用"
    AndroidSupportStatus.FIRST_BATCH -> "首批适配"
    AndroidSupportStatus.PLANNED -> "计划接入"
    AndroidSupportStatus.NEEDS_REVIEW -> "待复核"
    AndroidSupportStatus.DISCONTINUED -> "已停服"
}
