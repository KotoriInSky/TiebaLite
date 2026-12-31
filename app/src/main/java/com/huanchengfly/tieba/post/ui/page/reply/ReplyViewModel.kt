package com.huanchengfly.tieba.post.ui.page.reply

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Stable
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.components.ImageUploader
import com.huanchengfly.tieba.post.components.voice.RecordedVoice
import com.huanchengfly.tieba.post.components.voice.VoiceUploader
import com.huanchengfly.tieba.post.repository.AddPostRepository
import com.huanchengfly.tieba.post.repository.AddPostResult
import com.huanchengfly.tieba.post.ui.page.pictureeditor.replacePicture
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.SubmitFailure
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.toMediaUploadFailure
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.toPostSubmitFailure
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.toVoiceUploadFailure
import com.huanchengfly.tieba.post.utils.PostImageFile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import javax.inject.Inject

enum class ReplyPanelType {
    NONE,
    EMOJI,
    IMAGE,
    VIDEO,
    VOICE
}

@Stable
@HiltViewModel
class ReplyViewModel @Inject constructor() :
    BaseViewModel<ReplyUiIntent, ReplyPartialChange, ReplyUiState, ReplyUiEvent>() {
    /** Only the replies that are a floor of their own have pictures within their text. */
    val pictureMarks = PictureMarks()

    /** What was typed so far, for an editor that has to be created again. */
    var text = ""

    override fun createInitialState() = ReplyUiState()

    override fun createPartialChangeProducer(): PartialChangeProducer<ReplyUiIntent, ReplyPartialChange, ReplyUiState> =
        ReplyPartialChangeProducer

    override fun onCleared() {
        super.onCleared()
        uiState.value.voice?.delete()
    }

    override fun dispatchEvent(partialChange: ReplyPartialChange): UiEvent? = when (partialChange) {
        is ReplyPartialChange.Send.Success -> ReplyUiEvent.ReplySuccess(
            partialChange.threadId,
            partialChange.postId,
            partialChange.expInc
        )

        is ReplyPartialChange.UploadImages.Success -> ReplyUiEvent.UploadSuccess(partialChange.resultList)

        else -> null
    }

    private object ReplyPartialChangeProducer :
        PartialChangeProducer<ReplyUiIntent, ReplyPartialChange, ReplyUiState> {
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun toPartialChangeFlow(intentFlow: Flow<ReplyUiIntent>): Flow<ReplyPartialChange> =
            merge(
                // Without a buffer, a running request would hold back every other intent
                intentFlow.filterIsInstance<ReplyUiIntent.UploadImages>()
                    .buffer()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<ReplyUiIntent.Send>()
                    .buffer()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<ReplyUiIntent.SwitchPanel>()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<ReplyUiIntent.AddImage>()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<ReplyUiIntent.SetImages>()
                    .flatMapConcat { flowOf(ReplyPartialChange.SetImages(it.imageUris)) },
                intentFlow.filterIsInstance<ReplyUiIntent.RemoveImage>()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<ReplyUiIntent.ReplaceImage>()
                    .flatMapConcat {
                        flowOf(ReplyPartialChange.ReplaceImage(it.original, it.edited))
                    },
                intentFlow.filterIsInstance<ReplyUiIntent.ToggleIsOriginImage>()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<ReplyUiIntent.SetVoice>()
                    .flatMapConcat { flowOf(ReplyPartialChange.SetVoice(it.voice)) },
                intentFlow.filterIsInstance<ReplyUiIntent.DismissFailure>()
                    .map { ReplyPartialChange.DismissFailure },
            )

        private fun ReplyUiIntent.Send.producePartialChange(): Flow<ReplyPartialChange.Send> =
            flow {
                emit(ReplyPartialChange.Send.Start)
                val uploadedVoice = catching { voice?.let { VoiceUploader.upload(it) } }.getOrElse {
                    Log.i("ReplyViewModel", "voice upload failure: ${it.message}")
                    emit(ReplyPartialChange.Send.Failure(it.toVoiceUploadFailure()))
                    return@flow
                }
                val result = catching {
                    AddPostRepository.addPost(
                        content,
                        forumId,
                        forumName,
                        threadId,
                        tbs,
                        postId = postId,
                        subPostId = subPostId,
                        replyUserId = replyUserId,
                        voice = uploadedVoice
                    ).first()
                }
                emit(
                    result.fold(
                        onSuccess = {
                            when (it) {
                                is AddPostResult.Posted -> ReplyPartialChange.Send.Success(
                                    threadId = it.threadId,
                                    postId = it.postId,
                                    expInc = it.expInc
                                )

                                is AddPostResult.VerificationRequired ->
                                    ReplyPartialChange.Send.Failure(SubmitFailure.VerificationRequired)

                                is AddPostResult.NotLoggedIn ->
                                    ReplyPartialChange.Send.Failure(
                                        SubmitFailure.NotLoggedIn(it.code, it.message)
                                    )

                                is AddPostResult.Rejected ->
                                    ReplyPartialChange.Send.Failure(
                                        SubmitFailure.Rejected(it.code, it.message)
                                    )

                                is AddPostResult.Unconfirmed ->
                                    ReplyPartialChange.Send.Failure(
                                        SubmitFailure.Unconfirmed(it.message)
                                    )
                            }
                        },
                        onFailure = {
                            Log.i("ReplyViewModel", "failure: ${it.message}")
                            it.printStackTrace()
                            ReplyPartialChange.Send.Failure(it.toPostSubmitFailure())
                        }
                    )
                )
            }

        private fun ReplyUiIntent.UploadImages.producePartialChange(): Flow<ReplyPartialChange.UploadImages> =
            flow {
                emit(ReplyPartialChange.UploadImages.Start)
                val results = mutableListOf<UploadPictureResultBean>()
                var uploadFailure: SubmitFailure? = null
                uploadPictures(imageUris, uploads) { uploadImage(it) }.collect { step ->
                    emit(ReplyPartialChange.UploadImages.Progress(step.image, step.upload))
                    when (step.upload) {
                        is ImageUpload.Done -> results += step.upload.result
                        is ImageUpload.Failed -> {
                            step.upload.error.printStackTrace()
                            uploadFailure = step.upload.error.toMediaUploadFailure(
                                imageNumber = step.index + 1,
                                isScoreItem = false
                            )
                        }

                        ImageUpload.Uploading -> {}
                    }
                }
                val failure = uploadFailure
                if (failure != null) {
                    emit(ReplyPartialChange.UploadImages.Failure(failure))
                } else {
                    emit(ReplyPartialChange.UploadImages.Success(results))
                }
            }

        private suspend fun ReplyUiIntent.UploadImages.uploadImage(uri: String): UploadPictureResultBean {
            val image = PostImageFile.create(App.INSTANCE, Uri.parse(uri), isOriginImage)
            return try {
                ImageUploader(forumName)
                    .uploadSinglePicture(image.file.path, image.uploadAsOrigin)
            } finally {
                image.file.delete()
            }
        }

        private inline fun <T> catching(block: () -> T): Result<T> =
            runCatching(block).onFailure { if (it is CancellationException) throw it }

        private fun ReplyUiIntent.SwitchPanel.producePartialChange() =
            flowOf(ReplyPartialChange.SwitchPanel(panelType))

        private fun ReplyUiIntent.AddImage.producePartialChange() =
            flowOf(ReplyPartialChange.AddImage(imageUris))

        private fun ReplyUiIntent.RemoveImage.producePartialChange() =
            flowOf(ReplyPartialChange.RemoveImage(imageIndex))

        private fun ReplyUiIntent.ToggleIsOriginImage.producePartialChange() =
            flowOf(ReplyPartialChange.ToggleIsOriginImage(isOriginImage))
    }
}

