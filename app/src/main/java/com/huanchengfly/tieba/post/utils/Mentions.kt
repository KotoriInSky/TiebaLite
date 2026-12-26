package com.huanchengfly.tieba.post.utils

/** Someone who is mentioned, the way the official app writes it in a post. */
object Mentions {
    /** The picture tells the server who it is, and the name is what is shown. */
    val PATTERN = Regex("#\\(at, ([^,()\\s]+), ([^()\\n]+)\\)")

    /** Null for users the server could not find. */
    fun textOf(portrait: String, nickname: String, userName: String): String? {
        val id = portraitId(portrait)
        // A bracket in the name would end it too early
        val name = listOf(nickname, userName)
            .map { name -> name.filterNot { it in "()\n" }.trim() }
            .firstOrNull { it.isNotEmpty() }
        return if (id.isEmpty() || name == null) null else "#(at, $id, $name) "
    }

    /** Whether a change of the text was someone typing an @, given the values of a TextWatcher. */
    @JvmStatic
    fun isTyped(text: CharSequence, start: Int, before: Int, count: Int): Boolean =
        count == before + 1 && isAt(text.getOrNull(start + count - 1))

    /** Chinese keyboards have a wide one, too. */
    @JvmStatic
    fun isAt(char: Char?): Boolean = char == '@' || char == '\uFF20'

    /** Some servers send the whole address of the picture and not only its ID. */
    fun portraitId(portrait: String): String =
        portrait.substringBefore('?').substringAfterLast('/').trim()
}
