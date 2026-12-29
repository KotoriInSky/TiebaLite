package com.huanchengfly.tieba.post.components

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.os.Bundle
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.MainActivityV2
import com.huanchengfly.tieba.post.activities.BaseActivity
import com.huanchengfly.tieba.post.arch.collectIn
import com.huanchengfly.tieba.post.utils.QuickPreviewUtil
import com.huanchengfly.tieba.post.utils.getClipBoardText
import com.huanchengfly.tieba.post.utils.getClipBoardTimestamp
import com.huanchengfly.tieba.post.utils.toTiebaDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.regex.Pattern

open class ClipBoardLink(
    val url: String,
)

class ClipBoardForumLink(
    url: String,
    val forumName: String,
) : ClipBoardLink(url)

class ClipBoardThreadLink(
    url: String,
    val threadId: String,
) : ClipBoardLink(url)

class ClipBoardUserLink(
    url: String,
    val uid: Long,
) : ClipBoardLink(url)

private val CLIPBOARD_URL_PATTERN: Pattern = Pattern.compile(
    """(?i)(?:https?://(?:[a-z0-9._-]+\.[a-z]{2,}|(?:\d{1,3}\.){3}\d{1,3})(?::\d{1,5})?|(?:tbfrs|tbpb|tbusercenter|com\.baidu\.tieba|tiebaclient)://)(?:[^\s"'<>。，！？；：（）【】《》]*)"""
)

private val TRAILING_PUNCTUATION = setOf(
    '.', ',', ';', '!', '?', ')', ']', '}',
    '。', '，', '！', '？', '；', '：',
)

internal fun extractClipBoardUrl(text: String): String? {
    val matcher = CLIPBOARD_URL_PATTERN.matcher(text)
    if (!matcher.find()) return null
    var url = matcher.group()
    while (url.isNotEmpty() && url.last() in TRAILING_PUNCTUATION) {
        url = url.dropLast(1)
    }
    return url.takeIf { it.isNotEmpty() }
}

object ClipBoardLinkDetector : Application.ActivityLifecycleCallbacks {
    private val mutablePreviewInfoStateFlow = MutableStateFlow<QuickPreviewUtil.PreviewInfo?>(null)
    val previewInfoStateFlow
        get() = mutablePreviewInfoStateFlow.asStateFlow()

    fun dismissPreview() {
        mutablePreviewInfoStateFlow.value = null
    }

    private var clipBoardHash: String? = null
    private var lastTimestamp: Long = 0L
    private fun updateClipBoardHashCode() {
        clipBoardHash = getClipBoardHash()
    }

    private fun getClipBoardHash(): String {
        return "$clipBoardTimestamp"
    }

    private val clipBoard: String?
        get() {
            val timestamp = System.currentTimeMillis()
            return if (timestamp - lastTimestamp >= 10 * 1000L) {
                lastTimestamp = timestamp
                App.INSTANCE.getClipBoardText()
            } else {
                null
            }
        }

    private val clipBoardTimestamp: Long
        get() = App.INSTANCE.getClipBoardTimestamp()

    private fun isTiebaDomain(host: String?): Boolean {
        return host != null && (host.equals("wapp.baidu.com", ignoreCase = true) ||
                host.equals("tieba.baidu.com", ignoreCase = true) ||
                host.equals("tiebac.baidu.com", ignoreCase = true))
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        activity.window.decorView.post { checkClipBoard(activity) }
    }

    private fun parseLink(url: String): ClipBoardLink? {
        val normalized = url.replace("://tieba.baidu.com//", "://tieba.baidu.com/?")
        val uri = Uri.parse(normalized)
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path?.lowercase().orEmpty()

        fun forum(vararg keys: String): ClipBoardForumLink? =
            keys.firstNotNullOfOrNull { uri.getQueryParameter(it) }
                ?.takeIf { it.isNotEmpty() }
                ?.let { ClipBoardForumLink(url, it) }

        fun thread(vararg keys: String): ClipBoardThreadLink? =
            keys.firstNotNullOfOrNull { uri.getQueryParameter(it) }
                ?.takeIf { it.toLongOrNull() != null }
                ?.let { ClipBoardThreadLink(url, it) }

        fun user(vararg keys: String): ClipBoardUserLink? =
            keys.firstNotNullOfOrNull { uri.getQueryParameter(it) }
                ?.toLongOrNull()
                ?.let { ClipBoardUserLink(url, it) }

        return when (scheme) {
            "http", "https" -> {
                if (!isTiebaDomain(uri.host)) return null
                when {
                    path.isEmpty() -> null
                    path.startsWith("/p/") -> {
                        val threadId = path.removePrefix("/p/").substringBefore('/')
                        threadId.takeIf { it.toLongOrNull() != null }
                            ?.let { ClipBoardThreadLink(url, it) }
                    }

                    path == "/f" || path == "/mo/q/m" -> {
                        thread("kz") ?: forum("kw", "word")
                    }

                    path == "/home/main" -> user("uid", "id")
                    else -> ClipBoardLink(url)
                }
            }

            "tbfrs" -> forum("kw")
            "tbpb" -> thread("tid")
            "tbusercenter" -> user("uid", "id")
            "com.baidu.tieba" -> when {
                host != "unidispatch" -> null
                path == "/frs" -> forum("kw")
                path == "/pb" -> thread("tid")
                path == "/usercenter" -> user("uid", "id")
                else -> null
            }

            "tiebaclient" -> {
                if (uri.toTiebaDirection() == null) return null
                when {
                    host == "unidispatch" && path == "/frs" -> forum("kw", "word")
                    host == "unidispatch" && path == "/pb" -> thread("tid", "kz")
                    host == "unidispatch" && path == "/usercenter" -> user("uid", "id")
                    uri.getQueryParameter("action") == "frs" -> forum("kw", "word")
                    uri.getQueryParameter("action") == "pb" -> thread("tid", "kz")
                    else -> ClipBoardLink(url)
                }
            }

            else -> null
        }
    }

    override fun onActivityResumed(activity: Activity) {}

    private fun checkClipBoard(activity: Activity) {
        if (activity !is BaseActivity) return
        if (clipBoardHash == getClipBoardHash()) {
            mutablePreviewInfoStateFlow.value = null
            return
        }
        updateClipBoardHashCode()
        val clipBoardText = clipBoard
        if (clipBoardText != null) {
            val url = extractClipBoardUrl(clipBoardText)
            val link = url?.let { parseLink(it) }
            if (link != null) {
                if (activity is MainActivityV2) {
                    activity.launch {
                        QuickPreviewUtil.getPreviewInfoFlow(
                            activity,
                            link,
                            activity.lifecycle
                        ).collectIn(activity) {
                            mutablePreviewInfoStateFlow.value = it
                        }
                    }
                }
            } else {
                mutablePreviewInfoStateFlow.value = null
            }
        } else {
            mutablePreviewInfoStateFlow.value = null
        }
    }

    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}