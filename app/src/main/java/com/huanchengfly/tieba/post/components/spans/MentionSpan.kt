package com.huanchengfly.tieba.post.components.spans

import android.graphics.Canvas
import android.graphics.Paint
import android.text.style.ReplacementSpan
import androidx.annotation.ColorInt
import kotlin.math.ceil

/** Shows the name in the place of what the server wants to have for a mentioned user. */
class MentionSpan(name: String, @ColorInt private val color: Int) : ReplacementSpan() {
    private val label = "@$name"

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        // Without this a line with nothing else would have no height
        if (fm != null) paint.getFontMetricsInt(fm)
        return ceil(paint.measureText(label)).toInt()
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
        val textColor = paint.color
        paint.color = color
        canvas.drawText(label, x, y.toFloat(), paint)
        paint.color = textColor
    }
}
