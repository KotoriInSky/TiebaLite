package com.huanchengfly.tieba.post.ui.page.reply

import android.graphics.Rect
import android.text.Editable
import android.text.Spanned
import android.text.TextWatcher
import android.widget.EditText
import androidx.annotation.ColorInt
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.asAndroidBitmap
import com.huanchengfly.tieba.post.components.spans.PictureSpan
import com.huanchengfly.tieba.post.ui.widgets.compose.PickedImagePreviews
import com.huanchengfly.tieba.post.ui.widgets.compose.preloadPickedImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The pictures within the text of [editText]. The text decides which pictures there are and in
 * which order, whether it was changed here or by typing, cutting, pasting or undoing.
 *
 * @param onImagesChange gets all pictures in their order after every change of them
 */
class InlinePictures(
    private val editText: EditText,
    private val marks: PictureMarks,
    private val scope: CoroutineScope,
    @ColorInt private val placeholderColor: Int,
    private val maxImages: Int,
    private val onImagesChange: (List<String>) -> Unit,
) : TextWatcher {
    private val density = editText.resources.displayMetrics.density
    private var images: List<String>? = null
    private var isChanging = false
    private val loading = mutableSetOf<String>()

    private val cursor: Int
        get() = max(0, max(editText.selectionStart, editText.selectionEnd))

    init {
        editText.addTextChangedListener(this)
    }

    /** Puts the [picked] pictures at the cursor. Selected text stays. */
    fun insert(picked: List<String>) = change { text ->
        val present = marks.imagesIn(text)
        val added = picked.distinct()
            .filter { it !in present }
            .take(max(0, maxImages - present.size))
        if (added.isNotEmpty()) insertAt(text, cursor, added)
    }

    fun moveToCursor(image: String) = change { text ->
        val index = indexOf(text, image)
        if (index < 0) return@change
        val range = pictureRange(text, index)
        val target = cursor
        // It is already there
        if (target in range.first..range.last + 1) return@change
        text.delete(range.first, range.last + 1)
        insertAt(text, if (target > range.last) target - range.count() else target, listOf(image))
    }

    fun remove(image: String) = change { text ->
        val index = indexOf(text, image)
        if (index < 0) return@change
        val range = pictureRange(text, index)
        text.delete(range.first, range.last + 1)
    }

    fun replace(original: String, edited: String) = change { marks.replace(original, edited) }

    private fun indexOf(text: CharSequence, image: String): Int =
        text.indexOfFirst { marks.imageOf(it) == image }

    private fun insertAt(text: Editable, position: Int, added: List<String>) {
        val after = text.getOrNull(position)
        val lines = pictureLines(
            marks = added.map { marks.markFor(it, text) },
            before = text.getOrNull(position - 1),
            after = after
        )
        text.insert(position, lines)
        // Typing goes on below the picture
        val end = position + lines.length + if (after == '\n') 1 else 0
        editText.setSelection(end)
        showLines(position, end)
    }

    /** Without the focus, the text view does not scroll to its cursor. */
    private fun showLines(start: Int, end: Int) {
        scope.launch {
            // The new lines have no place before the next layout
            repeat(2) { withFrameNanos { } }
            val layout = editText.layout ?: return@launch
            val length = layout.text.length
            val firstLine = layout.getLineForOffset(start.coerceAtMost(length))
            val lastLine = layout.getLineForOffset(end.coerceAtMost(length))
            editText.bringPointIntoView(end.coerceAtMost(length))
            val top = editText.totalPaddingTop - editText.scrollY
            editText.requestRectangleOnScreen(
                Rect(
                    0,
                    top + layout.getLineTop(firstLine),
                    editText.width,
                    top + layout.getLineBottom(lastLine)
                )
            )
        }
    }

    private inline fun change(block: (Editable) -> Unit) {
        val text = editText.text ?: return
        isChanging = true
        try {
            block(text)
            tidyUp(text)
        } finally {
            isChanging = false
        }
        val current = marks.imagesIn(text)
        if (current != images) {
            images = current
            onImagesChange(current)
        }
    }

    /** Leaves one mark for each picture and lets all of them show their picture. */
    private fun tidyUp(text: Editable) {
        val seen = mutableSetOf<String>()
        val unusable = text.indices.filter { index ->
            // Pasted twice, or from another editor
            isPictureMark(text[index]) && marks.imageOf(text[index])?.let(seen::add) != true
        }
        unusable.asReversed().forEach { text.delete(it, it + 1) }

        text.forEachIndexed { index, char ->
            val image = marks.imageOf(char) ?: return@forEachIndexed
            val spans = text.getSpans(index, index + 1, PictureSpan::class.java)
            val isShown = spans.singleOrNull()?.let {
                it.image == image && (it.preview != null || image in loading)
            }
            if (isShown != true) {
                spans.forEach(text::removeSpan)
                text.setSpan(
                    createSpan(image),
                    index,
                    index + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }

    private fun createSpan(image: String): PictureSpan {
        val preview = PickedImagePreviews.getCached(image)?.asAndroidBitmap()
        if (preview == null && loading.add(image)) {
            scope.launch {
                preloadPickedImage(editText.context, image)
                // Without a preview now, there is none, and the empty square stays
                if (PickedImagePreviews.getCached(image) != null) {
                    loading -= image
                    change { }
                }
            }
        }
        return PictureSpan(
            image = image,
            preview = preview,
            size = (SIZE_DP * density).roundToInt(),
            margin = (MARGIN_DP * density).roundToInt(),
            cornerRadius = CORNER_DP * density,
            placeholderColor = placeholderColor
        )
    }

    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

    override fun afterTextChanged(s: Editable?) {
        if (!isChanging) change { }
    }

    companion object {
        private const val SIZE_DP = 72
        private const val MARGIN_DP = 4
        private const val CORNER_DP = 6

        /** The height of a line with a picture. */
        const val LINE_HEIGHT_DP = SIZE_DP + 2 * MARGIN_DP
    }
}
