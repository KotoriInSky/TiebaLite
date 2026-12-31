package com.huanchengfly.tieba.post.ui.page.newthread

import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.QuestionTag
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.models.protos.topicList.TopicListModule
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.components.ImageUploader
import com.huanchengfly.tieba.post.components.video.SelectedVideo
import com.huanchengfly.tieba.post.components.video.VideoUploader
import com.huanchengfly.tieba.post.components.voice.RecordedVoice
import com.huanchengfly.tieba.post.components.voice.VoiceUploader
import com.huanchengfly.tieba.post.repository.ForumSection
import com.huanchengfly.tieba.post.repository.ForumSectionRepository
import com.huanchengfly.tieba.post.repository.NewThreadDraft
import com.huanchengfly.tieba.post.repository.NewThreadDraftRepository
import com.huanchengfly.tieba.post.repository.NewThreadRepository
import com.huanchengfly.tieba.post.repository.NewThreadResult
import com.huanchengfly.tieba.post.repository.SavedThreadDraft
import com.huanchengfly.tieba.post.repository.appendTopicTagIfMissing
import com.huanchengfly.tieba.post.repository.buildNewThreadExtJson
import com.huanchengfly.tieba.post.repository.buildPostContent
import com.huanchengfly.tieba.post.repository.toContentTag
import com.huanchengfly.tieba.post.ui.page.reply.ImageUpload
import com.huanchengfly.tieba.post.ui.page.reply.ImageUploads
import com.huanchengfly.tieba.post.ui.page.reply.PictureMarks
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPanelType
import com.huanchengfly.tieba.post.ui.page.reply.fillPictureMarks
import com.huanchengfly.tieba.post.ui.page.reply.noImageUploads
import com.huanchengfly.tieba.post.ui.page.reply.uploadPictures
import com.huanchengfly.tieba.post.ui.page.reply.withoutPictures
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.SubmitFailure
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.toMediaUploadFailure
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.toPostSubmitFailure
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.toVideoUploadFailure
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.toVoiceUploadFailure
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

    /** Contains [pictureMarks]. */
    var text by mutableStateOf("")
        private set

    val pictureMarks = PictureMarks()

    var poll by mutableStateOf<NewPoll?>(null)
        private set

    var score by mutableStateOf<NewScore?>(null)
        private set

    /** The sections that can be chosen; empty if the forum has none. */
    var sections by mutableStateOf<ImmutableList<ForumSection>>(persistentListOf())
        private set

    var section by mutableStateOf<ForumSection?>(null)
        private set

    var topic by mutableStateOf<SelectedTopic?>(null)
        private set

    var visibility by mutableStateOf(ThreadVisibility.PUBLIC)
        private set

    var isRepostToDynamic by mutableStateOf(false)
        private set

    var contentStatement by mutableStateOf("")
        private set

    var contentStatementOptions by mutableStateOf<ImmutableList<String>>(
        DEFAULT_CONTENT_STATEMENTS.toImmutableList()
    )
        private set

    var isQuestion by mutableStateOf(false)
        private set

    var questionTag by mutableStateOf<SelectedQuestionTag?>(null)
        private set

    var selectedVideo by mutableStateOf<SelectedVideo?>(null)
        private set

    var savedDrafts by mutableStateOf<ImmutableList<SavedThreadDraft>>(persistentListOf())
        private set

    var activeDraftId by mutableStateOf<String?>(null)
        private set

    var topicLoading by mutableStateOf(false)
        private set

    var topicGroups by mutableStateOf<ImmutableList<TopicGroup>>(persistentListOf())
        private set

    var topicError by mutableStateOf<String?>(null)
        private set

    var questionTagsLoading by mutableStateOf(false)
        private set

    var questionTags by mutableStateOf<ImmutableList<QuestionTag>>(persistentListOf())
        private set

    var questionTagCreating by mutableStateOf(false)
        private set

    var questionTagError by mutableStateOf<String?>(null)
        private set

    /** Changes when [text] was replaced by something other than typing. */
    var textRevision by mutableIntStateOf(0)
        private set

    val hasUnsavedContent: Boolean
        get() = !posted && (
            title.isNotBlank() ||
                withoutPictures(text).isNotBlank() ||
                uiState.value.selectedImages.isNotEmpty() ||
                uiState.value.voice != null ||
                selectedVideo != null ||
                poll != null ||
                score != null ||
                topic != null ||
                isQuestion ||
                contentStatement.isNotBlank()
            )

    private var forumId = 0L
    private var forumName = ""
    private var saveDraftJob: Job? = null
    private var topicSearchJob: Job? = null
    private var questionTagSearchJob: Job? = null

    // Set at once on the first tap: a second tap must never create a second thread
    @Volatile
    private var submitLocked = false

    @Volatile
    private var posted = false

    @Volatile
    private var discardOnClear = false

    override fun createInitialState() = NewThreadUiState()

    override fun createPartialChangeProducer(): PartialChangeProducer<NewThreadUiIntent, NewThreadPartialChange, NewThreadUiState> =
        NewThreadPartialChangeProducer

    override fun dispatchEvent(partialChange: NewThreadPartialChange): UiEvent? {
        when (partialChange) {
            is NewThreadPartialChange.Submit.Success -> {
                posted = true
                saveDraftJob?.cancel()
                NewThreadDraftRepository.delete(forumId)
                val draftId = activeDraftId
                if (draftId != null) {
                    activeDraftId = null
                    viewModelScope.launch {
                        NewThreadDraftRepository.deleteFromDraftBox(draftId)
                    }
                }
            }

            is NewThreadPartialChange.Submit.Failure -> submitLocked = false
            else -> {}
        }
        return null
    }

    fun init(forumId: Long, forumName: String = "") {
        if (initialized) return
        initialized = true
        this.forumId = forumId
        this.forumName = forumName
        sections = ForumSectionRepository.getPostSections(forumId).toImmutableList()
        section = ForumSectionRepository.getOpenSection(forumId)?.takeIf { it in sections }
        viewModelScope.launch {
            val draft = NewThreadDraftRepository.load(forumId)
            if (draft != null && isEditorEmpty()) {
                applyDraft(draft)
            }
        }
        refreshSavedDrafts()
        loadPublisherConf()
    }

    private fun isEditorEmpty(): Boolean =
        title.isEmpty() &&
            text.isEmpty() &&
            poll == null &&
            score == null &&
            topic == null &&
            selectedVideo == null &&
            !isQuestion

    private fun applyDraft(draft: NewThreadDraft) {
        title = draft.title
        text = draft.text
        poll = draft.poll
        score = draft.score
        topic = draft.topic
        visibility = ThreadVisibility.fromIsHide(draft.isHide)
        isRepostToDynamic = draft.isRepostToDynamic
        contentStatement = draft.contentStatement
        isQuestion = draft.isQuestion
        questionTag = draft.questionTag
        selectedVideo = draft.video
        textRevision++
    }

    private fun buildCurrentDraft(): NewThreadDraft = NewThreadDraft(
        title = title,
        text = withoutPictures(text),
        poll = poll,
        score = score,
        topic = topic,
        isHide = visibility.isHide,
        isRepostToDynamic = isRepostToDynamic,
        contentStatement = contentStatement,
        isQuestion = isQuestion,
        questionTag = questionTag,
        video = selectedVideo,
    )

    private fun loadPublisherConf() {
        viewModelScope.launch {
            runCatching {
                TiebaApi.getInstance().publisherConfFlow(forumId).first()
            }.onSuccess { conf ->
                val remoteStatements = conf.extractContentStatements()
                if (remoteStatements.isNotEmpty()) {
                    contentStatementOptions = (remoteStatements + DEFAULT_CONTENT_STATEMENTS)
                        .distinct()
                        .toImmutableList()
                }
            }
        }
    }

    fun refreshSavedDrafts() {
        viewModelScope.launch {
            savedDrafts = NewThreadDraftRepository.listSavedDrafts(forumId).toImmutableList()
        }
    }

    fun saveToDraftBox(onDone: (Boolean) -> Unit = {}) {
        val current = buildCurrentDraft()
        if (current.isEmpty) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val saved = NewThreadDraftRepository.saveToDraftBox(
                forumId = forumId,
                forumName = forumName,
                draft = current,
                existingId = activeDraftId
            )
            if (saved != null) {
                activeDraftId = saved.id
                savedDrafts = NewThreadDraftRepository.listSavedDrafts(forumId).toImmutableList()
                onDone(true)
            } else {
                onDone(false)
            }
        }
    }

    fun restoreSavedDraft(saved: SavedThreadDraft) {
        activeDraftId = saved.id
        applyDraft(saved.draft)
        scheduleSaveDraft()
    }

    fun deleteSavedDraft(id: String) {
        viewModelScope.launch {
            if (activeDraftId == id) activeDraftId = null
            NewThreadDraftRepository.deleteFromDraftBox(id)
            savedDrafts = NewThreadDraftRepository.listSavedDrafts(forumId).toImmutableList()
        }
    }

    fun discardAndClearAutoDraft() {
        discardOnClear = true
        saveDraftJob?.cancel()
        saveDraftJob = null
        NewThreadDraftRepository.delete(forumId)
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
        if (score != null) {
            selectedVideo = null
            isQuestion = false
            questionTag = null
        }
        scheduleSaveDraft()
    }

    fun onSectionChange(value: ForumSection?) {
        section = value
    }

    fun onTopicChange(value: SelectedTopic?) {
        topic = value
        scheduleSaveDraft()
    }

    fun onVisibilityChange(value: ThreadVisibility) {
        visibility = value
        scheduleSaveDraft()
    }

    fun onRepostToDynamicChange(value: Boolean) {
        isRepostToDynamic = value
        scheduleSaveDraft()
    }

    fun onContentStatementChange(value: String) {
        contentStatement = value.trim()
        scheduleSaveDraft()
    }

    fun onQuestionModeChange(enabled: Boolean) {
        isQuestion = enabled
        if (!enabled) {
            questionTag = null
        }
        scheduleSaveDraft()
    }

    fun onQuestionTagChange(tag: SelectedQuestionTag?) {
        questionTag = tag
        if (tag != null) {
            isQuestion = true
        }
        scheduleSaveDraft()
    }

    fun onVideoSelected(uri: Uri, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            runCatching {
                VideoUploader.inspect(App.INSTANCE, uri)
            }.onSuccess { inspected ->
                if (inspected.fileSizeBytes > VideoUploader.MAX_VIDEO_SIZE_BYTES) {
                    onError("视频过大，请选择 500MB 以内的视频")
                } else {
                    selectedVideo = inspected
                    scheduleSaveDraft()
                }
            }.onFailure {
                onError(it.getErrorMessage())
            }
        }
    }

    fun onRemoveVideo() {
        selectedVideo = null
        scheduleSaveDraft()
    }

    fun onCoverTimeChange(coverTimeMs: Long) {
        val current = selectedVideo ?: return
        val clamped = clampCoverTimeMs(coverTimeMs, current.durationSeconds)
        if (current.coverTimeMs == clamped) return
        selectedVideo = current.copy(coverTimeMs = clamped)
        scheduleSaveDraft()
    }

    fun loadTopics(prefix: String = "") {
        topicSearchJob?.cancel()
        topicSearchJob = viewModelScope.launch {
            if (prefix.isNotBlank()) delay(220)
            topicLoading = true
            topicError = null
            runCatching {
                TiebaApi.getInstance()
                    .getSugTopicFlow(forumId = forumId, prefix = prefix.trim())
                    .first()
            }.onSuccess { resp ->
                val data = resp.data_
                val groups = buildList {
                    data?.sug_topic?.toTopicGroup("搜索话题")?.let(::add)
                    data?.user_his_topic?.toTopicGroup("最近使用")?.let(::add)
                    data?.hot_topic?.toTopicGroup("热门话题")?.let(::add)
                    data?.bang_topic?.toTopicGroup("话题榜")?.let(::add)
                    data?.inspiration_topic?.toTopicGroup("推荐灵感")?.let(::add)
                }
                topicGroups = groups.toImmutableList()
            }.onFailure {
                if (it !is CancellationException) {
                    topicError = it.getErrorMessage()
                }
            }
            topicLoading = false
        }
    }

    fun loadQuestionTags(query: String = "") {
        questionTagSearchJob?.cancel()
        questionTagSearchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(220)
            questionTagsLoading = true
            questionTagError = null
            runCatching {
                TiebaApi.getInstance()
                    .getForumRecomTagListFlow(searchWords = query.trim().takeIf { it.isNotEmpty() })
                    .first()
            }.onSuccess { resp ->
                questionTags = resp.data?.tagList.orEmpty()
                    .filter { it.id.isNotBlank() && it.name.isNotBlank() }
                    .toImmutableList()
            }.onFailure {
                if (it !is CancellationException) {
                    questionTagError = it.getErrorMessage()
                }
            }
            questionTagsLoading = false
        }
    }

    fun createQuestionTag(
        name: String,
        onSuccess: (SelectedQuestionTag) -> Unit,
        onError: (String) -> Unit,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || questionTagCreating) return
        viewModelScope.launch {
            questionTagCreating = true
            questionTagError = null
            runCatching {
                TiebaApi.getInstance().addContentTagFlow(forumId, trimmed).first()
            }.onSuccess { resp ->
                val info = resp.data?.tagInfo
                if (info != null && info.id.isNotBlank()) {
                    val created = SelectedQuestionTag(
                        id = info.id,
                        name = info.name.ifBlank { trimmed },
                        isCreated = true
                    )
                    questionTag = created
                    isQuestion = true
                    scheduleSaveDraft()
                    onSuccess(created)
                } else {
                    val msg = "创建标签失败，请重试"
                    questionTagError = msg
                    onError(msg)
                }
            }.onFailure {
                if (it !is CancellationException) {
                    val msg = it.getErrorMessage()
                    questionTagError = msg
                    onError(msg)
                }
            }
            questionTagCreating = false
        }
    }

    fun submit(forumName: String, tbs: String?) {
        if (submitLocked) return
        submitLocked = true
        val state = uiState.value
        val score = score
        send(
            NewThreadUiIntent.Submit(
                title = title.trim(),
                text = text,
                poll = poll,
                score = score,
                section = section,
                topic = topic,
                isHide = visibility.isHide,
                isRepostToDynamic = isRepostToDynamic,
                contentStatement = contentStatement,
                isQuestion = isQuestion && score == null,
                questionTag = questionTag.takeIf { isQuestion && score == null },
                video = selectedVideo.takeIf { score == null },
                forumId = forumId,
                forumName = forumName,
                tbs = tbs,
                // Rating threads have no pictures in their text
                imageUris = if (score == null) pictureMarks.imagesIn(text) else emptyList(),
                pictureMarks = pictureMarks.toMap(),
                voice = state.voice,
                isOriginImage = state.isOriginImage,
                // Rating items use another cut of the picture
                uploads = if (score == null) state.uploads else noImageUploads()
            )
        )
    }

    private fun scheduleSaveDraft() {
        discardOnClear = false
        saveDraftJob?.cancel()
        saveDraftJob = viewModelScope.launch {
            delay(500)
            saveDraft()
        }
    }

    private fun saveDraft() {
        if (initialized && !posted && !discardOnClear) {
            NewThreadDraftRepository.save(forumId, buildCurrentDraft())
        }
    }

    override fun onCleared() {
        // Leaving cancels the delayed save
        if (saveDraftJob != null && !discardOnClear) saveDraft()
        uiState.value.voice?.delete()
        super.onCleared()
    }

    private fun TopicListModule.toTopicGroup(defaultTitle: String): TopicGroup? {
        val mapped = topic_list.mapNotNull { item ->
            val name = item.topic_name.trim()
            if (name.isEmpty()) return@mapNotNull null
            SelectedTopic(
                id = item.topic_id.toString(),
                name = name,
                discussNum = item.discuss_num,
                desc = item.topic_desc.trim()
            )
        }
        if (mapped.isEmpty()) return null
        return TopicGroup(
            title = module_title.ifBlank { defaultTitle },
            topics = mapped.toImmutableList()
        )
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
                intentFlow.filterIsInstance<NewThreadUiIntent.SetImages>()
                    .map { NewThreadPartialChange.SetImages(it.imageUris) },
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
                            upload.error.toMediaUploadFailure(
                                imageNumber = index + 1,
                                isScoreItem = score != null
                            )
                    }
                }
                uploadFailure?.let {
                    emit(NewThreadPartialChange.Submit.Failure(it))
                    return@flow
                }

                // Upload video if attached (cover + 512KB chunked video upload)
                val uploadedVideo = if (video != null) {
                    emit(NewThreadPartialChange.Submit.UploadingVideo(1))
                    catching {
                        VideoUploader.upload(
                            context = App.INSTANCE,
                            video = video,
                            forumName = forumName,
                            tbs = tbs,
                            onProgress = { pct ->
                                emit(NewThreadPartialChange.Submit.UploadingVideo(pct))
                            }
                        )
                    }.getOrElse {
                        emit(NewThreadPartialChange.Submit.Failure(it.toVideoUploadFailure()))
                        return@flow
                    }
                } else {
                    null
                }

                emit(NewThreadPartialChange.Submit.Posting)
                // Nothing has been posted if this fails
                val uploadedVoice = catching { voice?.let { VoiceUploader.upload(it) } }.getOrElse {
                    emit(NewThreadPartialChange.Submit.Failure(it.toVoiceUploadFailure()))
                    return@flow
                }
                val content = if (score != null) {
                    val bodyWithTopic = appendTopicTagIfMissing(withoutPictures(text), topic?.name)
                    buildPostContent(bodyWithTopic, emptyList())
                } else {
                    val imageTags = uris.zip(images.map { it.toContentTag() }).toMap()
                    val bodyWithTopic = appendTopicTagIfMissing(
                        fillPictureMarks(text, pictureMarks, imageTags),
                        topic?.name
                    )
                    buildPostContent(
                        bodyWithTopic,
                        listOfNotNull(poll?.toContentTag(), uploadedVideo?.toContentTag())
                    )
                }
                val ext = buildNewThreadExtJson(
                    scoreExtJson = score?.toExt(images).orEmpty(),
                    isHide = isHide,
                    contentStatement = contentStatement,
                )
                val result = catching {
                    NewThreadRepository
                        .addThread(
                            title = title,
                            content = content,
                            forumId = forumId,
                            forumName = forumName,
                            tbs = tbs,
                            ext = ext,
                            section = section,
                            voice = uploadedVoice,
                            topicId = topic?.id.orEmpty(),
                            isHide = isHide,
                            isRepostToDynamic = isRepostToDynamic,
                            isQuestion = isQuestion,
                            questionTagId = questionTag?.id.orEmpty(),
                            isCreateTag = questionTag?.isCreated == true,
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

                                is NewThreadResult.NotLoggedIn ->
                                    NewThreadPartialChange.Submit.Failure(
                                        SubmitFailure.NotLoggedIn(it.code, it.message)
                                    )

                                is NewThreadResult.Rejected ->
                                    NewThreadPartialChange.Submit.Failure(
                                        SubmitFailure.Rejected(it.code, it.message)
                                    )

                                is NewThreadResult.Unconfirmed ->
                                    NewThreadPartialChange.Submit.Failure(
                                        SubmitFailure.Unconfirmed(it.message)
                                    )
                            }
                        },
                        onFailure = {
                            NewThreadPartialChange.Submit.Failure(it.toPostSubmitFailure())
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
        val topic: SelectedTopic?,
        val isHide: Int,
        val isRepostToDynamic: Boolean,
        val contentStatement: String,
        val isQuestion: Boolean,
        val questionTag: SelectedQuestionTag?,
        val video: SelectedVideo?,
        val forumId: Long,
        val forumName: String,
        val tbs: String?,
        val imageUris: List<String>,
        /** The picture of each mark in the [text]. */
        val pictureMarks: Map<Char, String>,
        val voice: RecordedVoice?,
        val isOriginImage: Boolean,
        /** The results of an earlier attempt. */
        val uploads: ImageUploads,
    ) : NewThreadUiIntent {
        // Intents are logged: keep tbs and the text out of the log
        override fun toString() =
            "Submit(forumId=$forumId, images=${imageUris.size}, hasVideo=${video != null}, isQuestion=$isQuestion)"
    }

    data class SwitchPanel(val panelType: ReplyPanelType) : NewThreadUiIntent

    /** The pictures as they are in the text now. */
    data class SetImages(val imageUris: List<String>) : NewThreadUiIntent

    data class SetOriginImage(val isOriginImage: Boolean) : NewThreadUiIntent

    data class SetVoice(val voice: RecordedVoice?) : NewThreadUiIntent

    data object DismissFailure : NewThreadUiIntent
}

