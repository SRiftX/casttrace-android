package com.streamcap.mobile.ui.rooms

import com.streamcap.mobile.platform.PlatformLoginSite
import com.streamcap.mobile.platform.PlatformLoginSites
import com.streamcap.mobile.platform.isStandardHttps
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal object RoomBrowserLinks {
    val shortcuts = linkedMapOf(
        "douyin" to "抖音", "kuaishou" to "快手", "huya" to "虎牙", "douyu" to "斗鱼",
        "bilibili" to "B站", "rednote" to "小红书", "yy" to "YY",
    )

    fun siteFor(url: HttpUrl): PlatformLoginSite? {
        if (!url.isStandardHttps()) return null
        return PlatformLoginSites.forRequest(url)
            ?: PlatformLoginSites.sites.firstOrNull { it.allowsNavigation(url.toString()) }
    }

    fun destination(site: PlatformLoginSite, input: String): HttpUrl? {
        val value = input.trim()
        if (value.isBlank()) return null
        val address = RoomLinkInput.extract(value) ?: if (value.substringBefore('/').contains('.') && !value.contains(' ')) {
            "https://$value"
        } else null
        if (address != null) return address.toHttpUrlOrNull()?.takeIf { siteFor(it) != null }
        if ("://" in value || value.startsWith("javascript:", true)) return null
        fun query(base: String, key: String) = base.toHttpUrl().newBuilder().addQueryParameter(key, value).build()
        return when (site.platform) {
            "douyin" -> "https://www.douyin.com/search/".toHttpUrl().newBuilder()
                .addPathSegment(value).addQueryParameter("type", "live").build()
            "kuaishou" -> query("https://live.kuaishou.com/search", "keyword")
            "huya" -> query("https://www.huya.com/search", "hsk")
            "douyu" -> query("https://www.douyu.com/search", "kw")
            "bilibili" -> query("https://search.bilibili.com/live", "keyword")
            "rednote" -> query("https://www.xiaohongshu.com/search_result/?type=54", "keyword")
            "yy" -> query("https://www.yy.com/search", "target")
            "youtube" -> query("https://www.youtube.com/results", "search_query")
            "twitch" -> query("https://www.twitch.tv/search", "term")
            "tiktok" -> query("https://www.tiktok.com/search/live", "q")
            else -> null
        }
    }

    // Domain matching alone also accepts index pages, account pages and search results.
    fun candidate(url: HttpUrl, manual: Boolean = false): String? {
        val site = PlatformLoginSites.forRequest(url) ?: return null
        val path = url.encodedPath.trim('/')
        if (path.isEmpty() || path.substringBefore('/').lowercase() in excludedPaths) return null
        val plain = url.newBuilder().query(null).fragment(null).build().toString()
        return when (site.platform) {
            "douyin" -> when {
                url.host == "live.douyin.com" && numeric.matches(path) -> "https://live.douyin.com/$path"
                url.host == "www.douyin.com" && path.startsWith("live/") && numeric.matches(path.drop(5)) ->
                    "https://live.douyin.com/" + path.drop(5)
                else -> null
            }
            "kuaishou" -> "https://live.kuaishou.com/$path".takeIf { Regex("u/[a-zA-Z0-9_-]+").matches(path) }
            "huya" -> "https://www.huya.com/$path".takeIf {
                url.host in setOf("www.huya.com", "m.huya.com") && slug.matches(path)
            }
            "douyu" -> {
                val id = url.queryParameter("rid")?.takeIf { numeric.matches(it) } ?: path
                "https://www.douyu.com/$id".takeIf { slug.matches(id) }
            }
            "bilibili" -> {
                val id = path.removePrefix("blanc/").removePrefix("h5/")
                "https://live.bilibili.com/$id".takeIf { url.host == "live.bilibili.com" && numeric.matches(id) }
            }
            "yy" -> "https://www.yy.com/$path".takeIf {
                url.host in setOf("www.yy.com", "yy.com") && Regex("(?:live/)?[0-9]+(?:/[0-9]+)?").matches(path)
            }
            "rednote" -> url.toString().takeIf { path.contains("livestream/") || path.startsWith("live/") }
            "twitch", "twitcasting", "picarto" -> plain.takeIf { slug.matches(path) }
            "tiktok" -> plain.takeIf { path.startsWith("@") && path.endsWith("/live") }
            "youtube" -> when {
                path == "watch" -> url.queryParameter("v")?.takeIf { slug.matches(it) }?.let { "https://www.youtube.com/watch?v=$it" }
                path.startsWith("live/") || path.endsWith("/live") -> plain
                else -> null
            }
            else -> url.toString().takeIf {
                manual || path.startsWith("live/") || path.startsWith("room/") || numeric.matches(path)
            }
        }
    }

    fun historyAddress(url: HttpUrl): String? {
        val address = candidate(url)?.toHttpUrlOrNull() ?: return null
        if (address.fragment != null || (address.query != null && address.host != "www.youtube.com")) return null
        return address.toString()
    }

    fun desktopAddress(url: HttpUrl): HttpUrl = when (url.host) {
        "m.huya.com", "m.douyu.com", "m.youtube.com", "m.tiktok.com" ->
            url.newBuilder().host("www." + url.host.removePrefix("m.")).build()
        else -> url
    }

    private val numeric = Regex("[0-9]+")
    private val slug = Regex("[A-Za-z0-9_-]{1,80}")
    private val excludedPaths = setOf(
        "login", "passport", "account", "auth", "oauth", "register", "search", "search_result", "results",
        "directory", "category", "g", "l", "user", "profile", "download", "index", "index.html", "game",
        "games", "video", "videos", "settings", "explore", "follow", "subscription", "p", "help", "activity",
        "about", "news", "message", "messages", "privacy", "signup", "signin", "logout", "callback", "oauth2",
    )
}
