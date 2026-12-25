package com.huanchengfly.tieba.post.ui.page.reply

import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** How far the upload of a picked picture is. A picture that was not sent yet has no state. */
sealed interface ImageUpload {
    data object Uploading : ImageUpload

    data class Done(val result: UploadPictureResultBean) : ImageUpload

    data class Failed(val error: Throwable) : ImageUpload
}

/** The uploads by the address of the picture. */
typealias ImageUploads = PersistentMap<String, ImageUpload>

fun noImageUploads(): ImageUploads = persistentMapOf()

data class ImageUploadStep(val index: Int, val image: String, val upload: ImageUpload)

/**
 * Uploads the [images] one after another and stops at the first failure.
 * Pictures that are finished in [uploads] are not sent again, so a second attempt goes on where
 * the first one stopped.
 *
 * @return every change, ending with [ImageUpload.Done] for the last picture or [ImageUpload.Failed]
 */
fun uploadPictures(
    images: List<String>,
    uploads: Map<String, ImageUpload>,
    upload: suspend (image: String) -> UploadPictureResultBean
): Flow<ImageUploadStep> = flow {
    val finished = uploads.filterValues { it is ImageUpload.Done }.toMutableMap()
    images.forEachIndexed { index, image ->
        val done = finished[image] ?: run {
            emit(ImageUploadStep(index, image, ImageUpload.Uploading))
            try {
                ImageUpload.Done(upload(image))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                emit(ImageUploadStep(index, image, ImageUpload.Failed(e)))
                return@flow
            }
        }
        finished[image] = done
        emit(ImageUploadStep(index, image, done))
    }
}

/**
 * The pictures to draw while removed ones still shrink away: the [selected] ones in their order,
 * and the others of [shown] after the picture they followed.
 */
fun keepRemovedImages(shown: List<String>, selected: List<String>): List<String> {
    val result = selected.toMutableList()
    shown.forEachIndexed { index, image ->
        if (image !in selected) {
            result.add(if (index == 0) 0 else result.indexOf(shown[index - 1]) + 1, image)
        }
    }
    return result
}
