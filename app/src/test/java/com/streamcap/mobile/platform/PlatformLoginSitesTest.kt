package com.streamcap.mobile.platform

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformLoginSitesTest {
    @Test fun everyWebsiteInTheActiveCatalogHasBothCredentialEntrypoints() {
        val expected = PlatformCatalog.resolverEntries.filterNot { it.resolverId == "direct" }.map { it.key }.toSet()
        assertEquals(expected, PlatformLoginSites.sites.map { it.platform }.toSet())
        val hosts = PlatformLoginSites.sites.flatMap { it.requestHosts }
        assertEquals(hosts.size, hosts.distinct().size)
        PlatformLoginSites.sites.forEach { site ->
            assertTrue(site.allowsNavigation(site.home.toString()))
            assertTrue(site.allowsImport(site.home.toString()))
            assertEquals(site.platform, PlatformLoginSites.forRequest(site.home)?.platform)
            assertNull(PlatformLoginSites.forRequest(site.home.newBuilder().port(444).build()))
        }
    }

    @Test fun collectsOnlyPlatformHostsAndNeverCollectsFromLoginProviderOrUnrelatedSites() {
        val site = checkNotNull(PlatformLoginSites.forPlatform("YouTube"))
        val requested = mutableListOf<String>()
        val imported = site.captureCookies { address ->
            requested += address
            if (address == "https://www.youtube.com/") "SID=fixture" else null
        }
        assertTrue(site.allowsNavigation("https://accounts.google.com/signin"))
        assertFalse(site.allowsImport("https://accounts.google.com/signin"))
        assertFalse(site.allowsNavigation("https://www.youtube.com.example.test/"))
        assertFalse(site.allowsNavigation("https://www.youtube.com@elsewhere.test/"))
        assertFalse(site.allowsNavigation("http://www.youtube.com/"))
        assertFalse(requested.any { "google.com" in it })
        assertNull(PlatformLoginSites.forRequest("https://accounts.google.com/signin".toHttpUrl()))
        assertEquals(mapOf("www.youtube.com" to "SID=fixture"), imported)
        assertTrue(site.hasImportableCookies(imported))
    }

    @Test fun recognizedAccountCookiesAreRequiredWhereTheirNamesAreKnown() {
        val site = checkNotNull(PlatformLoginSites.forPlatform("快手直播"))
        assertFalse(site.hasImportableCookies(mapOf("live.kuaishou.com" to "did=anonymous")))
        assertFalse(site.hasImportableCookies(mapOf("live.kuaishou.com" to "kuaishou.live.web_st=")))
        assertFalse(site.hasImportableCookies(mapOf("v.kuaishou.com" to "kuaishou.live.web_st=fixture")))
        assertTrue(site.hasImportableCookies(mapOf("live.kuaishou.com" to "did=fixture; kuaishou.live.web_st=fixture")))
    }
}
