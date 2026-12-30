package com.streamcap.mobile.platform

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal class PlatformLoginSite(
    val platform: String,
    address: String,
    additionalRequestHosts: Set<String> = emptySet(),
    private val siteDomains: Set<String> = emptySet(),
    private val loginHosts: Set<String> = emptySet(),
    private val loginCookieNames: Set<String> = emptySet(),
) {
    val home: HttpUrl = address.toHttpUrl()
    val requestHosts = additionalRequestHosts + home.host

    fun allowsNavigation(address: String): Boolean {
        val url = address.toHttpUrlOrNull() ?: return false
        return url.isStandardHttps() && (url.host in requestHosts || url.host in loginHosts ||
            siteDomains.any { url.host == it || url.host.endsWith(".$it") })
    }

    fun allowsImport(address: String): Boolean {
        val url = address.toHttpUrlOrNull() ?: return false
        return url.isStandardHttps() && url.host in requestHosts
    }

    fun captureCookies(readCookie: (String) -> String?): Map<String, String> = buildMap {
        requestHosts.forEach { host ->
            readCookie("https://$host/")?.trim()?.takeIf(String::isNotBlank)?.let { put(host, it) }
        }
    }

    fun hasImportableCookies(cookies: Map<String, String>): Boolean {
        if (cookies.isEmpty() || !requestHosts.containsAll(cookies.keys)) return false
        val names = cookies.values.flatMap { header ->
            header.split(';').mapNotNull { pair ->
                pair.trim().split('=', limit = 2).takeIf { it.size == 2 && it[1].isNotBlank() }?.first()
            }
        }
        return if (loginCookieNames.isEmpty()) names.isNotEmpty() else names.any { it in loginCookieNames }
    }
}

internal fun HttpUrl.isStandardHttps() =
    isHttps && port == 443 && username.isEmpty() && password.isEmpty()

/** Official browser entry points and exact HTTPS hosts used by the native clients. */
internal object PlatformLoginSites {
    private fun site(
        platform: String,
        host: String,
        vararg requestHosts: String,
        siteDomains: Set<String> = emptySet(),
        loginHosts: Set<String> = emptySet(),
        loginCookieNames: Set<String> = emptySet(),
    ) = PlatformLoginSite(platform, "https://$host/", requestHosts.toSet(), siteDomains, loginHosts, loginCookieNames)

