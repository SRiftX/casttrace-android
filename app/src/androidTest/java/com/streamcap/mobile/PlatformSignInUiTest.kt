package com.streamcap.mobile

import androidx.activity.compose.setContent
import android.webkit.WebView
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.test.platform.app.InstrumentationRegistry
import com.streamcap.mobile.app.MainActivity
import com.streamcap.mobile.data.security.CredentialStore
import com.streamcap.mobile.platform.PlatformCatalog
import com.streamcap.mobile.ui.settings.PlatformCredentialDialog
import com.streamcap.mobile.ui.settings.PlatformsViewModel
import com.streamcap.mobile.ui.settings.configurePlatformLoginWebView
import com.streamcap.mobile.ui.theme.StreamCapTheme
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class PlatformSignInUiTest : HiltGraphTest() {
    @get:Rule(order = Int.MIN_VALUE)
    val permissions = mainActivityRuntimePermissionsRule()

    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun webLoginOpensAndCanReturnToManualEntryOnAPreviouslyAnonymousPlatform() {
        val entry = checkNotNull(PlatformCatalog.find("huya"))
        val store = CredentialStore(InstrumentationRegistry.getInstrumentation().targetContext)
        try {
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent {
                    StreamCapTheme {
                        var changed by remember { mutableStateOf(false) }
                        val viewModel: PlatformsViewModel = hiltViewModel()
                        if (changed) Text("登录态已保存")
                        else PlatformCredentialDialog(viewModel, entry, onDismiss = {}, onChanged = { changed = true })
                    }
                }
            }
            compose.onNodeWithText("内置网页登录").performClick()
            compose.onNodeWithText("虎牙直播 · 电脑网页登录").assertIsDisplayed()
            compose.onNodeWithText("登录完成，导入").assertIsDisplayed()
            compose.onNodeWithText("手动粘贴").performClick()
            compose.onNodeWithText("Cookie").performTextReplacement("fixture=huya")
            compose.onNodeWithText("保存").performClick()
            compose.onNodeWithText("登录态已保存").assertIsDisplayed()
            assertEquals("fixture=huya", store.get("huya")?.cookie)
        } finally {
            store.clear("huya")
        }
    }

    @Test fun embeddedLoginWebViewUsesDesktopUserAgentAndViewport() {
        compose.activityRule.scenario.onActivity { activity ->
            val browser = WebView(activity)
            try {
                configurePlatformLoginWebView(browser)
                assertTrue(browser.settings.userAgentString.contains("Windows NT 10.0"))
                assertTrue(browser.settings.useWideViewPort)
                assertTrue(browser.settings.loadWithOverviewMode)
            } finally {
                browser.destroy()
            }
        }
    }
}
