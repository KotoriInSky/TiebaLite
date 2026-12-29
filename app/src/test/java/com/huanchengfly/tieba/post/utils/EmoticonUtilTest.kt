package com.huanchengfly.tieba.post.utils

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withAnnotation
import com.huanchengfly.tieba.post.utils.EmoticonUtil.emoticonString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EmoticonUtilTest {

    @Test
    fun `string without emoticon prefix takes fast path with no annotations`() {
        val raw = "Hello world, plain text with (parens) and #hashtag"
        val result = raw.emoticonString
        assertEquals(raw, result.text)
        assertTrue(result.getStringAnnotations(EmoticonUtil.INLINE_CONTENT_TAG, 0, result.length).isEmpty())
        assertTrue(result.getStringAnnotations("Emoticon", 0, result.length).isEmpty())
    }

    @Test
    fun `string with unmatched emoticon prefix returns plain annotated string`() {
        val raw = "Not an emoticon #() and #(a-b)"
        val result = raw.emoticonString
        assertEquals(raw, result.text)
        assertTrue(result.getStringAnnotations(EmoticonUtil.INLINE_CONTENT_TAG, 0, result.length).isEmpty())
        assertTrue(result.getStringAnnotations("Emoticon", 0, result.length).isEmpty())
    }

    @Test
    fun `annotated string without emoticon prefix returns same instance`() {
        val input = AnnotatedString("Plain annotated text")
        val result = input.emoticonString
        assertSame(input, result)
    }

    @OptIn(ExperimentalTextApi::class)
    @Test
    fun `annotated string already marked with Emoticon returns same instance`() {
        val input = buildAnnotatedString {
            withAnnotation("Emoticon", "true") {
                append("Already parsed #(滑稽)")
            }
        }
        val result = input.emoticonString
        assertSame(input, result)
    }

    @Test
    fun `registered emoticon gets inline annotation and unknown emoticon is skipped`() {
        EmoticonManager.registerEmoticon("image_emoticon_test_25", "测试滑稽")
        val raw = "hi #(测试滑稽) and #(unknown_xyz)!"
        val result = raw.emoticonString
        assertEquals(raw, result.text)

        val inlineAnnotations =
            result.getStringAnnotations(EmoticonUtil.INLINE_CONTENT_TAG, 0, result.length)
        assertEquals(1, inlineAnnotations.size)
        assertEquals("Emoticon#image_emoticon_test_25", inlineAnnotations[0].item)
        assertEquals(3, inlineAnnotations[0].start)
        assertEquals(10, inlineAnnotations[0].end)
        assertTrue(inlineAnnotations.none { it.item == "Emoticon#null" })
    }
}
