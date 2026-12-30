package com.streamcap.mobile.data.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.webkit.CookieManager
import com.streamcap.mobile.platform.PlatformLoginSites
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CredentialStoreAndroidTest {
    @Test
    fun fakeCookiesForMultiplePlatformsRoundTripThroughKeystoreAsCiphertext() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = CredentialStore(context)
        val fakeCookies = mapOf(
            "douyin" to "qa_session_fake=alpha; qa_token_fake=beta",
            "bilibili" to "qa_bili_fake=gamma; qa_sess_fake=delta",
            "huya" to "qa_huya_fake=epsilon",
        )
        try {
            val persisted = context.getSharedPreferences("platform_credentials", 0)
            fakeCookies.forEach { (platform, cookie) ->
                store.set(platform, cookie)
                assertEquals(cookie, store.get(platform)?.cookie)
                assertFalse(persisted.getString("cookie_$platform", "").orEmpty().contains("qa_"))
            }
            store.set("抖音", "Cookie: qa_session_fake=alpha\r\nqa_token_fake=beta")
            assertEquals(fakeCookies.getValue("douyin"), store.get("douyin")?.cookie)
        } finally {
            fakeCookies.keys.forEach(store::clear)
        }
    }

    @Test
    fun importsTheWebViewCookieForTheExactHostAndKeepsItEncrypted() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val store = CredentialStore(context)
        val site = checkNotNull(PlatformLoginSites.forPlatform("kuaishou"))
        val authorized = "https://live.kuaishou.com/u/fixture".toHttpUrl()
        val cookie = "kuaishou.live.web_st=qa_fixture"
        val manager = CookieManager.getInstance()
        try {
            instrumentation.runOnMainSync {
                manager.setCookie(site.home.toString(), "$cookie; Secure; HttpOnly; Path=/")
            }
            val imported = site.captureCookies(manager::getCookie)
            store.set("kuaishou", "legacy=retained")
            assertTrue(runCatching { store.setWebCookies("kuaishou", emptyMap()) }.isFailure)
            assertEquals("legacy=retained", store.get("快手直播")?.cookie)
            store.setWebCookies("kuaishou", imported)
            val reopened = CredentialStore(context)
            assertTrue(reopened.cookieForRequest(authorized).orEmpty().contains(cookie))
            assertEquals("", reopened.get("kuaishou")?.cookie)
            assertNull(reopened.cookieForRequest("https://v.kuaishou.com/fixture".toHttpUrl()))
            assertNull(reopened.cookieForRequest("https://live.kuaishou.com.eg.invalid/".toHttpUrl()))
            assertNull(reopened.cookieForRequest("http://live.kuaishou.com/".toHttpUrl()))
            val preferences = context.getSharedPreferences("platform_credentials", 0)
            assertFalse(preferences.contains("cookie_kuaishou"))
            assertFalse(preferences.getString("web_cookie_kuaishou", "").orEmpty().contains("qa_fixture"))
            reopened.set("kuaishou", "legacy=replacement")
            assertEquals("legacy=replacement", reopened.cookieForRequest(authorized))
            assertFalse(preferences.contains("web_cookie_kuaishou"))
        } finally {
            store.clear("kuaishou")
            instrumentation.runOnMainSync {
                manager.setCookie(site.home.toString(), "kuaishou.live.web_st=; Max-Age=0; Secure; HttpOnly; Path=/")
            }
        }
        assertNull(store.cookieForRequest(authorized))
    }
}
