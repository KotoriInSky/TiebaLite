package com.huanchengfly.tieba.post.ui.page.newthread

import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorCode
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.components.ImageUploader
import com.huanchengfly.tieba.post.components.voice.RecordedVoice
import com.huanchengfly.tieba.post.components.voice.VoiceUploader
import com.huanchengfly.tieba.post.repository.ForumSection
import com.huanchengfly.tieba.post.repository.ForumSectionRepository
import com.huanchengfly.tieba.post.repository.NewThreadDraft
import com.huanchengfly.tieba.post.repository.NewThreadDraftRepository
import com.huanchengfly.tieba.post.repository.NewThreadRepository
import com.huanchengfly.tieba.post.repository.NewThreadResult
import com.huanchengfly.tieba.post.repository.buildPostContent
import com.huanchengfly.tieba.post.repository.toContentTag
import com.huanchengfly.tieba.post.ui.page.pictureeditor.replacePicture
import com.huanchengfly.tieba.post.ui.page.reply.ImageUpload
import com.huanchengfly.tieba.post.ui.page.reply.ImageUploads
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPanelType
import com.huanchengfly.tieba.post.ui.page.reply.noImageUploads
import com.huanchengfly.tieba.post.ui.page.reply.uploadPictures
import com.huanchengfly.tieba.post.utils.PostImageFile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import javax.inject.Inject

