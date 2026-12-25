package com.huanchengfly.tieba.post.ui.page.chat

import android.content.Context
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import com.huanchengfly.tieba.post.utils.launchUrl
import com.huanchengfly.tieba.post.utils.toTiebaDirection
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/** A link from [start] until before [end] in a text */
internal data class ChatLink(val url: String, val start: Int, val end: Int)

// Only ASCII, because Chinese text often follows without a space. On Android \w would match it.
private val linkRegex = Regex(
    """(?:https?://|(?<![A-Za-z0-9_.@/-])(?=tieba\.baidu\.com/))[A-Za-z0-9_\-.~:/?#\[\]@!$&'()*+,;=%]+""",
    RegexOption.IGNORE_CASE
)

/** These belong to the sentence, or start an emoticon such as #(name). */
private const val NOT_AT_THE_END = ".,;:!?'\"()[]#"

internal fun findLinks(text: String): List<ChatLink> = linkRegex.findAll(text).mapNotNull {
    val link = it.value.trimEnd { char -> char in NOT_AT_THE_END }
    when {
        link.startsWith("tieba", ignoreCase = true) -> "https://$link"
        // Nothing but the protocol
        link.substringAfter("://", "").isEmpty() -> null
        else -> link
    }?.let { url -> ChatLink(url, it.range.first, it.range.first + link.length) }
}.toList()

/** The link at this [position] of the laid out text, or null next to it. */
internal fun List<ChatLink>.at(position: Offset, layout: TextLayoutResult): ChatLink? {
    val line = layout.getLineForVerticalPosition(position.y)
    if (position.x !in layout.getLineLeft(line)..layout.getLineRight(line)) return null
    val offset = layout.getOffsetForPosition(position)
    return find { offset in it.start..it.end }
}

/** Threads and forums open in the app. */
internal fun openChatLink(context: Context, navigator: DestinationsNavigator, url: String) {
    val direction = Uri.parse(url).toTiebaDirection()
    if (direction != null) navigator.navigate(direction) else launchUrl(context, navigator, url)
}
