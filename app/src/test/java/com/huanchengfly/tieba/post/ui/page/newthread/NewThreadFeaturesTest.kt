package com.huanchengfly.tieba.post.ui.page.newthread

import com.huanchengfly.tieba.post.api.models.PublisherConfBean
import com.huanchengfly.tieba.post.api.models.VideoUploadBean
import com.huanchengfly.tieba.post.components.video.SelectedVideo
import com.huanchengfly.tieba.post.components.video.UploadVideoFailedException
import com.huanchengfly.tieba.post.components.video.UploadedVideo
import com.huanchengfly.tieba.post.components.video.computeChunkCount
import com.huanchengfly.tieba.post.components.video.parseVideoStatusResponse
import com.huanchengfly.tieba.post.components.video.resolveChunksToUpload
import com.huanchengfly.tieba.post.components.video.resolveCoverTimeUs
import com.huanchengfly.tieba.post.components.video.throwIfError
import com.huanchengfly.tieba.post.repository.NewThreadDraft
import com.huanchengfly.tieba.post.repository.SavedThreadDraft
import com.huanchengfly.tieba.post.repository.appendTopicTagIfMissing
import com.huanchengfly.tieba.post.repository.buildNewThreadExtJson
import com.huanchengfly.tieba.post.repository.decodeDraftBox
import com.huanchengfly.tieba.post.repository.encodeDraftBox
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewThreadFeaturesTest {
    @Test
    fun buildNewThreadExtJson_returnsEmptyForDefaultPlainThread() {
        assertEquals("", buildNewThreadExtJson())
        assertEquals("", buildNewThreadExtJson(scoreExtJson = "", isHide = 0, contentStatement = "   "))
    }

    @Test
    fun buildNewThreadExtJson_encodesVisibilityAndContentStatement() {
        val raw = buildNewThreadExtJson(isHide = 1, contentStatement = "内容由AI生成")
        val obj = Json.parseToJsonElement(raw).jsonObject
        assertEquals(1, obj["is_hide"]?.jsonPrimitive?.int)
        assertEquals("内容由AI生成", obj["content_statement"]?.jsonPrimitive?.content)
    }

    @Test
    fun buildNewThreadExtJson_mergesWithExistingScoreExtWithoutClobbering() {
        val scoreExt = """{"score_info":{"score_items":[],"score_level_limit":5},"is_hide":0,"need_follow_forum":0}"""
        val merged = buildNewThreadExtJson(
            scoreExtJson = scoreExt,
            isHide = 1,
            contentStatement = "个人观点，仅供参考"
        )
        val obj = Json.parseToJsonElement(merged).jsonObject
        assertTrue(obj["score_info"] is JsonObject)
        assertEquals(1, obj["is_hide"]?.jsonPrimitive?.int)
        assertEquals(0, obj["need_follow_forum"]?.jsonPrimitive?.int)
        assertEquals("个人观点，仅供参考", obj["content_statement"]?.jsonPrimitive?.content)
    }

    @Test
    fun appendTopicTagIfMissing_prependsOnceWithoutDuplicating() {
        assertEquals("正文", appendTopicTagIfMissing("正文", null))
        assertEquals("#贴吧日常#", appendTopicTagIfMissing("", "贴吧日常"))
        assertEquals("#贴吧日常#\n正文内容", appendTopicTagIfMissing("正文内容", "贴吧日常"))
        assertEquals(
            "看看 #贴吧日常# 怎么样",
            appendTopicTagIfMissing("看看 #贴吧日常# 怎么样", "贴吧日常")
        )
    }

    @Test
    fun uploadedVideoToContentTag_matchesOfficialMovideoFormat() {
        val uploaded = UploadedVideo(
            thumbId = "pic_abc123",
            videoMd5 = "0123456789abcdef0123456789abcdef",
            videoUrl = "https://vdse.bdstatic.com/test.mp4",
            width = 1080,
            height = 1920,
            durationSeconds = 27,
            fileSizeBytes = 4_194_304L,
        )
        assertEquals(
            "#(movideo,pic_abc123,1080,1920,0123456789abcdef0123456789abcdef,https://vdse.bdstatic.com/test.mp4,27,1080,1920,4194304,2)",
            uploaded.toContentTag()
        )
    }

    @Test
    fun videoChunkCalculationAndResolution_handlesEdgeCases() {
        assertEquals(1, computeChunkCount(1L, 524288))
        assertEquals(1, computeChunkCount(524288L, 524288))
        assertEquals(2, computeChunkCount(524289L, 524288))
        assertEquals(listOf(1, 2, 3), resolveChunksToUpload(emptyList(), 3))
        assertEquals(listOf(2, 4), resolveChunksToUpload(listOf(0, 2, 2, 4, 99), 4))
    }

    @Test
    fun parseVideoStatusResponse_extractsUploadIdChunksAndUrl() {
        val raw = """
            {
              "error_code": "0",
              "data": {
                "upload_id": "up_7788",
                "chunk_nolist": [2, 3],
                "video_url": ""
              }
            }
        """.trimIndent()
        val bean = Json { ignoreUnknownKeys = true }.decodeFromString<VideoUploadBean>(raw)
        bean.throwIfError()
        val parsed = parseVideoStatusResponse(bean)
        assertEquals("up_7788", parsed.uploadId)
        assertEquals(listOf(2, 3), parsed.chunkNoList)
        assertEquals("", parsed.videoUrl)
    }

    @Test(expected = UploadVideoFailedException::class)
    fun videoUploadBean_throwsOnNestedErrorObject() {
        val raw = """{"error":{"errno":223001,"usermsg":"视频格式不支持"}}"""
        val bean = Json { ignoreUnknownKeys = true }.decodeFromString<VideoUploadBean>(raw)
        bean.throwIfError()
    }

    @Test
    fun newThreadDraft_decodesLegacyJsonAndRoundTripsNewFields() {
        val legacy = NewThreadDraft.decode("""{"title":"旧标题","text":"旧正文"}""")
        assertNotNull(legacy)
        assertEquals("旧标题", legacy?.title)
        assertEquals("旧正文", legacy?.text)
        assertEquals(0, legacy?.isHide)
        assertFalse(legacy!!.isQuestion)

        val full = NewThreadDraft(
            title = "求助",
            text = "请问怎么配置？",
            topic = SelectedTopic(id = "1001", name = "新手提问"),
            isHide = 1,
            isRepostToDynamic = true,
            contentStatement = "个人观点，仅供参考",
            isQuestion = true,
            questionTag = SelectedQuestionTag(id = "t9", name = "教程", isCreated = true),
            video = SelectedVideo(
                uri = "content://media/video/1",
                displayName = "demo.mp4",
                durationSeconds = 12,
                width = 720,
                height = 1280,
                fileSizeBytes = 1024_000L,
                coverTimeMs = 8_000L,
            )
        )
        val roundTripped = NewThreadDraft.decode(full.encode())
        assertEquals(full, roundTripped)
        assertEquals(8_000L, roundTripped?.video?.coverTimeMs)
        assertFalse(full.isEmpty)
    }

    @Test
    fun selectedVideoDraft_decodesLegacyVideoWithoutCoverTimeMsAsZero() {
        val legacyWithVideo = """
            {
              "title": "旧视频草稿",
              "video": {
                "uri": "content://media/video/99",
                "displayName": "old.mp4",
                "durationSeconds": 20,
                "width": 1080,
                "height": 1920,
                "fileSizeBytes": 2048000
              }
            }
        """.trimIndent()
        val decoded = NewThreadDraft.decode(legacyWithVideo)
        assertNotNull(decoded?.video)
        assertEquals("content://media/video/99", decoded?.video?.uri)
        assertEquals(0L, decoded?.video?.coverTimeMs)
    }

    @Test
    fun resolveCoverTimeUs_convertsMillisToMicrosAndClampsBounds() {
        assertEquals(0L, resolveCoverTimeUs(-100L, durationMs = 15_000L))
        assertEquals(0L, resolveCoverTimeUs(0L, durationMs = 15_000L))
        assertEquals(8_000_000L, resolveCoverTimeUs(8_000L, durationMs = 15_000L))
        assertEquals(15_000_000L, resolveCoverTimeUs(25_000L, durationMs = 15_000L))
        assertEquals(4_500_000L, resolveCoverTimeUs(4_500L, durationMs = 0L))
    }

    @Test
    fun draftBox_sortsNewestFirstAndFiltersEmptyEntries() {
        val box = listOf(
            SavedThreadDraft("old", 1L, "测试", 1000L, NewThreadDraft(title = "旧草稿")),
            SavedThreadDraft("empty", 1L, "测试", 3000L, NewThreadDraft()),
            SavedThreadDraft("new", 2L, "安卓", 2000L, NewThreadDraft(title = "新草稿")),
        )
        val decoded = decodeDraftBox(encodeDraftBox(box))
        assertEquals(listOf("new", "old"), decoded.map { it.id })
    }

    @Test
    fun publisherConf_extractsStatementLabels() {
        val raw = """
            {
              "data": {
                "content_statement_list": [
                  {"title": "内容由AI生成"},
                  {"title": "虚构演绎，仅供娱乐"}
                ]
              }
            }
        """.trimIndent()
        val bean = Json { ignoreUnknownKeys = true }.decodeFromString<PublisherConfBean>(raw)
        assertEquals(
            listOf("内容由AI生成", "虚构演绎，仅供娱乐"),
            bean.extractContentStatements()
        )
    }
}
