package com.huanchengfly.tieba.post.components.spans

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.style.ReplacementSpan
import androidx.annotation.ColorInt
import androidx.annotation.Px
import kotlin.math.max

/**
 * A picked picture in the text of an editor, cut to a square.
 *
 * @param preview null while it is loading, which already takes up the same space
 */
class PictureSpan(
    val image: String,
    val preview: Bitmap?,
    @Px private val size: Int,
    @Px private val margin: Int,
    @Px private val cornerRadius: Float,
    @ColorInt private val placeholderColor: Int,
) : ReplacementSpan() {
    private val picturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        if (preview == null) {
            color = placeholderColor
        } else {
            val scale = size / minOf(preview.width, preview.height).toFloat()
            shader = BitmapShader(preview, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(
                        (size - preview.width * scale) / 2,
                        (size - preview.height * scale) / 2
                    )
                })
            }
        }
    }
    private val bounds = RectF(0f, 0f, size.toFloat(), size.toFloat())

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        if (fm != null) {
            paint.getFontMetricsInt(fm)
            val descent = max(fm.descent, margin)
            fm.ascent = descent - size - 2 * margin
            fm.top = fm.ascent
            fm.descent = descent
            fm.bottom = descent
        }
        return size + margin
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        val descent = max(paint.fontMetricsInt.descent, margin)
        canvas.save()
        canvas.translate(x, (y + descent - margin - size).toFloat())
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, picturePaint)
        canvas.restore()
    }
}
