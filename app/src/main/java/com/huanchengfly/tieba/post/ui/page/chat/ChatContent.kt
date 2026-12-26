package com.huanchengfly.tieba.post.ui.page.chat

import com.huanchengfly.tieba.post.ui.widgets.voiceUrlOf
import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What a private message contains. The format of its content depends on its type. */
@Immutable
sealed interface ChatContent {
    data class Text(val text: String) : ChatContent

    /**
     * Width and height are 0 if unknown. The [url] is empty if the server took the picture away.
     */
    data class Picture(
        val url: String,
        val originUrl: String,
        val width: Int,
        val height: Int,
    ) : ChatContent

    data class SharedThread(val threadId: Long, val title: String, val forumName: String) :
        ChatContent

    data class SharedForum(val forumName: String) : ChatContent

    /** The address is empty if the message does not say where the voice is. */
    data class Voice(val url: String = "", val durationMillis: Int = 0) : ChatContent
    data object Unsupported : ChatContent

    companion object {
        private const val TYPE_TEXT = 1
        private const val TYPE_PICTURE = 2
        private const val TYPE_VOICE = 3
        private const val TYPE_FACE = 4
        private const val TYPE_NOTICE = 6
        private const val TYPE_ARTICLE = 7
        private const val TYPE_EVENT = 11
        private const val TYPE_SHARED_THREAD = 32
        private const val TYPE_SHARED_FORUM = 33

        fun parse(type: Int, content: String): ChatContent {
            if (type == TYPE_TEXT) return Text(content)
            val json = content.parseJson()
            // Older messages have only the ID of the voice
            if (type == TYPE_VOICE) return json?.toVoice() ?: Voice(voiceUrl(content))
            if (json == null) return Unsupported
            return when (type) {
                TYPE_PICTURE -> json.toPicture()
                TYPE_FACE -> json.text("face_name")?.let(::Text)
                TYPE_NOTICE, TYPE_EVENT -> json.text("userMsg")?.let(::Text)
                TYPE_ARTICLE -> listOfNotNull(
                    json.text("title"), json.text("text"), json.text("url")
                ).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString("\n")) }

                TYPE_SHARED_THREAD -> json.number("tid", "id")?.let {
                    SharedThread(
                        threadId = it,
                        title = json.text("title").orEmpty(),
                        forumName = json.text("forum_name", "forumName").orEmpty()
                    )
                }

                TYPE_SHARED_FORUM -> json.text("forum_name", "forumName")?.let(::SharedForum)
                else -> null
            } ?: Unsupported
        }

        private fun JsonObject.toPicture(): Picture {
            val url = text("src", "big_src").orEmpty()
            val size = text("bsize")?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
            return Picture(
                url = url,
                originUrl = text("big_src") ?: url,
                width = size.getOrElse(0) { 0 },
                height = size.getOrElse(1) { 0 }
            )
        }

        /** The names differ between the servers. */
        internal fun JsonObject.toVoice(): Voice {
            val url = text("url", "voice_url", "src").orEmpty()
            val duration = number("during_time", "duration", "voice_time", "time") ?: 0
            return Voice(
                url = when {
                    url.startsWith("https://") || url.startsWith("http://") -> url
                    url.startsWith("//") -> "https:$url"
                    else -> voiceUrl(text("voice_md5", "voiceMd5", "md5").orEmpty())
                },
                durationMillis = when {
                    duration !in 1..MAX_VOICE_MILLIS -> 0
                    duration < MAX_VOICE_SECONDS -> duration * 1000
                    else -> duration
                }.toInt()
            )
        }

        /** Empty for what cannot be an ID. */
        private fun voiceUrl(id: String): String =
            if (VOICE_ID.matches(id)) voiceUrlOf(id) else ""

        private val VOICE_ID = Regex("[0-9A-Za-z_-]{32,64}")

        /** Some give the time in seconds, others in milliseconds. */
        private const val MAX_VOICE_SECONDS = 600
        private const val MAX_VOICE_MILLIS = MAX_VOICE_SECONDS * 1000

        /** Most formats wrap a single object in an array. */
        private fun String.parseJson(): JsonObject? {
            val element: JsonElement? = runCatching { Json.parseToJsonElement(this) }.getOrNull()
            return (if (element is JsonArray) element.firstOrNull() else element) as? JsonObject
        }

        private fun JsonObject.text(vararg names: String): String? = names.firstNotNullOfOrNull {
            (this[it] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)
        }

        private fun JsonObject.number(vararg names: String): Long? =
            names.firstNotNullOfOrNull { name ->
                val text = text(name) ?: return@firstNotNullOfOrNull null
                // The official app writes the time of a voice as 5.0
                (text.toLongOrNull() ?: text.toDoubleOrNull()?.toLong())?.takeIf { it != 0L }
            }
    }
}