sealed interface ReplyUiIntent : UiIntent {
    data class UploadImages(
        val forumName: String,
        val imageUris: List<String>,
        val isOriginImage: Boolean,
        /** The results of an earlier attempt. */
        val uploads: ImageUploads = noImageUploads(),
    ) : ReplyUiIntent

    data class Send(
        val content: String,
        val forumId: Long,
        val forumName: String,
        val threadId: Long,
        val tbs: String,
        val postId: Long? = null,
        val subPostId: Long? = null,
        val replyUserId: Long? = null,
        val voice: RecordedVoice? = null,
    ) : ReplyUiIntent

    data class SetVoice(val voice: RecordedVoice?) : ReplyUiIntent

    data class SwitchPanel(val panelType: ReplyPanelType) : ReplyUiIntent

    data class AddImage(val imageUris: List<String>) : ReplyUiIntent

    /** The pictures as they are in the text now. */
    data class SetImages(val imageUris: List<String>) : ReplyUiIntent

    data class RemoveImage(val imageIndex: Int) : ReplyUiIntent

    data class ReplaceImage(val original: String, val edited: String) : ReplyUiIntent

    data class ToggleIsOriginImage(val isOriginImage: Boolean) : ReplyUiIntent

    data object DismissFailure : ReplyUiIntent
}

