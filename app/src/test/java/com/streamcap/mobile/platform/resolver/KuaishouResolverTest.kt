package com.streamcap.mobile.platform.resolver

import com.streamcap.mobile.data.database.LiveRoomEntity
import com.streamcap.mobile.data.database.toDomain
import com.streamcap.mobile.diagnostics.DiagnosticFailure
import com.streamcap.mobile.domain.model.LiveStatus
import com.streamcap.mobile.domain.model.PlatformCredential
import com.streamcap.mobile.domain.model.StreamType
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KuaishouResolverTest {
    private val url = "https://live.kuaishou.com/u/creator"
    private val room = LiveRoomEntity(
        originalUrl = url, normalizedUrl = url, platform = "快手直播", anchorName = "旧名称",
        roomTitle = null, quality = "480p",
    ).toDomain()

    @Test fun selectsTheActiveRoomAndKeepsBothRecordingTransports() = runBlocking {
        val client = fixture { request ->
            assertEquals("session=fixture", request.header("Cookie"))
            request.respond("""
                {"activeIndex":1,"playList":[
                    {"errorType":{"type":2,"title":"请求过快"},"liveStream":{"representation":{"url":"https://cdn.test/other.flv"}}},
                    {"author":{"name":"当前主播"},"isLiving":true,"liveStream":{"caption":"当前标题","playUrls":[
                        {"adaptationSet":{"representation":[
                            {"name":"蓝光 8M","url":"https://cdn.test/origin.flv","bitrate":8000},
                            {"name":"高清 2M","url":"http://cdn.test/current.flv?token=a%2Bb","bitrate":2000},
                            {"url":"https://cdn.test/invalid.mp4"}
                        ]}},
                        {"adaptationSet":{"representation":{"name":"高清","url":"https://cdn.test/current.m3u8"}}}
                    ]}}
                ]}
            """.trimIndent())
        }
        val resolver = KuaishouResolver(client)
        val credential = PlatformCredential("kuaishou", "session=fixture")
        val info = resolver.resolveRoom("https://live.kuaishou.com/profile/creator?track=test", credential)
        assertEquals(url, info.normalizedUrl)
        assertEquals("当前主播", info.anchorName)
        val status = resolver.checkRoom(room, credential)
        assertEquals(LiveStatus.LIVE, status.status)
        assertEquals("当前标题", status.info?.roomTitle)
        val streams = resolver.getStreams(room, credential)
        assertEquals(listOf(StreamType.FLV, StreamType.HLS), streams.map { it.type })
        assertEquals(listOf("https://cdn.test/current.flv?token=a%2Bb", "https://cdn.test/current.m3u8"), streams.map { it.url })
        assertTrue(streams.all { "Cookie" !in it.headers })
    }

    @Test fun treatsExplicitOfflineAsOfflineEvenWithStaleStreams() = runBlocking {
        val resolver = KuaishouResolver(fixture { it.respond("""
            {"playList":[{"author":{"name":"当前主播"},"isLiving":false,
            "liveStream":{"representation":{"url":"https://cdn.test/stale.flv"}}}]}
        """.trimIndent()) })
        assertEquals(LiveStatus.OFFLINE, resolver.checkLive(room, null))
        assertTrue(resolver.getStreams(room, null).isEmpty())
    }

    @Test fun doesNotMistakeMissingStreamsOrRateLimitingForOffline() = runBlocking {
        val fixtures = listOf(
            """{"isLiving":true,"liveStream":{}}""" to "未返回可录制",
            """{"liveStream":{}}""" to "无法确认",
            """{"isLiving":false,"errorType":{"type":2,"title":"请求过快 https://example.test/?s=private"}}""" to "请求过快",
        )
        fixtures.forEach { (payload, expected) ->
            val resolver = KuaishouResolver(fixture { it.respond("""{"playList":[$payload]}""") })
            val failure = checkNotNull(runCatching { resolver.checkRoom(room, null) }.exceptionOrNull())
            assertTrue(failure.message.orEmpty().contains(expected))
            assertFalse(failure.message.orEmpty().contains("private"))
            if (expected == "请求过快") {
                assertTrue(DiagnosticFailure.describe(failure).startsWith("平台请求频率受限"))
            }
        }
    }

    @Test fun followsAPlatformShortLinkWithoutSendingCredentialsUntilTheRoomRequest() = runBlocking {
        val client = fixture { request ->
            if (request.url.host == "v.kuaishou.com") {
                assertNull(request.header("Cookie"))
                assertEquals("/fixture", request.url.encodedPath)
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(302).message("Found")
                    .header("Location", "$url?share=true").body("".toResponseBody()).build()
            } else {
                assertEquals(url, request.url.toString())
                assertEquals("session=fixture", request.header("Cookie"))
                request.respond("""{"playList":[{"author":{"name":"当前主播"},"isLiving":false}]}""")
            }
        }
        val registry = ResolverRegistry(listOf(KuaishouResolver(client)))
        val shareText = "分享直播 https://v.kuaishou.com/fixture， 打开快手"
        val input = ShareLinkDiscovery(client, registry).resolve(shareText)
        val info = registry.resolverFor(input).resolveRoom(input, PlatformCredential("kuaishou", "session=fixture"))
        assertEquals(url, info.normalizedUrl)
        assertFalse(registry.supports("https://live.kuaishou.com/"))
        assertFalse(registry.supports("https://v.kuaishou.com.example.test/fixture"))
    }

    private fun fixture(response: (Request) -> Response) =
        OkHttpClient.Builder().addInterceptor { response(it.request()) }.build()

    private fun Request.respond(roomState: String): Response = Response.Builder().request(this)
        .protocol(Protocol.HTTP_1_1).code(200).message("OK")
        .body("window.__INITIAL_STATE__={\"liveroom\":$roomState};".toResponseBody()).build()
}
