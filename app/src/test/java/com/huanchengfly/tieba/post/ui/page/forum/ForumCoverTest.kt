package com.huanchengfly.tieba.post.ui.page.forum

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.api.models.ForumHeadBean
import com.huanchengfly.tieba.post.api.models.protos.ThemeColorInfo
import com.huanchengfly.tieba.post.api.models.protos.ThemeElement
import com.huanchengfly.tieba.post.api.models.protos.frsPage.ForumInfo
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForumCoverTest {
    private val day = ThemeElement(
        common_color = "102030",
        light_color = "405060",
        pattern_image = "https://example.com/pattern.png",
        font_color = "0000FF"
    )

    private fun picture(json: String) = ForumHeadBean(Json.parseToJsonElement(json)).ownPicture()

    private fun cover(theme: ThemeColorInfo?) = ForumInfo(theme_color = theme).toForumCover()

    @Test
    fun `finds the picture the forum has chosen`() {
        val own = """{"type":1,"img_url":"https://example.com/own.jpg"}"""
        val ad = """{"type":3,"img_url":"https://example.com/ad.jpg"}"""
        // The mark is about the place, not about this picture
        assertEquals("https://example.com/own.jpg", picture("""{"is_ad":true,"head_imgs":[$own]}"""))
        assertEquals("https://example.com/own.jpg", picture("""{"head_imgs":[$ad,$own]}"""))
        assertEquals(
            "https://example.com/own.jpg",
            picture("""{"head_imgs":[{"type":"1","img_url":"https://example.com/own.jpg"}]}""")
        )
    }

    @Test
    fun `leaves out ads and default pictures`() {
        assertNull(picture("""{"head_imgs":[{"type":3,"img_url":"https://example.com/ad.jpg"}]}"""))
        assertNull(picture("""{"head_imgs":[{"type":2,"img_url":"https://example.com/any.jpg"}]}"""))
        assertNull(picture("""{"head_imgs":[{"type":1,"img_url":""}]}"""))
    }

    @Test
    fun `copes with answers without pictures`() {
        assertNull(picture("[]"))
        assertNull(picture("""{"head_imgs":null}"""))
        assertNull(ForumHeadBean().ownPicture())
    }

    @Test
    fun `reads the colors`() {
        val colors = cover(ThemeColorInfo(day = day))!!.day
        assertEquals(Color(0xFF405060), colors.start)
        assertEquals(Color(0xFF102030), colors.end)
        assertEquals("https://example.com/pattern.png", colors.pattern)
    }

    @Test
    fun `night colors fall back to the day`() {
        val onlyDay = cover(ThemeColorInfo(day = day))!!
        assertEquals(onlyDay.day, onlyDay.night)
        val dark = day.copy(common_color = "010203")
        assertEquals(Color(0xFF010203), cover(ThemeColorInfo(day = day, night = day, dark = dark))!!.night.end)
    }

    @Test
    fun `no cover without usable colors`() {
        assertNull(cover(null))
        assertNull(cover(ThemeColorInfo(day = day.copy(common_color = "red"))))
    }

    @Test
    fun `the bar is glass above an open header and solid above a closed one`() {
        assertEquals(0f, coverBarProgress(0f))
        assertEquals(0f, coverBarProgress(0.5f))
        assertEquals(1f, coverBarProgress(1f))
        assertEquals(0f, coverIconProgress(coverBarProgress(0.5f)))
        assertEquals(1f, coverIconProgress(coverBarProgress(1f)))
    }

    @Test
    fun `only one of the two names is visible at a time`() {
        assertEquals(1f, headerNameAlpha(0f))
        assertEquals(1f, barNameAlpha(1f))
        for (step in 0..10) {
            val progress = step / 10f
            assertEquals(0f, minOf(headerNameAlpha(progress), barNameAlpha(progress)))
        }
    }

    @Test
    fun `the header leaves room for the whole picture`() {
        // The bar and the header together are 16:9
        assertEquals(360f * 9 / 16, (coverHeaderHeight(360.dp, 80.dp) + 80.dp).value, 0.01f)
        assertEquals(480f * 9 / 16, (coverHeaderHeight(480.dp, 100.dp) + 100.dp).value, 0.01f)
    }

    @Test
    fun `the header stays usable on very narrow and wide screens`() {
        assertEquals(0.dp, coverHeaderHeight(100.dp, 80.dp))
        assertEquals(208.dp, coverHeaderHeight(1200.dp, 80.dp))
    }

    @Test
    fun `shows the points for the next level`() {
        assertEquals("1234/2000", levelScoreText(1234, 2000))
        assertEquals("1234", levelScoreText(1234, 0))
    }
}
