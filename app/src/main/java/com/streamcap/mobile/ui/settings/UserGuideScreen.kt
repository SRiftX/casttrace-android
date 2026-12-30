package com.streamcap.mobile.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserGuideScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("使用说明") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("第一次使用 CastTrace？按下面顺序完成设置。", style = MaterialTheme.typography.titleMedium)
                Text(
                    "自动录制需要同时满足全局开关和房间开关；后台持续检测只决定应用关闭后是否继续检查。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            item { GuideSectionTitle("快速开始") }
            itemsIndexed(quickStartSteps) { index, step ->
                GuideStep(number = index + 1, title = step.first, body = step.second)
            }
            item { GuideSectionTitle("自动录制怎么工作") }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("保存目录 → 添加直播间 → 确认平台和主播 → 开启房间开播自动录制 → 开启全局自动录制", fontWeight = FontWeight.Medium)
                        HorizontalDivider()
                        Text("后台持续检测开启：应用关闭后继续检查。关闭：只在打开应用时检查。", style = MaterialTheme.typography.bodyMedium)
                        Text("立即检查只刷新直播状态，不会直接开始录制。", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item { GuideSectionTitle("在浏览器里找主播") }
            item {
                Text("点加号 → 浏览器搜索，选择平台后输入主播名或平台网址。进入直播间后，底部会自动识别主播和开播状态。画质显示的是录制设置。点「添加提醒」可订阅开播通知，点「添加直播间」会按默认设置保存，之后可以继续浏览。")
            }
            item {
                Text("已保存的房间可点「查看直播间」进入详情，直播中可直接点「录制」。自动录制需另行开启。浏览器菜单可切换电脑或手机版，查看或清空最近识别的房间（最多 20 个）。")
            }
            item {
                Text("网页沿用内置网页登录会话，识别和录制使用设置里保存的平台凭据。部分平台需要在网页中搜索或完成验证。遇到空白页可切换网页模式、刷新或返回添加页粘贴链接。")
            }
            item { GuideSectionTitle("批量导入与录制配置模板") }
            item {
                Text("点加号 → 批量导入，每行粘贴一个链接或一段分享文字，最多 200 行。预览会标出重复房间。确认添加后，可点「仅重试失败项」重新预览。新房间使用默认录制设置，自动录制可在房间内单独开启。")
            }
            item {
                Text("在设置里保存录制配置模板。单个添加直播间时，左右滑动可选择更多模板。删除模板需要确认，已添加房间的配置会保留。")
            }
            item { GuideSectionTitle("后台运行与电池优化") }
            item {
                GuideStep(
                    number = 1,
                    title = "打开后台持续检测",
                    body = "设置 → 自动录制与开播监控 → 后台持续检测。开启后离开应用仍会检查开播状态。全局自动录制、房间监控和房间自动录制开关共同决定是否开始录制。",
                )
            }
            item {
                GuideStep(
                    number = 2,
                    title = "允许系统后台运行",
                    body = "在同一设置区域打开电池优化，选择不受限制。部分手机还需要允许应用自启动、关联启动和后台活动；设置 → 后台启动与自启动会尝试打开厂商对应页面。",
                )
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("电池豁免与后台持续检测是两个独立设置。", fontWeight = FontWeight.Medium)
                        Text("电池豁免减少系统暂停应用的机会，但不保证厂商系统一定允许后台任务。", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item { GuideSectionTitle("平台适配与日志导出") }
            item {
                Text(
                    "设置 → 平台适配默认显示完整平台目录，并标明解析状态和设备实测结果。需要登录时，点平台条目的设置登录态，在内置官网登录后点“登录完成，导入”，也可以手动粘贴 Cookie。保存后回到直播间检查是否可用。遇到检查或录制失败，可在设置 → 任务日志导出诊断报告。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item { GuideSectionTitle("自动更新") }
            item {
                Text(
                    "设置 → 应用更新 → 自动检查并更新。开启后每天进入应用时检查 GitHub Release。发现新版会下载并请求 Android 系统确认安装，系统不会允许应用静默安装。设置 → 关于 → 更新说明可以随时查看本版本变更。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item { GuideSectionTitle("遇到问题时") }
            itemsIndexed(troubleshooting) { _, item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(item.first, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.34f))
                        Text(item.second, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.66f))
                    }
                }
            }
            item { GuideSectionTitle("查看和导出视频") }
            item {
                Text("视频库多选时，全选只选择当前结果中已结束的录制。再次点击可取消全选。修改搜索或筛选后，移出结果的录制会自动取消选择。分享要求每场都有已保存的视频。")
            }
            item {
                Text(
                    "进入视频库后，使用查看视频播放已保存内容，查看详情检查文件和分段。操作菜单支持分享、选择片段导出、导出整场（全部分段）和复制路径。导出与分享都可选无弹幕原视频，或将已保存弹幕写入画面的带弹幕 MP4。带弹幕使用播放器中保存的弹幕样式，需要额外空间和编码时间；整场按分段保存。分享包含全部已保存分段，生成后选择外部接收应用；多选带弹幕要求每场都有已保存弹幕。处理中可点取消处理，原录制保留。播放器中的直播预览是在线预览，不等于已保存视频。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private val quickStartSteps = listOf(
    "选择保存目录" to "在设置中打开保存目录。默认是 Movies/StreamCap；选择自定义文件夹后授予读写权限。",
    "添加直播间" to "主页点加号，可选粘贴链接、浏览器搜索或批量导入。粘贴链接时，主播名称可留空，然后点击确认主播并添加。",
    "确认平台和主播" to "检查解析出的平台、主播名称和地址；不正确时返回修改后重新确认。",
    "开启房间监控" to "进入房间详情，确认任务启用并打开开播自动录制。添加页的同类选项叫定时监控开播。",
    "开启全局自动录制" to "在设置 → 自动录制与开播监控打开全局自动录制。关闭时只保留手动录制。",
    "选择后台检测" to "按需打开后台持续检测。开启后应用关闭仍检查；关闭后只在打开应用时检查。",
    "检查电池优化" to "在设置 → 自动录制与开播监控打开电池优化，按需允许不受限制；部分厂商还需要允许自启动和后台活动。",
)

private val troubleshooting = listOf(
    "没有自动录制" to "检查全局自动录制、房间开播自动录制、任务启用和暂停状态；再点立即检查并等待下一次检查。",
    "检查失败" to "检查直播地址、网络和平台状态；到设置 → 平台适配查看解析状态和最近设备实测；必要时重新添加直播间。",
    "登录态失效" to "在平台适配里打开管理登录态，重新网页登录并导入，或手动粘贴新的 Cookie。网页要求使用外部浏览器时，可用手动粘贴。出现请求过快时请稍后再试。",
    "空间不足" to "暂停并保存，清理视频或更换保存目录。导出也需要额外空间。",
    "保存失败" to "重新选择并授权保存目录，确认目录可写后重试；已有片段先到视频库检查。",
)

@Composable
private fun GuideSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun GuideStep(number: Int, title: String, body: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("$number", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
