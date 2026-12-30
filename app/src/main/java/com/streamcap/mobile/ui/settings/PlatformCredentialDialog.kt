package com.streamcap.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.streamcap.mobile.platform.AndroidSupportStatus
import com.streamcap.mobile.platform.PlatformCatalogEntry
import com.streamcap.mobile.platform.PlatformLoginSites

private enum class CredentialPage { CHOOSE, WEB, MANUAL, CLEAR }

@Composable
internal fun PlatformCredentialDialog(
    viewModel: PlatformsViewModel,
    entry: PlatformCatalogEntry,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val site = PlatformLoginSites.forPlatform(entry.key) ?: return
    var page by remember { mutableStateOf(CredentialPage.CHOOSE) }
    var error by remember { mutableStateOf<String?>(null) }
    fun open(next: CredentialPage) {
        error = null
        page = next
    }
    fun save(action: () -> Unit) {
        runCatching(action).onSuccess { onChanged() }
            .onFailure { error = "无法保存登录态，请重试。已保存的登录态仍可使用。" }
    }
    val secureDialog = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)
    when (page) {
        CredentialPage.CHOOSE -> AlertDialog(
            onDismissRequest = onDismiss,
            properties = secureDialog,
            title = { Text("${entry.name}登录态") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        when {
                            viewModel.hasWebCredential(entry.key) -> "已导入网页登录态，可在直播间检查是否仍有效。"
                            viewModel.hasCredential(entry.key) -> "已保存手动输入的 Cookie。"
                            else -> "选择登录方式。CastTrace 会将导入的登录态加密保存在本机。"
                        },
                    )
                    if (entry.status == AndroidSupportStatus.PLANNED) {
                        Text("此平台录制仍待适配，导入登录态后仍需等待录制支持。")
                    }
                    Button(onClick = { open(CredentialPage.WEB) }, modifier = Modifier.fillMaxWidth()) {
                        Text("内置网页登录")
                    }
                    OutlinedButton(onClick = { open(CredentialPage.MANUAL) }, modifier = Modifier.fillMaxWidth()) {
                        Text("手动粘贴 Cookie")
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
            dismissButton = {
                if (viewModel.hasCredential(entry.key)) {
                    TextButton(onClick = { open(CredentialPage.CLEAR) }) { Text("清除登录态") }
                }
            },
        )
        CredentialPage.WEB -> PlatformWebLoginDialog(
            name = entry.name,
            site = site,
            error = error,
            onDismiss = { open(CredentialPage.CHOOSE) },
            onManual = { open(CredentialPage.MANUAL) },
            onImport = { cookies -> save { viewModel.saveWebCredential(entry.key, cookies) } },
        )
        CredentialPage.MANUAL -> {
            var cookie by remember { mutableStateOf(viewModel.credentialCookie(entry.key).orEmpty()) }
            AlertDialog(
                onDismissRequest = { open(CredentialPage.CHOOSE) },
                properties = secureDialog,
                title = { Text("${entry.name}登录 Cookie") },
                text = {
                    OutlinedTextField(
                        value = cookie,
                        onValueChange = { cookie = it; error = null },
                        label = { Text("Cookie") },
                        visualTransformation = PasswordVisualTransformation(),
                        isError = error != null,
                        supportingText = {
                            Text(error ?: "在浏览器登录平台后，从直播页请求标头复制 Cookie 的值。请仅在此处粘贴。")
                        },
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = cookie.isNotBlank(),
                        onClick = { save { viewModel.saveCredential(entry.key, cookie) } },
                    ) { Text("保存") }
                },
                dismissButton = { TextButton(onClick = { open(CredentialPage.CHOOSE) }) { Text("返回") } },
            )
        }
        CredentialPage.CLEAR -> AlertDialog(
            onDismissRequest = { open(CredentialPage.CHOOSE) },
            properties = secureDialog,
            title = { Text("清除${entry.name}登录态") },
            text = { Text("清除 CastTrace 保存的登录态。要退出网页账号，请在平台网页中退出。") },
            confirmButton = { TextButton(onClick = { save { viewModel.saveCredential(entry.key, "") } }) { Text("清除") } },
            dismissButton = { TextButton(onClick = { open(CredentialPage.CHOOSE) }) { Text("取消") } },
        )
    }
}