sealed interface NewThreadPartialChange : PartialChange<NewThreadUiState> {
    sealed interface Submit : NewThreadPartialChange {
        data class UploadingImage(val current: Int, val total: Int) : Submit {
            override fun reduce(oldState: NewThreadUiState) = oldState.copy(
                isSubmitting = true,
                uploadingImage = current,
                uploadingVideoProgress = 0,
                failure = null
            )
        }

        data class UploadingVideo(val progress: Int) : Submit {
            override fun reduce(oldState: NewThreadUiState) = oldState.copy(
                isSubmitting = true,
                uploadingImage = 0,
                uploadingVideoProgress = progress.coerceIn(1, 100),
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
                uploadingVideoProgress = 0,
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
                uploadingVideoProgress = 0,
                failure = failure
            )
        }
    }

    data class SwitchPanel(val panelType: ReplyPanelType) : NewThreadPartialChange {
        override fun reduce(oldState: NewThreadUiState) = oldState.copy(panelType = panelType)
    }

    data class SetImages(val imageUris: List<String>) : NewThreadPartialChange {
        // The uploads stay: a deleted picture can come back by pasting it
        override fun reduce(oldState: NewThreadUiState) =
            oldState.copy(selectedImages = imageUris.toImmutableList())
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
    /** Video upload progress in 1..100, or 0 when not uploading video. */
    val uploadingVideoProgress: Int = 0,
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