@Stable
@HiltViewModel
class NewThreadViewModel @Inject constructor() :
    BaseViewModel<NewThreadUiIntent, NewThreadPartialChange, NewThreadUiState, UiEvent>() {
    var title by mutableStateOf("")
        private set
    var text by mutableStateOf("")
        private set

    var poll by mutableStateOf<NewPoll?>(null)
        private set

    var score by mutableStateOf<NewScore?>(null)
        private set

    /** The sections that can be chosen; empty if the forum has none. */
    var sections by mutableStateOf<ImmutableList<ForumSection>>(persistentListOf())
        private set

    var section by mutableStateOf<ForumSection?>(null)
        private set

    /** Changes when [text] was replaced by something other than typing. */
    var textRevision by mutableIntStateOf(0)
        private set

    private var forumId = 0L
    private var saveDraftJob: Job? = null

    // Set at once on the first tap: a second tap must never create a second thread
    @Volatile
    private var submitLocked = false

    @Volatile
    private var posted = false

    override fun createInitialState() = NewThreadUiState()

    override fun createPartialChangeProducer(): PartialChangeProducer<NewThreadUiIntent, NewThreadPartialChange, NewThreadUiState> =
        NewThreadPartialChangeProducer

    override fun dispatchEvent(partialChange: NewThreadPartialChange): UiEvent? {
        when (partialChange) {
            is NewThreadPartialChange.Submit.Success -> {
                posted = true
                saveDraftJob?.cancel()
                NewThreadDraftRepository.delete(forumId)
            }

            is NewThreadPartialChange.Submit.Failure -> submitLocked = false
            else -> {}
        }
        return null
    }

    fun init(forumId: Long) {
        if (initialized) return
        initialized = true
        this.forumId = forumId
        sections = ForumSectionRepository.getPostSections(forumId).toImmutableList()
        section = ForumSectionRepository.getOpenSection(forumId)?.takeIf { it in sections }
        viewModelScope.launch {
            val draft = NewThreadDraftRepository.load(forumId) ?: return@launch
            if (title.isEmpty() && text.isEmpty() && poll == null && score == null) {
                title = draft.title
                text = draft.text
                poll = draft.poll
                score = draft.score
                textRevision++
            }
        }
    }

    fun onTitleChange(value: String) {
        title = value.replace("\n", "")
        scheduleSaveDraft()
    }

    fun onTextChange(value: String) {
        if (value == text) return
        text = value
        scheduleSaveDraft()
    }

    fun onPollChange(value: NewPoll?) {
        poll = value
        scheduleSaveDraft()
    }

    fun onScoreChange(value: NewScore?) {
        score = value?.takeUnless { it.isEmpty }
        scheduleSaveDraft()
    }

    fun onSectionChange(value: ForumSection?) {
        section = value
    }

    fun submit(forumName: String, tbs: String?) {
        if (submitLocked) return
        submitLocked = true
        val state = uiState.value
        send(
            NewThreadUiIntent.Submit(
                title = title.trim(),
                text = text,
                poll = poll,
                score = score,
                section = section,
                forumId = forumId,
                forumName = forumName,
                tbs = tbs,
                imageUris = state.selectedImages,
                voice = state.voice,
                isOriginImage = state.isOriginImage,
                // Rating items use another cut of the picture
                uploads = if (score == null) state.uploads else noImageUploads()
            )
        )
    }

    private fun scheduleSaveDraft() {
        saveDraftJob?.cancel()
        saveDraftJob = viewModelScope.launch {
            delay(500)
            saveDraft()
        }
    }

    private fun saveDraft() {
        if (initialized && !posted) {
            NewThreadDraftRepository.save(forumId, NewThreadDraft(title, text, poll, score))
        }
    }

    override fun onCleared() {
        // Leaving cancels the delayed save
        if (saveDraftJob != null) saveDraft()
        uiState.value.voice?.delete()
        super.onCleared()
    }

    private object NewThreadPartialChangeProducer :
        PartialChangeProducer<NewThreadUiIntent, NewThreadPartialChange, NewThreadUiState> {
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun toPartialChangeFlow(intentFlow: Flow<NewThreadUiIntent>): Flow<NewThreadPartialChange> =
            merge(
                // Without a buffer, a running request would hold back every other intent
                intentFlow.filterIsInstance<NewThreadUiIntent.Submit>()
                    .buffer()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<NewThreadUiIntent.SwitchPanel>()
                    .map { NewThreadPartialChange.SwitchPanel(it.panelType) },
                intentFlow.filterIsInstance<NewThreadUiIntent.AddImages>()
                    .map { NewThreadPartialChange.AddImages(it.imageUris) },
                intentFlow.filterIsInstance<NewThreadUiIntent.RemoveImage>()
                    .map { NewThreadPartialChange.RemoveImage(it.index) },
                intentFlow.filterIsInstance<NewThreadUiIntent.ReplaceImage>()
                    .map { NewThreadPartialChange.ReplaceImage(it.original, it.edited) },
                intentFlow.filterIsInstance<NewThreadUiIntent.SetOriginImage>()
                    .map { NewThreadPartialChange.SetOriginImage(it.isOriginImage) },
                intentFlow.filterIsInstance<NewThreadUiIntent.SetVoice>()
                    .map { NewThreadPartialChange.SetVoice(it.voice) },
                intentFlow.filterIsInstance<NewThreadUiIntent.DismissFailure>()
                    .map { NewThreadPartialChange.DismissFailure },
            )

        private fun NewThreadUiIntent.Submit.producePartialChange(): Flow<NewThreadPartialChange.Submit> =
            flow {
                val images = mutableListOf<UploadPictureResultBean>()
                // A rating thread has one picture for each item and none in its text
                val uris = score?.items?.map { it.imageUri.orEmpty() } ?: imageUris
                var uploadFailure: SubmitFailure? = null
                uploadPictures(uris, uploads) { uploadImage(it) }.collect { (index, uri, upload) ->
                    if (score == null) emit(NewThreadPartialChange.Submit.ImageProgress(uri, upload))
                    when (upload) {
                        ImageUpload.Uploading ->
                            emit(NewThreadPartialChange.Submit.UploadingImage(index + 1, uris.size))

                        is ImageUpload.Done -> images += upload.result
                        is ImageUpload.Failed -> uploadFailure =
                            SubmitFailure.UploadFailed(index + 1, upload.error.getErrorMessage())
                    }
                }
                uploadFailure?.let {
                    emit(NewThreadPartialChange.Submit.Failure(it))
                    return@flow
                }

                emit(NewThreadPartialChange.Submit.Posting)
                // Nothing has been posted if this fails
                val uploadedVoice = catching { voice?.let { VoiceUploader.upload(it) } }.getOrElse {
                    emit(
                        NewThreadPartialChange.Submit.Failure(
                            SubmitFailure.VoiceUploadFailed(it.getErrorMessage())
                        )
                    )
                    return@flow
                }
                val content = if (score != null) {
                    buildPostContent(text, emptyList())
                } else {
                    buildPostContent(
                        text,
                        images.map { it.toContentTag() } + listOfNotNull(poll?.toContentTag())
                    )
                }
                val ext = score?.toExt(images).orEmpty()
                val result = catching {
                    NewThreadRepository
                        .addThread(
                            title, content, forumId, forumName, tbs, ext, section, uploadedVoice
                        )
                        .first()
                }
                emit(
                    result.fold(
                        onSuccess = {
                            when (it) {
                                is NewThreadResult.Posted ->
                                    NewThreadPartialChange.Submit.Success(it.threadId, it.message)

                                is NewThreadResult.VerificationRequired ->
                                    NewThreadPartialChange.Submit.Failure(SubmitFailure.VerificationRequired)

                                is NewThreadResult.Unconfirmed ->
                                    NewThreadPartialChange.Submit.Failure(
                                        SubmitFailure.Unconfirmed(it.message)
                                    )
                            }
                        },
                        onFailure = {
                            NewThreadPartialChange.Submit.Failure(
                                if (NewThreadRepository.isDefiniteFailure(it)) {
                                    SubmitFailure.Rejected(it.getErrorCode(), it.getErrorMessage())
                                } else {
                                    SubmitFailure.Unconfirmed(it.getErrorMessage())
                                }
                            )
                        }
                    )
                )
            }

        private suspend fun NewThreadUiIntent.Submit.uploadImage(uri: String): UploadPictureResultBean {
            val image = if (score != null) {
                PostImageFile.createSquare(App.INSTANCE, Uri.parse(uri))
            } else {
                PostImageFile.create(App.INSTANCE, Uri.parse(uri), isOriginImage)
            }
            return try {
                ImageUploader(forumName)
                    .uploadSinglePicture(image.file.path, image.uploadAsOrigin)
            } finally {
                image.file.delete()
            }
        }

        private inline fun <T> catching(block: () -> T): Result<T> =
            runCatching(block).onFailure { if (it is CancellationException) throw it }
    }
}

