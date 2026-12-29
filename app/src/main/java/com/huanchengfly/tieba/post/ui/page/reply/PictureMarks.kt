package com.huanchengfly.tieba.post.ui.page.reply

/**
 * The characters that stand for a picture in the text of an editor. They are for private use, so
 * nobody types them, and being a single one, no keyboard can delete half of a picture.
 */
private val MARKS = '\uED00'..'\uEDFF'

internal fun isPictureMark(char: Char): Boolean = char in MARKS

/**
 * Which picture each mark in the text of an editor stands for. A mark keeps its picture after it
 * was deleted, so cutting and pasting it or undoing the deletion brings the picture back.
 */
class PictureMarks {
    private val images = mutableMapOf<Char, String>()

    fun imageOf(mark: Char): String? = images[mark]

    /** The mark to put into [text] for the [image]. */
    fun markFor(image: String, text: CharSequence): Char {
        images.entries.firstOrNull { it.value == image }?.let { return it.key }
        val mark = MARKS.firstOrNull { it !in images } ?: MARKS.first { it !in text }
        images[mark] = image
        return mark
    }

    /** The [edited] picture takes the place of the [original]. */
    fun replace(original: String, edited: String) {
        images.entries.forEach { if (it.value == original) it.setValue(edited) }
    }

    /** The pictures in the order of the text. */
    fun imagesIn(text: CharSequence): List<String> = text.mapNotNull { images[it] }.distinct()

    fun toMap(): Map<Char, String> = images.toMap()
}

/** What to insert for the [marks], so that every picture has a line of its own. */
internal fun pictureLines(marks: List<Char>, before: Char?, after: Char?): String = buildString {
    if (before != null && before != '\n') append('\n')
    marks.joinTo(this, "\n")
    if (after != '\n') append('\n')
}

/** What to delete for the mark at [index], including the line that was only there for it. */
internal fun pictureRange(text: CharSequence, index: Int): IntRange {
    val startsLine = index == 0 || text[index - 1] == '\n'
    return when {
        startsLine && text.getOrNull(index + 1) == '\n' -> index..index + 1
        startsLine && index > 0 && index == text.lastIndex -> index - 1..index
        else -> index..index
    }
}

/** The text alone, for drafts, which do not keep the pictures, and for counting. */
internal fun withoutPictures(text: String): String {
    if (text.none(::isPictureMark)) return text
    val result = StringBuilder(text)
    while (true) {
        val index = result.indexOfFirst(::isPictureMark)
        if (index < 0) return result.toString()
        val range = pictureRange(result, index)
        result.delete(range.first, range.last + 1)
    }
}

/**
 * The text as the server expects it, with the uploaded pictures where their marks are.
 *
 * @param images the picture of each mark
 * @param tags the markup of each picture; marks of pictures without one are left out
 */
internal fun fillPictureMarks(
    text: String,
    images: Map<Char, String>,
    tags: Map<String, String>
): String {
    if (text.none(::isPictureMark)) return text
    val result = StringBuilder()
    var isAfterPicture = false
    text.forEach { char ->
        if (isPictureMark(char)) {
            val tag = tags[images[char]] ?: return@forEach
            if (result.isNotEmpty() && !result.endsWith('\n')) result.append('\n')
            result.append(tag)
            isAfterPicture = true
        } else {
            if (isAfterPicture && char != '\n') result.append('\n')
            result.append(char)
            isAfterPicture = false
        }
    }
    return result.trim('\n').toString()
}
