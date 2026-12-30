package com.streamcap.mobile

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.streamcap.mobile.app.MainActivity
import com.streamcap.mobile.data.database.RecordingSessionEntity
import com.streamcap.mobile.data.preferences.RecordingTemplate
import com.streamcap.mobile.domain.model.TaskStatus
import com.streamcap.mobile.ui.recordings.RecordingsScreen
import com.streamcap.mobile.ui.rooms.AddRoomScreen
import com.streamcap.mobile.ui.settings.SettingsScreen
import com.streamcap.mobile.ui.theme.StreamCapTheme
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class LibraryAndRoomActionsTest : HiltGraphTest() {
    @get:Rule(order = Int.MIN_VALUE)
    val permissions = mainActivityRuntimePermissionsRule()
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun awaitText(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun browserOffersPlatformAndViewOptionsAndKeepsPasteDraft() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent { StreamCapTheme { AddRoomScreen(null, {}, {}) } }
        }
        val draft = "https://www.huya.com/528300"
        compose.onNodeWithText("直播链接或分享文字").performTextReplacement(draft)
        compose.onNodeWithText("浏览器搜索").performClick()
        awaitText("查找直播间")
        compose.onNodeWithContentDescription("平台首页").assertIsDisplayed()
        compose.onNodeWithText("更多").performClick()
        compose.onNodeWithText("搜索平台").performTextReplacement("huya")
        compose.onNodeWithText("www.huya.com").performClick()
        awaitText("www.huya.com")
        compose.onNode(hasSetTextAction()).performTextReplacement("528300")
        compose.onNodeWithContentDescription("搜索或打开").assertIsDisplayed()
        compose.onNodeWithContentDescription("浏览器菜单").performClick()
        compose.onNodeWithText("切换到手机版").performClick()
        compose.onNodeWithContentDescription("浏览器菜单").performClick()
        compose.onNodeWithText("切换到电脑版").assertIsDisplayed()
        compose.onNodeWithText("最近浏览").performClick()
        compose.onNodeWithText("清空记录").assertExists()
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithContentDescription("返回添加页").performClick()
        compose.onNodeWithText("直播链接或分享文字").assertTextContains(draft)
    }

    @Test fun batchPreviewSkipsDuplicatesAndRetriesOnlyOriginalFailedLines() {
        val graph = compose.activity.application.testGraph
        val rooms = graph.database.liveRoomDao()
        val url = "https://example.invalid/qa-${System.nanoTime()}.m3u8"
        try {
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent { StreamCapTheme { AddRoomScreen(null, {}, {}) } }
            }
            compose.onNodeWithText("批量导入").performClick()
            val input = compose.onNodeWithText("直播间链接，一行一个")
            input.performTextReplacement((1..201).joinToString("\n"))
            compose.onNodeWithText("预览导入").performClick()
            awaitText("一次最多导入 200 行，请拆分后重试")
            input.performTextReplacement("分享 $url\n$url\n无效行")
            compose.onNodeWithText("预览导入").performClick()
            awaitText("确认添加 1 个直播间")
            compose.onNodeWithText("本次重复", substring = true).assertExists()
            compose.onNodeWithText("确认添加 1 个直播间").performClick()
            awaitText("已添加 1 · 跳过 1 · 失败 1")
            val room = runBlocking { requireNotNull(rooms.getByNormalizedUrl(url)) }
            assertFalse(room.autoRecord)
            assertEquals(runBlocking { graph.preferences.settings.first().defaultFormat }, room.outputFormat)
            compose.onNodeWithText("仅重试失败项").performScrollTo().performClick()
            awaitText("没有可添加的直播间")
            input.assertTextContains("无效行")
            input.performTextReplacement(url)
            compose.onNodeWithText("预览导入").performClick()
            awaitText("没有可添加的直播间")
            compose.onNodeWithText("已存在", substring = true).assertExists()
            compose.onNodeWithText("粘贴链接").performScrollTo().performClick()
            compose.onNodeWithText("直播链接或分享文字").assertIsDisplayed()
        } finally {
            runBlocking { rooms.getByNormalizedUrl(url)?.let { rooms.delete(it) } }
        }
    }

    @Test fun searchExcludesHiddenSelectionsFromDeletionAndSharing() {
        val sessions = compose.activity.application.testGraph.database.recordingSessionDao()
        val prefix = "QA-${System.nanoTime()}"
        val rows = mutableListOf<RecordingSessionEntity>()
        try {
            runBlocking {
                for (name in listOf("A", "B")) {
                    val row = RecordingSessionEntity(roomId = -1, roomName = prefix + name,
                        status = TaskStatus.COMPLETED, outputUri = "content://example.invalid/$prefix$name")
                    rows += row.copy(id = sessions.insert(row))
                }
            }
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent { StreamCapTheme { RecordingsScreen(PaddingValues(), {}) } }
            }
            val search = compose.onNodeWithText("搜索主播、标题、平台或日期")
            search.performTextReplacement(prefix)
            awaitText("2 场录制")
            compose.onNodeWithContentDescription("进入多选").performClick()
            compose.onNodeWithContentDescription("全选当前筛选结果").performClick()
            awaitText("已选 2 项")
            search.performTextReplacement(prefix + "A")
            awaitText("已选 1 项")
            compose.onNodeWithContentDescription("删除已选文件").performClick()
            compose.onNodeWithText("删除 1 场录制？").assertIsDisplayed()
            compose.onNodeWithText("取消").performClick()
            search.performTextReplacement(prefix)
            awaitText("已选 1 项")
            compose.onNodeWithContentDescription("全选当前筛选结果").performClick()
            compose.onNodeWithContentDescription("取消全选").performClick()
            compose.onNodeWithContentDescription("分享已选文件").assertIsNotEnabled()
            compose.onNodeWithContentDescription("删除已选文件").assertIsNotEnabled()
        } finally {
            runBlocking { rows.forEach { sessions.delete(it) } }
        }
    }

    @Test fun deletingATemplateRequiresConfirmation() {
        val preferences = compose.activity.application.testGraph.preferences
        val name = "QA-${System.nanoTime()}"
        val template = RecordingTemplate(name, "MP4", "原画", 60)
        org.junit.Assume.assumeTrue(runBlocking { preferences.templates.first().size < 12 })
        try {
            runBlocking { preferences.saveTemplate(template) }
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent {
                    StreamCapTheme {
                        SettingsScreen(PaddingValues(), {}, {}, {}, {}, {}, {}, {}, {}, {})
                    }
                }
            }
            val delete = hasContentDescription("删除模板 $name")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(delete)
            compose.onNode(delete).performScrollTo().performClick()
            compose.onNodeWithText("删除录制模板？").assertIsDisplayed()
            compose.onNodeWithText("取消").performClick()
            compose.onNode(delete).assertExists().performClick()
            compose.onNodeWithText("删除").performClick()
            compose.waitUntil(5_000) { compose.onAllNodes(delete).fetchSemanticsNodes().isEmpty() }
            assertFalse(runBlocking { template in preferences.templates.first() })
        } finally {
            runBlocking { preferences.deleteTemplate(name) }
        }
    }
}
