package com.streamcap.mobile.ui.rooms

import com.streamcap.mobile.platform.PlatformLoginSites
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class RoomBrowserLinksTest {
    @Test fun searchesUsePlatformHostsAndEncodeAnchorNames() {
        for (key in RoomBrowserLinks.shortcuts.keys) {
            val site = requireNotNull(PlatformLoginSites.forPlatform(key))
            val target = requireNotNull(RoomBrowserLinks.destination(site, "主播 A&榜/单"))
            assertEquals(key, RoomBrowserLinks.siteFor(target)?.platform)
            assertNull(RoomBrowserLinks.candidate(target))
            assertFalse(target.toString().contains("&榜"))
            assertNull(RoomBrowserLinks.candidate(site.home, manual = true))
        }
    }

    @Test fun supportedRoomsAreCanonicalAndAccountPagesAreExcluded() {
        val urls = mapOf(
            "https://www.douyin.com/live/123?from=search" to "https://live.douyin.com/123",
            "https://live.kuaishou.com/u/a123?source=search" to "https://live.kuaishou.com/u/a123",
            "https://m.huya.com/528300?from=x" to "https://www.huya.com/528300",
            "https://www.douyu.com/topic/game?rid=234" to "https://www.douyu.com/234",
            "https://live.bilibili.com/blanc/123#foo" to "https://live.bilibili.com/123",
            "https://www.yy.com/123/" to "https://www.yy.com/123",
            "https://www.xiaohongshu.com/livestream/123" to "https://www.xiaohongshu.com/livestream/123",
        )
        urls.forEach { (input, expected) -> assertEquals(expected, RoomBrowserLinks.candidate(input.toHttpUrl())) }
        val site = requireNotNull(PlatformLoginSites.forPlatform("huya"))
        assertEquals("live.bilibili.com", RoomBrowserLinks.destination(site, "live.bilibili.com/123")?.host)
        for (address in listOf("http://www.huya.com/1", "https://www.huya.com.example.org/1",
            "https://user@www.huya.com/1", "https://www.huya.com:8443/1", "javascript:alert(1)")) {
            assertNull(RoomBrowserLinks.destination(site, address))
        }
        for (address in listOf("https://passport.bilibili.com/login", "https://www.huya.com/g",
            "https://www.douyu.com/search?kw=123", "https://accounts.google.com/signin")) {
            assertNull(RoomBrowserLinks.candidate(address.toHttpUrl(), manual = true))
        }
        assertNull(RoomBrowserLinks.historyAddress("https://www.xiaohongshu.com/livestream/123?token=private".toHttpUrl()))
        assertNull(RoomBrowserLinks.historyAddress("https://www.xiaohongshu.com/livestream/123#private".toHttpUrl()))
    }

    @Test fun desktopSwitchKeepsTheRoomAndRemovesMobileHost() {
        val mobile = "https://m.huya.com/528300?from=search".toHttpUrl()
        val desktop = RoomBrowserLinks.desktopAddress(mobile)
        assertEquals("https://www.huya.com/528300?from=search", desktop.toString())
        assertEquals(RoomBrowserLinks.candidate(mobile), RoomBrowserLinks.candidate(desktop))
        assertEquals(desktop, RoomBrowserLinks.desktopAddress(desktop))
    }
}