sealed interface ReplyPartialChange : PartialChange<ReplyUiState> {
    sealed class UploadImages : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState = when (this) {
            is Start -> oldState.copy(isUploading = true, failure = null)
            is Progress -> oldState.copy(uploads = oldState.uploads.put(image, upload))
            is Success -> oldState.copy(
                isUploading = false,
                uploadImageResultList = resultList.toImmutableList()
            )

            is Failure -> oldState.copy(isUploading = false, failure = failure)
        }

        object Start : UploadImages()

        data class Progress(val image: String, val upload: ImageUpload) : UploadImages()

        data class Success(val resultList: List<UploadPictureResultBean>) : UploadImages()

        data class Failure(val failure: SubmitFailure) : UploadImages()
    }

    sealed class Send : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState {
            return when (this) {
                is Start -> oldState.copy(isSending = true, failure = null)
                is Success -> oldState.copy(isSending = false, replySuccess = true)
                is Failure -> oldState.copy(
                    isSending = false,
                    replySuccess = false,
                    failure = failure
                )
            }
        }

        object Start : Send()

        data class Success(
            val threadId: String,
            val postId: String,
            val expInc: String
        ) : Send()

        data class Failure(val failure: SubmitFailure) : Send()
    }

    data class SwitchPanel(val panelType: ReplyPanelType) : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState =
            oldState.copy(replyPanelType = panelType)
    }

    data class AddImage(val imageUris: List<String>) : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState =
            oldState.copy(
                selectedImageList = (oldState.selectedImageList + imageUris)
                    .distinct()
                    .take(ReplyUiState.MAX_IMAGES)
                    .toImmutableList()
            )
    }

    data class SetImages(val imageUris: List<String>) : ReplyPartialChange {
        // The uploads stay: a deleted picture can come back by pasting it
        override fun reduce(oldState: ReplyUiState): ReplyUiState =
            oldState.copy(selectedImageList = imageUris.toImmutableList())
    }

    data class RemoveImage(val imageIndex: Int) : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState =
            oldState.selectedImageList.getOrNull(imageIndex)?.let { image ->
                oldState.copy(
                    selectedImageList = (oldState.selectedImageList - image).toImmutableList(),
                    uploads = oldState.uploads.remove(image)
                )
            } ?: oldState
    }

    data class ReplaceImage(val original: String, val edited: String) : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState = oldState.copy(
            selectedImageList = oldState.selectedImageList
                .replacePicture(original, edited)
                .toImmutableList(),
            uploads = oldState.uploads.remove(original)
        )
    }

    data class SetVoice(val voice: RecordedVoice?) : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState = oldState.copy(voice = voice)
    }

    data class ToggleIsOriginImage(val isOriginImage: Boolean) : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState =
            oldState.copy(isOriginImage = isOriginImage, uploads = noImageUploads())
    }

    data object DismissFailure : ReplyPartialChange {
        override fun reduce(oldState: ReplyUiState): ReplyUiState =
            oldState.copy(failure = null)
    }
}

data class ReplyUiState(
    val isSending: Boolean = false,
    val replySuccess: Boolean = false,
    val replyPanelType: ReplyPanelType = ReplyPanelType.NONE,
    val failure: SubmitFailure? = null,

    val isUploading: Boolean = false,
    val isOriginImage: Boolean = false,
    val selectedImageList: ImmutableList<String> = persistentListOf(),
    val uploads: ImageUploads = noImageUploads(),
    val uploadImageResultList: ImmutableList<UploadPictureResultBean> = persistentListOf(),
    val voice: RecordedVoice? = null,
) : UiState {
    companion object {
        const val MAX_IMAGES = 9
    }
}

sealed interface ReplyUiEvent : UiEvent {
    data class UploadSuccess(val resultList: List<UploadPictureResultBean>) : ReplyUiEvent

    data class ReplySuccess(
        val threadId: String,
        val postId: String,
        val expInc: String
    ) : ReplyUiEvent
}