    val sites = listOf(
        site("huya", "www.huya.com", "m.huya.com", "mp.huya.com", siteDomains = setOf("huya.com")),
        site("douyin", "live.douyin.com", "www.douyin.com", siteDomains = setOf("douyin.com"),
            loginCookieNames = setOf("sessionid", "sessionid_ss")),
        site("stripchatgirls", "stripchatgirls.com", "stripchat.com", "www.stripchat.com", "www.stripchatgirls.com"),
        site("bilibili", "live.bilibili.com", "www.bilibili.com", "api.bilibili.com", "api.live.bilibili.com",
            siteDomains = setOf("bilibili.com"), loginCookieNames = setOf("SESSDATA")),
        site("douyu", "www.douyu.com", "m.douyu.com", siteDomains = setOf("douyu.com")),
        site("kuaishou", "live.kuaishou.com", siteDomains = setOf("kuaishou.com"),
            loginCookieNames = setOf("kuaishou.live.web_st")),
        site("tiktok", "www.tiktok.com", "m.tiktok.com", siteDomains = setOf("tiktok.com"),
            loginCookieNames = setOf("sessionid", "sessionid_ss")),
        site("yy", "www.yy.com", "yy.com", "stream-manager.yy.com", siteDomains = setOf("yy.com")),
        site("rednote", "www.xiaohongshu.com", "app.xhs.cn", "www.xhs.cn",
            siteDomains = setOf("xiaohongshu.com", "xhs.cn")),
        site("bigo", "www.bigo.tv", "bigo.tv", "ta.bigo.tv", siteDomains = setOf("bigo.tv")),
        site("blued", "app.blued.cn", "www.blued.cn", "blued.cn", siteDomains = setOf("blued.cn")),
        site("netease", "cc.163.com", "api.cc.163.com", loginHosts = setOf("reg.163.com", "passport.163.com")),
        site("pandatv", "www.pandalive.co.kr", "pandalive.co.kr", "api.pandalive.co.kr", "panda.tv",
            siteDomains = setOf("pandalive.co.kr")),
        site("maoer", "www.missevan.com", "fm.missevan.com", "missevan.com", siteDomains = setOf("missevan.com")),
        site("look", "look.163.com", "api.look.163.com", loginHosts = setOf("reg.163.com", "passport.163.com")),
        site("flextv", "www.flextv.co.kr", "flextv.co.kr", "api.flextv.co.kr", "ttinglive.com",
            siteDomains = setOf("flextv.co.kr", "ttinglive.com")),
        site("popkontv", "www.popkontv.com", "popkontv.com", siteDomains = setOf("popkontv.com")),
        site("twitcasting", "twitcasting.tv", "www.twitcasting.tv", siteDomains = setOf("twitcasting.tv")),
        site("baidu", "live.baidu.com", "mbd.baidu.com", loginHosts = setOf("passport.baidu.com")),
        site("weibo", "weibo.com", "www.weibo.com", siteDomains = setOf("weibo.com"), loginHosts = setOf("passport.weibo.cn")),
        site("kugou", "fanxing.kugou.com", "www.kugou.com", "kugou.com", "service2.fanxing.kugou.com",
            "fx1.service.kugou.com", siteDomains = setOf("kugou.com")),
        site("twitch", "www.twitch.tv", "twitch.tv", "gql.twitch.tv", siteDomains = setOf("twitch.tv")),
        site("liveme", "www.liveme.com", "liveme.com", siteDomains = setOf("liveme.com")),
        site("huajiao", "www.huajiao.com", "huajiao.com", "live.huajiao.com", siteDomains = setOf("huajiao.com")),
        site("showroom", "www.showroom-live.com", "showroom-live.com", siteDomains = setOf("showroom-live.com")),
        site("acfun", "live.acfun.cn", "www.acfun.cn", "id.app.acfun.cn", siteDomains = setOf("acfun.cn")),
        site("inke", "www.inke.cn", "inke.cn", "webapi.busi.inke.cn", siteDomains = setOf("inke.cn")),
        site("changliao", "wap.tlclw.com", "tlclw.com", siteDomains = setOf("tlclw.com")),
        site("zhihu", "www.zhihu.com", "zhihu.com", "api.zhihu.com", siteDomains = setOf("zhihu.com")),
        site("chzzk", "chzzk.naver.com", "api.chzzk.naver.com", loginHosts = setOf("nid.naver.com"),
            loginCookieNames = setOf("NID_AUT")),
        site("haixiu", "www.haixiutv.com", "haixiutv.com", siteDomains = setOf("haixiutv.com")),
        site("vvxq", "h5webcdn-pro.vvxqiu.com", "vvxqiu.com", "h5p.vvxqiu.com", siteDomains = setOf("vvxqiu.com")),
        site("yiqilive", "17.live", "www.17.live", "wap-api.17app.co", siteDomains = setOf("17.live")),
        site("langlive", "www.lang.live", "lang.live", "api.lang.live", siteDomains = setOf("lang.live")),
        site("piaopiao", "m.pp.weimipopo.com", "weimipopo.com", siteDomains = setOf("weimipopo.com")),
        site("sixroom", "v.6.cn", "www.6.cn", "6.cn", "ios.6.cn", siteDomains = setOf("6.cn")),
        site("lehai", "www.lehaitv.com", "lehaitv.com", siteDomains = setOf("lehaitv.com")),
        site("shopee", "live.shopee.sg", "shopee.sg", "live.shopee", siteDomains = setOf("shopee.sg")),
        site("youtube", "www.youtube.com", "youtube.com", "m.youtube.com", siteDomains = setOf("youtube.com"),
            loginHosts = setOf("accounts.google.com"), loginCookieNames = setOf("SID", "__Secure-1PSID", "__Secure-3PSID")),
        site("taobao", "tbzb.taobao.com", "www.taobao.com", "h5api.m.taobao.com", siteDomains = setOf("taobao.com")),
        site("jd", "lives.jd.com", "www.jd.com", "api.m.jd.com", siteDomains = setOf("jd.com")),
        site("faceit", "www.faceit.com", "faceit.com", siteDomains = setOf("faceit.com")),
        site("huamao", "h.catshow168.com", "catshow168.com", siteDomains = setOf("catshow168.com")),
        site("lianjie", "www.lailianjie.com", "lailianjie.com", "api.lailianjie.com", siteDomains = setOf("lailianjie.com")),
        site("migu", "www.miguvideo.com", "miguvideo.com", siteDomains = setOf("miguvideo.com")),
        site("laixiu", "www.imkktv.com", "imkktv.com", "api.imkktv.com", siteDomains = setOf("imkktv.com")),
        site("picarto", "picarto.tv", "www.picarto.tv", "ptvintern.picarto.tv", siteDomains = setOf("picarto.tv")),
        site("xindongrebo", "www.xcqrkj.com", "xcqrkj.com", siteDomains = setOf("xcqrkj.com")),
        site("soop", "www.sooplive.co.kr", "sooplive.co.kr", "play.sooplive.co.kr", "www.sooplive.com",
            "sooplive.com", "play.sooplive.com", "live.sooplive.com", "livestream-manager.sooplive.com",
            siteDomains = setOf("sooplive.co.kr", "sooplive.com")),
    )

    private val byPlatform = sites.associateBy(PlatformLoginSite::platform)
    private val byHost = sites.flatMap { site -> site.requestHosts.map { it to site } }.toMap()

    fun forPlatform(platform: String): PlatformLoginSite? = byPlatform[PlatformCatalog.canonicalPlatform(platform)]
    fun forRequest(url: HttpUrl): PlatformLoginSite? = if (url.isStandardHttps()) byHost[url.host] else null
}
