package com.huanchengfly.tieba.post.ui.page.reply

import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ImageUploadTest {
    private fun result(image: String) =
        UploadPictureResultBean(errorCode = "0", errorMsg = "", chunkNo = "1", picId = "id-$image")

    private fun upload(
        images: List<String>,
        uploads: Map<String, ImageUpload> = emptyMap(),
        failing: String? = null
    ): Pair<List<ImageUploadStep>, List<String>> = runBlocking {
        val sent = mutableListOf<String>()
        uploadPictures(images, uploads) {
            sent += it
            if (it == failing) throw IOException("offline")
            result(it)
        }.toList() to sent
    }

    @Test
    fun reportsEachPicture() {
        val (steps, sent) = upload(listOf("a", "b"))
        assertEquals(listOf("a", "b"), sent)
        assertEquals(
            listOf(
                ImageUploadStep(0, "a", ImageUpload.Uploading),
                ImageUploadStep(0, "a", ImageUpload.Done(result("a"))),
                ImageUploadStep(1, "b", ImageUpload.Uploading),
                ImageUploadStep(1, "b", ImageUpload.Done(result("b"))),
            ),
            steps
        )
    }

    @Test
    fun stopsAtTheFirstFailure() {
        val (steps, sent) = upload(listOf("a", "b", "c"), failing = "b")
        assertEquals(listOf("a", "b"), sent)
        assertEquals("b", steps.last().image)
        assertTrue(steps.last().upload is ImageUpload.Failed)
    }

    @Test
    fun secondAttemptGoesOnAfterTheFinishedPictures() {
        val (firstSteps, _) = upload(listOf("a", "b", "c"), failing = "b")
        val uploads = firstSteps.associate { it.image to it.upload }
        val (steps, sent) = upload(listOf("a", "b", "c"), uploads)
        assertEquals(listOf("b", "c"), sent)
        assertEquals(
            listOf("id-a", "id-b", "id-c"),
            steps.mapNotNull { (it.upload as? ImageUpload.Done)?.result?.picId }
        )
    }

    @Test
    fun samePictureIsSentOnce() {
        val (steps, sent) = upload(listOf("a", "a"))
        assertEquals(listOf("a"), sent)
        assertEquals(listOf(0, 1), steps.filter { it.upload is ImageUpload.Done }.map { it.index })
    }

    @Test
    fun removedPicturesKeepTheirPlace() {
        assertEquals(listOf("a", "b", "c"), keepRemovedImages(listOf("a", "b", "c"), listOf("a", "c")))
        assertEquals(listOf("a", "b", "c"), keepRemovedImages(listOf("a", "b", "c"), listOf("c")))
        assertEquals(listOf("a", "b"), keepRemovedImages(listOf("a", "b"), emptyList()))
        assertEquals(
            listOf("a", "b", "c", "d"),
            keepRemovedImages(listOf("a", "b", "c"), listOf("a", "c", "d"))
        )
    }

    @Test
    fun newPicturesAreAppended() {
        assertEquals(listOf("a", "b"), keepRemovedImages(listOf("a"), listOf("a", "b")))
        assertEquals(listOf("a"), keepRemovedImages(emptyList(), listOf("a")))
    }

    @Test
    fun removingForgetsOnlyThatUpload() {
        val done = ImageUpload.Done(result("a"))
        val state = ReplyUiState()
            .let { ReplyPartialChange.AddImage(listOf("a", "b")).reduce(it) }
            .let { ReplyPartialChange.UploadImages.Progress("a", done).reduce(it) }
            .let { ReplyPartialChange.UploadImages.Progress("b", ImageUpload.Uploading).reduce(it) }
        assertEquals(mapOf("a" to done), ReplyPartialChange.RemoveImage(1).reduce(state).uploads)
        // The size of the pictures changes, so they have to be sent again
        assertTrue(ReplyPartialChange.ToggleIsOriginImage(true).reduce(state).uploads.isEmpty())
    }

    @Test
    fun picksAreLimitedAndUnique() {
        val state = ReplyPartialChange.AddImage(listOf("1", "1") + (2..12).map { "$it" })
            .reduce(ReplyUiState())
        assertEquals((1..9).map { "$it" }, state.selectedImageList)
    }
}