sealed interface NewThreadUiIntent : UiIntent {
    data class Submit(
        val title: String,
        val text: String,
        val poll: NewPoll?,
        val score: NewScore?,
        val section: ForumSection?,
        val forumId: Long,
        val forumName: String,
        val tbs: String?,
        val imageUris: List<String>,
        val voice: RecordedVoice?,
        val isOriginImage: Boolean,
        /** The results of an earlier attempt. */
        val uploads: ImageUploads,
    ) : NewThreadUiIntent {
        // Intents are logged: keep tbs and the text out of the log
        override fun toString() = "Submit(forumId=$forumId, images=${imageUris.size})"
    }

    data class SwitchPanel(val panelType: ReplyPanelType) : NewThreadUiIntent

    data class AddImages(val imageUris: List<String>) : NewThreadUiIntent

    data class RemoveImage(val index: Int) : NewThreadUiIntent

    data class ReplaceImage(val original: String, val edited: String) : NewThreadUiIntent

    data class SetOriginImage(val isOriginImage: Boolean) : NewThreadUiIntent

    data class SetVoice(val voice: RecordedVoice?) : NewThreadUiIntent

    data object DismissFailure : NewThreadUiIntent
}

sealed interface SubmitFailure {
    data class UploadFailed(val imageNumber: Int, val message: String) : SubmitFailure

    data class VoiceUploadFailed(val message: String) : SubmitFailure

    /** The server refused the thread. */
    data class Rejected(val code: Int, val message: String) : SubmitFailure

