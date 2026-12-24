package com.streamcap.mobile.data.security

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/** Re-evaluates the HTTPS host for each network hop, including redirects. */
internal class PlatformCookieInterceptor(private val cookieFor: (HttpUrl) -> String?) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header("Cookie") != null) return chain.proceed(original)
        val cookie = cookieFor(original.url) ?: return chain.proceed(original)
        val authenticated = original.newBuilder().header("Cookie", cookie).build()
        // OkHttp uses response.request when constructing a redirect. Retain the
        // pre-injection request so the platform Cookie cannot travel to another host.
        return chain.proceed(authenticated).newBuilder().request(original).build()
    }
}
