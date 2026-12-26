package com.huanchengfly.tieba.post.ui.page.scan

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What a scanned code is for. */
sealed interface ScanTarget {
    /** Signs in another device to the own Baidu account, once it is allowed on the page behind. */
    data class Login(val url: String) : ScanTarget

    /** A page of Baidu, such as a thread, or of someone else. */
    data class Link(val url: String, val host: String, val isBaidu: Boolean) : ScanTarget

    /** Opened by another app, for example by one of Baidu. */
    data class App(val uri: String) : ScanTarget

    data class Text(val text: String) : ScanTarget

    companion object {
        private val LOGIN_HOSTS = setOf("wappass.baidu.com", "passport.baidu.com")
        private val APP_LINK = Regex("([a-zA-Z][a-zA-Z0-9+.-]*)://\\S+")

        /** They reach into this phone or hide what they start. */
        private val REFUSED_SCHEMES = setOf("file", "content", "intent", "javascript", "data")

        fun of(content: String): ScanTarget {
            val text = content.trim()
            val url = text.toHttpUrlOrNull()
            return when {
                url != null && url.isLogin() ->
                    Login(url.newBuilder().scheme("https").build().toString())

                url != null -> Link(text, url.host, url.isOf("baidu.com"))
                APP_LINK.matchEntire(text)?.groupValues?.get(1)?.lowercase()
                    ?.let { it !in REFUSED_SCHEMES } == true -> App(text)

                else -> Text(text)
            }
        }

        private fun HttpUrl.isOf(domain: String) = host == domain || host.endsWith(".$domain")

        private fun HttpUrl.isLogin() = host in LOGIN_HOSTS && "qrlogin" in queryParameterNames
    }
}
