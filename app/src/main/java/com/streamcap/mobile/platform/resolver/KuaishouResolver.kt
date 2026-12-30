package com.streamcap.mobile.platform.resolver

import com.streamcap.mobile.domain.model.LiveRoom
import com.streamcap.mobile.domain.model.LiveRoomInfo
import com.streamcap.mobile.domain.model.LiveStatus
import com.streamcap.mobile.domain.model.PlatformCredential
import com.streamcap.mobile.domain.model.StreamSource
import com.streamcap.mobile.domain.model.StreamType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class KuaishouResolver(private val client: OkHttpClient) : PlatformResolver {
    override val platformId = "kuaishou"
    override fun supports(url: String): Boolean {
        val address = url.toHttpUrlOrNull() ?: return false
        return when (address.host) {
            SHARE_HOST -> address.encodedPath != "/"
            LIVE_HOST -> ROOM_PATH.matches(address.encodedPath)
            else -> false
        }
    }

    override val supportsCredentials = true
    override suspend fun resolveRoom(url: String): LiveRoomInfo = resolveRoom(url, null)
    override suspend fun resolveRoom(url: String, credential: PlatformCredential?) = load(url, credential).info

    override suspend fun checkLive(room: LiveRoom, credential: PlatformCredential?) = checkRoom(room, credential).status

    override suspend fun checkRoom(room: LiveRoom, credential: PlatformCredential?): RoomCheckResult {
        val data = load(room.normalizedUrl, credential)
        return RoomCheckResult(if (data.sources.isEmpty()) LiveStatus.OFFLINE else LiveStatus.LIVE, data.info)
    }

    override suspend fun getStreams(room: LiveRoom, credential: PlatformCredential?) =
        load(room.normalizedUrl, credential).sources.selectQuality(room.quality)

    private suspend fun load(input: String, credential: PlatformCredential?): RoomData {
        require(input.toHttpUrlOrNull()?.scheme == "https" && supports(input)) { "请使用 HTTPS 快手直播间地址" }
        val expanded = client.expandRoomShareUrl(input, SHARE_HOST, listOf(LIVE_HOST), HEADERS)
        val address = requireNotNull(expanded.toHttpUrlOrNull())
        val id = ROOM_PATH.matchEntire(address.encodedPath)?.groupValues?.get(1)
        require(address.host == LIVE_HOST && id != null) { "快手分享链接未指向直播间，请复制完整直播间地址" }
        val roomUrl = "https://$LIVE_HOST/u/$id"
        val roomClient = client.newBuilder().followRedirects(false).build()
        val page = roomClient.getText(roomUrl, pageHeaders(credential?.cookie)).body
        val selected = activeRoom(roomState(page))
        val live = selected.optJSONObject("liveStream")
        val anchor = selected.optJSONObject("author")?.textOrNull("name") ?: "快手主播 $id"
        val info = LiveRoomInfo(roomUrl, "快手直播", anchor, live?.textOrNull("caption"))
        if (selected.opt("isLiving") == false) return RoomData(info, emptyList())

        val sources = live?.findObjects("representation").orEmpty().flatMap { holder ->
            when (val items = holder.opt("representation")) {
                is JSONArray -> (0 until items.length()).mapNotNull(items::optJSONObject)
                is JSONObject -> listOf(items)
                else -> emptyList()
            }
        }.mapNotNull { item ->
            val url = item.textOrNull("url")?.let(::secureStreamUrl) ?: return@mapNotNull null
            val stream = url.toHttpUrlOrNull() ?: return@mapNotNull null
            if (stream.username.isNotEmpty() || stream.password.isNotEmpty()) return@mapNotNull null
            val type = streamTypeOf(stream.encodedPath)
            if (type == StreamType.UNKNOWN) return@mapNotNull null
            StreamSource(
                url = url,
                type = type,
                quality = item.textOrNull("name")?.substringBefore(' ') ?: "可用线路",
                bitrate = item.optLong("bitrate").takeIf { it > 0 },
                headers = HEADERS,
            )
        }.distinctBy { it.url }
        check(sources.isNotEmpty()) { "快手当前房间未返回可录制的直播线路，无法确认是否下播" }
        return RoomData(info, sources)
    }

    private fun JSONObject.textOrNull(key: String): String? = (opt(key) as? String)?.takeIf(String::isNotBlank)

    private data class RoomData(val info: LiveRoomInfo, val sources: List<StreamSource>)

    companion object {
        private const val LIVE_HOST = "live.kuaishou.com"
        private const val SHARE_HOST = "v.kuaishou.com"
        private val ROOM_PATH = Regex("/(?:u|profile)/([A-Za-z0-9_-]+)/?")

        internal fun initialState(page: String): JSONObject {
            val assignment = Regex("window\\.__INITIAL_STATE__\\s*=\\s*").find(page)
                ?: error("快手页面缺少直播数据，请确认直播间地址或稍后重试")
            val start = page.indexOf('{', assignment.range.last + 1)
            check(start >= 0 && page.substring(assignment.range.last + 1, start).isBlank()) { "快手直播数据格式异常" }
            val json = balancedJson(page, start)
            return try {
                JSONObject(json)
            } catch (_: JSONException) {
                error("快手直播数据 JSON 格式异常")
            }
        }

        internal fun roomState(page: String): JSONObject = initialState(page).optJSONObject("liveroom")
            ?: error("快手页面缺少直播间数据，请确认直播间地址")

        internal fun activeRoom(state: JSONObject): JSONObject {
            val room = state.optJSONArray("playList")?.optJSONObject(state.optInt("activeIndex", 0))
                ?: error("快手页面缺少当前房间数据")
            val failure = room.optJSONObject("errorType")
            val code = failure?.optInt("type", -1) ?: -1
            val title = failure?.optString("title").orEmpty()
            if (title.contains("请求过快")) error("快手提示请求过快，请稍后重试")
            if (code > 0 || title.isNotBlank()) error("快手直播数据不可用（错误类型 $code）")
            return room
        }

        internal fun pageHeaders(cookie: String?): Map<String, String> =
            HEADERS + cookie?.takeIf(String::isNotBlank)?.let { mapOf("Cookie" to it) }.orEmpty()

        private val HEADERS = mapOf(
            "User-Agent" to DESKTOP_USER_AGENT,
            "Referer" to "https://live.kuaishou.com/",
            "Accept-Language" to "zh-CN,zh;q=0.9",
        )
    }
}
