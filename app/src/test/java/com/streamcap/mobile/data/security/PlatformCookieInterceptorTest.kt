package com.streamcap.mobile.data.security

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlatformCookieInterceptorTest {
    @Test fun scopedCookieIsNotCopiedToARedirectDestination() {
        MockWebServer().use { platform ->
            MockWebServer().use { destination ->
                destination.enqueue(MockResponse().setBody("OK"))
                platform.enqueue(MockResponse().setResponseCode(302).setHeader(
                    "Location", destination.url("/capture").newBuilder().host("127.0.0.1").build(),
                ))
                val start = platform.url("/room")
                val client = OkHttpClient.Builder().addNetworkInterceptor(PlatformCookieInterceptor { url ->
                    "session=fixture".takeIf { url.host == start.host && url.port == start.port }
                }).build()
                client.newCall(Request.Builder().url(start).build()).execute().use { assertEquals(200, it.code) }
                assertEquals("session=fixture", platform.takeRequest().getHeader("Cookie"))
                assertNull(destination.takeRequest().getHeader("Cookie"))
            }
        }
    }

    @Test fun explicitCookieKeepsItsExistingPrecedence() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("OK"))
            val client = OkHttpClient.Builder()
                .addNetworkInterceptor(PlatformCookieInterceptor { "session=fixture" }).build()
            val request = Request.Builder().url(server.url("/")).header("Cookie", "session=explicit").build()
            client.newCall(request).execute().close()
            assertEquals("session=explicit", server.takeRequest().getHeader("Cookie"))
        }
    }
}