    data object VerificationRequired : SubmitFailure

    /** The thread may have been created. */
    data class Unconfirmed(val message: String) : SubmitFailure
}

sealed interface NewThreadPartialChange : PartialChange<NewThreadUiState> {
    sealed interface Submit : NewThreadPartialChange {
        data class UploadingImage(val current: Int, val total: Int) : Submit {
            override fun reduce(oldState: NewThreadUiState) = oldState.copy(
                isSubmitting = true,
                uploadingImage = current,
                failure = null
            )
        }

        data class ImageProgress(val image: String, val upload: ImageUpload) : Submit {
            override fun reduce(oldState: NewThreadUiState) =
                oldState.copy(uploads = oldState.uploads.put(image, upload))
        }

        data object Posting : Submit {
            override fun reduce(oldState: NewThreadUiState) = oldState.copy(
                isSubmitting = true,
                uploadingImage = 0,
                failure = null
            )
        }

        data class Success(val threadId: Long, val message: String) : Submit {
            override fun reduce(oldState: NewThreadUiState) = oldState.copy(
                postedThreadId = threadId,
                postedMessage = message
            )
        }

        data class Failure(val failure: SubmitFailure) : Submit {
            override fun reduce(oldState: NewThreadUiState) = oldState.copy(
                isSubmitting = false,
                uploadingImage = 0,
                failure = failure
            )
        }
    }

    data class SwitchPanel(val panelType: ReplyPanelType) : NewThreadPartialChange {
        override fun reduce(oldState: NewThreadUiState) = oldState.copy(panelType = panelType)
    }

    data class AddImages(val imageUris: List<String>) : NewThreadPartialChange {
        override fun reduce(oldState: NewThreadUiState) = oldState.copy(
            selectedImages = (oldState.selectedImages + imageUris)
                .distinct()
                .take(NewThreadUiState.MAX_IMAGES)
                .toImmutableList()
        )
    }

    data class RemoveImage(val index: Int) : NewThreadPartialChange {
        override fun reduce(oldState: NewThreadUiState) = oldState.copy(
            selectedImages = oldState.selectedImages
                .filterIndexed { index, _ -> index != this.index }
                .toImmutableList(),
            uploads = oldState.selectedImages.getOrNull(index)
                ?.let { oldState.uploads.remove(it) } ?: oldState.uploads
        )
    }

    data class ReplaceImage(val original: String, val edited: String) : NewThreadPartialChange {
        override fun reduce(oldState: NewThreadUiState) = oldState.copy(
            selectedImages = oldState.selectedImages
                .replacePicture(original, edited)
                .toImmutableList(),
            uploads = oldState.uploads.remove(original)
        )
    }

    data class SetOriginImage(val isOriginImage: Boolean) : NewThreadPartialChange {
        override fun reduce(oldState: NewThreadUiState) =
            oldState.copy(isOriginImage = isOriginImage, uploads = noImageUploads())
    }

    data class SetVoice(val voice: RecordedVoice?) : NewThreadPartialChange {
        override fun reduce(oldState: NewThreadUiState) = oldState.copy(voice = voice)
    }

    data object DismissFailure : NewThreadPartialChange {
        override fun reduce(oldState: NewThreadUiState) = oldState.copy(failure = null)
    }
}

data class NewThreadUiState(
    val isSubmitting: Boolean = false,
    /** Number of the image being uploaded, or 0. */
    val uploadingImage: Int = 0,
    val failure: SubmitFailure? = null,
    val postedThreadId: Long? = null,
    val postedMessage: String = "",

    val panelType: ReplyPanelType = ReplyPanelType.NONE,
    val selectedImages: ImmutableList<String> = persistentListOf(),
    val isOriginImage: Boolean = false,
    val uploads: ImageUploads = noImageUploads(),
    val voice: RecordedVoice? = null,
) : UiState {
    companion object {
        const val MAX_IMAGES = 9
    }
}
