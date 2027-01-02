package com.huanchengfly.tieba.post.ui.page.newthread

import android.os.Build
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Badge
import androidx.compose.material.BadgedBox
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.InsertPhoto
import androidx.compose.material.icons.outlined.KeyboardVoice
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.addTextChangedListener
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.components.video.SelectedVideo
import com.huanchengfly.tieba.post.rememberPreferenceAsState
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.destinations.NewThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.reply.EmoticonPanel
import com.huanchengfly.tieba.post.ui.page.reply.ImagePanel
import com.huanchengfly.tieba.post.ui.page.reply.InlinePictures
import com.huanchengfly.tieba.post.ui.page.reply.MentionDialog
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPanelType
import com.huanchengfly.tieba.post.ui.page.reply.VoicePanel
import com.huanchengfly.tieba.post.ui.page.reply.noImageUploads
import com.huanchengfly.tieba.post.ui.page.reply.rememberImagePanelActions
import com.huanchengfly.tieba.post.ui.page.reply.rememberVoiceRecorder
import com.huanchengfly.tieba.post.ui.page.reply.withoutPictures
import com.huanchengfly.tieba.post.ui.widgets.compose.BaseTextField
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.EditorSheetStyle
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.HalfHeightEditorSheet
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.KeyboardSpaceBox
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.SubmitFailureDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.rememberEditorSheetState
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.rememberKeyboardSpace
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.edittext.widget.UndoableEditText
import com.huanchengfly.tieba.post.utils.AppPreferencesUtils
import com.huanchengfly.tieba.post.utils.PermissionUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.hideKeyboard
import com.huanchengfly.tieba.post.utils.isPhotoPickerAvailable
import com.huanchengfly.tieba.post.utils.shouldUseBuiltInVideoPicker
import com.huanchengfly.tieba.post.utils.showKeyboard
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.persistentListOf
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Destination(style = EditorSheetStyle::class)
@Composable
fun NewThreadPage(
    navigator: DestinationsNavigator,
    forumId: Long,
    forumName: String,
    tbs: String? = null,
    viewModel: NewThreadViewModel = pageViewModel(),
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) { viewModel.init(forumId, forumName) }

    val isSubmitting by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::isSubmitting,
        initial = false
    )
    val uploadingImage by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::uploadingImage,
        initial = 0
    )
    val uploadingVideoProgress by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::uploadingVideoProgress,
        initial = 0
    )
    val failure by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::failure,
        initial = null
    )
    val postedThreadId by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::postedThreadId,
        initial = null
    )
    val panelType by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::panelType,
        initial = ReplyPanelType.NONE
    )
    val selectedImages by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::selectedImages,
        initial = persistentListOf()
    )
    val isOriginImage by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::isOriginImage,
        initial = false
    )
    val uploads by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::uploads,
        initial = noImageUploads()
    )

    val voice by viewModel.uiState.collectPartialAsState(
        prop1 = NewThreadUiState::voice,
        initial = null
    )
    val recorder = rememberVoiceRecorder { viewModel.send(NewThreadUiIntent.SetVoice(it)) }
    LaunchedEffect(panelType) {
        // Nobody would see that it still records
        if (panelType != ReplyPanelType.VOICE) recorder.finish()
    }

    val useBuiltInVideoPicker by rememberPreferenceAsState(
        key = booleanPreferencesKey(AppPreferencesUtils.USE_BUILT_IN_VIDEO_PICKER_KEY),
        defaultValue = false
    )

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onVideoSelected(uri) { msg -> context.toastShort(msg) }
        }
    }

    val sheetState = rememberEditorSheetState()
    val keyboardSpace = rememberKeyboardSpace(waitForKeyboard = false)
    val pollDialogState = rememberDialogState()
    val scoreDialogState = rememberDialogState()
    val mentionDialogState = rememberDialogState()
    val topicDialogState = rememberDialogState()
    val questionDialogState = rememberDialogState()
    val publishOptionsDialogState = rememberDialogState()
    val draftsDialogState = rememberDialogState()
    val exitPromptDialogState = rememberDialogState()
    val videoPickerDialogState = rememberDialogState()
    var videoPickerPermissionDenied by remember { mutableStateOf(false) }
    var videoPickerPartialAccess by remember { mutableStateOf(false) }
    var videoPickerReloadTrigger by remember { mutableIntStateOf(0) }
    val coroutineScope = rememberCoroutineScope()

    val videoPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || PermissionUtils.hasVideoStorageAccess(context)) {
            videoPickerPermissionDenied = false
            videoPickerPartialAccess = PermissionUtils.hasPartialVideoStoragePermission(context)
            videoPickerReloadTrigger++
            videoPickerDialogState.show()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+ grants temporary one-time access when the user picks "Select photos and videos"
            coroutineScope.launch {
                val accessibleVideos = LocalVideoRepository.queryLocalVideos(context)
                if (accessibleVideos.isNotEmpty()) {
                    videoPickerPermissionDenied = false
                    videoPickerPartialAccess = true
                    videoPickerReloadTrigger++
                    videoPickerDialogState.show()
                } else {
                    context.toastShort(R.string.toast_no_permission_video_picker)
                    videoPickerPermissionDenied = true
                    videoPickerPartialAccess = false
                    videoPickerDialogState.show()
                }
            }
        } else {
            context.toastShort(R.string.toast_no_permission_video_picker)
            videoPickerPermissionDenied = true
            videoPickerPartialAccess = false
            videoPickerDialogState.show()
        }
    }

    fun launchSystemVideoPicker() {
        videoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    fun launchBuiltInVideoPicker() {
        if (PermissionUtils.hasVideoStorageAccess(context)) {
            videoPickerPermissionDenied = false
            videoPickerPartialAccess = PermissionUtils.hasPartialVideoStoragePermission(context)
            videoPickerReloadTrigger++
            videoPickerDialogState.show()
        } else {
            videoPermissionLauncher.launch(PermissionUtils.videoStoragePermission())
        }
    }

    fun pickVideo(preferBuiltIn: Boolean) {
        if (preferBuiltIn) launchBuiltInVideoPicker() else launchSystemVideoPicker()
    }
    val windowInfo = LocalWindowInfo.current
    var editText by remember { mutableStateOf<UndoableEditText?>(null) }
    var inlinePictures by remember { mutableStateOf<InlinePictures?>(null) }
    val picturePlaceholder = ExtendedTheme.colors.chip.toArgb()

    fun hideKeyboard() {
        editText?.let {
            hideKeyboard(context, it)
            it.clearFocus()
        }
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    fun closePanel() {
        keyboardSpace.release()
        viewModel.send(NewThreadUiIntent.SwitchPanel(ReplyPanelType.NONE))
    }

    fun onTextFocused() {
        if (panelType != ReplyPanelType.NONE) {
            // The keyboard takes the place of the panel
            keyboardSpace.waitForKeyboard()
            viewModel.send(NewThreadUiIntent.SwitchPanel(ReplyPanelType.NONE))
        }
    }

    fun togglePanel(type: ReplyPanelType) {
        if (panelType == type) {
            closePanel()
        } else {
            keyboardSpace.showPanel()
            hideKeyboard()
            viewModel.send(NewThreadUiIntent.SwitchPanel(type))
        }
    }

    val imagePanelActions = rememberImagePanelActions(
        onNewImageSelected = { uris ->
            inlinePictures?.insert(uris.map { it.toString() })
        },
        onReplaceImage = { original, edited ->
            inlinePictures?.replace(original, edited)
        },
        onRestoreImagePanel = {
            keyboardSpace.showPanel()
            hideKeyboard()
            viewModel.send(NewThreadUiIntent.SwitchPanel(ReplyPanelType.IMAGE))
        }
    )

    fun insertText(content: String) {
        editText?.apply {
            val current = text ?: return
            val start = max(0, min(selectionStart, selectionEnd))
            val end = max(start, max(selectionStart, selectionEnd))
            current.replace(start, end, content)
            setText(StringUtil.getEmoticonContent(this, text))
            setSelection(start + content.length)
        }
    }

    /** Rating threads have neither a poll, video, question mode, nor pictures in their text. */
    fun whenAllowed(isAllowed: Boolean, action: () -> Unit) {
        if (isAllowed) action() else context.toastShort(R.string.toast_score_exclusive)
    }

    fun requestClose() {
        if (isSubmitting) {
            context.toastShort(R.string.toast_new_thread_wait)
            return
        }
        if (viewModel.hasUnsavedContent) {
            hideKeyboard()
            closePanel()
            exitPromptDialogState.show()
        } else {
            sheetState.close()
        }
    }

    fun submit() {
        val problem = viewModel.score?.findProblem(viewModel.title, viewModel.text)
        if (problem != null) {
            context.toastShort(problem.messageId)
            if (!problem.isInThread) {
                hideKeyboard()
                scoreDialogState.show()
            }
            return
        }
        hideKeyboard()
        // The pictures and video panels show the progress of their upload
        if (panelType != ReplyPanelType.IMAGE && panelType != ReplyPanelType.VIDEO) closePanel()
        viewModel.submit(forumName, tbs)
    }

    fun onBack() {
        when {
            // Leaving now would hide whether the thread was created
            isSubmitting -> context.toastShort(R.string.toast_new_thread_wait)
            panelType != ReplyPanelType.NONE -> closePanel()
            else -> requestClose()
        }
    }

    LaunchedEffect(Unit) {
        if (viewModel.uiState.value.panelType != ReplyPanelType.NONE) keyboardSpace.showPanel()
        // Half the height is too little next to the keyboard or a panel
        snapshotFlow { keyboardSpace.isInUse }.collect { if (it) sheetState.expand() }
    }

    LaunchedEffect(viewModel.textRevision, editText) {
        editText?.let {
            if (it.text?.toString().orEmpty() != viewModel.text) {
                it.setText(StringUtil.getEmoticonContent(it, viewModel.text))
                it.setSelection(it.text?.length ?: 0)
            }
        }
    }

    LaunchedEffect(postedThreadId) {
        postedThreadId?.let { threadId ->
            hideKeyboard()
            val message = viewModel.uiState.value.postedMessage
            if (message.isEmpty()) {
                context.toastShort(R.string.toast_new_thread_success)
            } else {
                context.toastShort(message)
            }
            navigator.navigate(ThreadPageDestination(threadId, forumId)) {
                popUpTo(NewThreadPageDestination) { inclusive = true }
            }
        }
    }

    val canSubmit = !isSubmitting && !recorder.isRecording && viewModel.title.isNotBlank() &&
            (viewModel.text.isNotBlank() || selectedImages.isNotEmpty() || voice != null ||
                    viewModel.selectedVideo != null || viewModel.poll != null || viewModel.score != null)

    fun continueTyping() {
        if (panelType == ReplyPanelType.NONE) coroutineScope.launch {
            // The dialog has to be gone before the keyboard can open
            snapshotFlow { windowInfo.isWindowFocused }.first { it }
            keyboardSpace.waitForKeyboard()
            editText?.let { showKeyboard(context, it) }
        }
    }
    MentionDialog(
        dialogState = mentionDialogState,
        // Nobody was chosen, so the typed @ is only text
        onDismiss = { if (editText?.isMentionTyped == true) continueTyping() },
        onSelect = { mention ->
            editText?.removeTypedMention()
            insertText(mention)
            continueTyping()
        }
    )

    HalfHeightEditorSheet(
        state = sheetState,
        canClose = !isSubmitting,
        onBack = ::onBack,
        onClosed = { navigator.navigateUp() },
        onLowered = {
            if (viewModel.uiState.value.panelType != ReplyPanelType.NONE) closePanel()
        }
    ) { dragModifier ->
        NewThreadHeader(
            title = stringResource(id = R.string.title_new_thread, forumName),
            isSubmitting = isSubmitting,
            canSubmit = canSubmit,
            draftCount = viewModel.savedDrafts.size,
            onClose = ::requestClose,
            onOpenDrafts = {
                hideKeyboard()
                closePanel()
                viewModel.refreshSavedDrafts()
                draftsDialogState.show()
            },
            onSubmit = ::submit,
            modifier = dragModifier
        )
        BaseTextField(
            value = viewModel.title,
            onValueChange = viewModel::onTitleChange,
            enabled = !isSubmitting,
            textStyle = MaterialTheme.typography.h6.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            ),
            placeholder = { Text(text = stringResource(id = R.string.hint_new_thread_title)) },
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onTextFocused() }
                .padding(16.dp)
        )
        VerticalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        AndroidView(
            factory = { ctx ->
                (View.inflate(
                    ctx,
                    R.layout.layout_reply_edit_text,
                    null
                ) as UndoableEditText).apply {
                    setHint(R.string.hint_new_thread_content)
                    setOnFocusChangeListener { _, hasFocus -> if (hasFocus) onTextFocused() }
                    setOnMentionTypedListener {
                        hideKeyboard()
                        mentionDialogState.show()
                    }
                    addTextChangedListener(
                        afterTextChanged = { viewModel.onTextChange(it?.toString().orEmpty()) }
                    )
                    inlinePictures = InlinePictures(
                        editText = this,
                        marks = viewModel.pictureMarks,
                        scope = coroutineScope,
                        placeholderColor = picturePlaceholder,
                        maxImages = NewThreadUiState.MAX_IMAGES,
                        onImagesChange = { viewModel.send(NewThreadUiIntent.SetImages(it)) }
                    )
                    editText = this
                }
            },
            update = { it.isEnabled = !isSubmitting },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(16.dp)
        )
        if (panelType != ReplyPanelType.VIDEO) {
            viewModel.selectedVideo?.let { video ->
                SelectedVideoBar(
                    video = video,
                    enabled = !isSubmitting,
                    onClick = { togglePanel(ReplyPanelType.VIDEO) },
                    onRemove = viewModel::onRemoveVideo
                )
            }
        }
        viewModel.poll?.let { poll ->
            Text(
                text = listOf(
                    stringResource(id = R.string.text_new_thread_poll, poll.title),
                    stringResource(id = R.string.text_poll_more_options, poll.options.size),
                    stringResource(
                        id = if (poll.isMultiChoice) R.string.text_poll_multi else R.string.text_poll_single
                    ),
                    pollDurationText(poll.durationDays)
                ).joinToString(" · "),
                color = ExtendedTheme.colors.accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isSubmitting) { pollDialogState.show() }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
        viewModel.score?.let { score ->
            Text(
                text = stringResource(id = R.string.text_new_thread_score, score.items.size) +
                        " · " + scoreLevelText(score.levelLimit),
                color = ExtendedTheme.colors.accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isSubmitting) { scoreDialogState.show() }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
        AnimatedVisibility(visible = viewModel.sections.isNotEmpty()) {
            SectionChooser(
                sections = viewModel.sections,
                selected = viewModel.section,
                onSelect = viewModel::onSectionChange,
                enabled = !isSubmitting
            )
        }
        ComposerOptionsStrip(
            topic = viewModel.topic,
            isQuestion = viewModel.isQuestion,
            questionTag = viewModel.questionTag,
            visibility = viewModel.visibility,
            isRepostToDynamic = viewModel.isRepostToDynamic,
            contentStatement = viewModel.contentStatement,
            enabled = !isSubmitting,
            onOpenTopic = {
                hideKeyboard()
                topicDialogState.show()
            },
            onOpenQuestion = {
                whenAllowed(viewModel.score == null) {
                    hideKeyboard()
                    questionDialogState.show()
                }
            },
            onOpenPublishOptions = {
                hideKeyboard()
                publishOptionsDialogState.show()
            }
        )
        Row(
            modifier = dragModifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { togglePanel(ReplyPanelType.EMOJI) },
                    enabled = !isSubmitting,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEmotions,
                        contentDescription = stringResource(id = R.string.insert_emotions)
                    )
                }
                IconButton(
                    onClick = {
                        if (panelType == ReplyPanelType.NONE) hideKeyboard()
                        mentionDialogState.show()
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AlternateEmail,
                        contentDescription = stringResource(id = R.string.insert_mention),
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(
                    onClick = {
                        whenAllowed(viewModel.score == null) { togglePanel(ReplyPanelType.IMAGE) }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier.size(24.dp)
                ) {
                    BadgedBox(
                        badge = {
                            if (selectedImages.isNotEmpty()) {
                                Badge(
                                    backgroundColor = ExtendedTheme.colors.accent,
                                    contentColor = ExtendedTheme.colors.onAccent,
                                ) {
                                    Text(
                                        text = "${selectedImages.size}",
                                        style = MaterialTheme.typography.caption
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.InsertPhoto,
                            contentDescription = stringResource(id = R.string.insert_photo)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        whenAllowed(viewModel.score == null) { togglePanel(ReplyPanelType.VIDEO) }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier.size(24.dp)
                ) {
                    BadgedBox(
                        badge = {
                            if (viewModel.selectedVideo != null) {
                                Badge(backgroundColor = ExtendedTheme.colors.accent)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = stringResource(id = R.string.insert_video)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        whenAllowed(viewModel.score == null) { togglePanel(ReplyPanelType.VOICE) }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier.size(24.dp)
                ) {
                    BadgedBox(
                        badge = {
                            if (voice != null) {
                                Badge(backgroundColor = ExtendedTheme.colors.accent)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardVoice,
                            contentDescription = stringResource(id = R.string.insert_voice)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        whenAllowed(viewModel.score == null) {
                            hideKeyboard()
                            pollDialogState.show()
                        }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Poll,
                        contentDescription = stringResource(id = R.string.title_edit_poll)
                    )
                }
                IconButton(
                    onClick = {
                        whenAllowed(
                            viewModel.poll == null && selectedImages.isEmpty() &&
                                    viewModel.selectedVideo == null && !viewModel.isQuestion &&
                                    voice == null && !recorder.isRecording
                        ) {
                            hideKeyboard()
                            // An open panel would add pictures, video, or a voice to the text
                            if (panelType == ReplyPanelType.IMAGE ||
                                panelType == ReplyPanelType.VIDEO ||
                                panelType == ReplyPanelType.VOICE
                            ) {
                                closePanel()
                            }
                            scoreDialogState.show()
                        }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.StarBorder,
                        contentDescription = stringResource(id = R.string.title_edit_score)
                    )
                }
            }
            Text(
                text = when {
                    uploadingVideoProgress > 0 -> stringResource(
                        id = R.string.text_new_thread_uploading_video,
                        uploadingVideoProgress
                    )

                    uploadingImage > 0 -> stringResource(
                        id = R.string.text_new_thread_uploading,
                        uploadingImage,
                        viewModel.score?.items?.size ?: selectedImages.size
                    )

                    isSubmitting -> stringResource(id = R.string.text_new_thread_posting)
                    else -> "${withoutPictures(viewModel.text).length}"
                },
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary
            )
        }
        // On the box and not on the panel, which goes away once the sheet is lowered
        KeyboardSpaceBox(space = keyboardSpace, modifier = dragModifier) {
            when (panelType) {
                ReplyPanelType.EMOJI -> EmoticonPanel(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp),
                    onEmoticonClick = { insertText("#(${it.name})") }
                )

                ReplyPanelType.IMAGE -> ImagePanel(
                    selectedImages = selectedImages,
                    actions = imagePanelActions,
                    onRemoveImage = { index ->
                        selectedImages.getOrNull(index)?.let { inlinePictures?.remove(it) }
                    },
                    onMoveImageToCursor = { inlinePictures?.moveToCursor(it) },
                    isOriginImage = isOriginImage,
                    onIsOriginImageChange = {
                        viewModel.send(NewThreadUiIntent.SetOriginImage(it))
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    uploads = uploads,
                    enabled = !isSubmitting
                )

                ReplyPanelType.VIDEO -> {
                    val effectiveBuiltInVideoPicker = useBuiltInVideoPicker || !isPhotoPickerAvailable()
                    VideoPanel(
                        selectedVideo = viewModel.selectedVideo,
                        uploadingProgress = uploadingVideoProgress,
                        enabled = !isSubmitting,
                        useBuiltInPicker = effectiveBuiltInVideoPicker,
                        onPickVideo = { pickVideo(shouldUseBuiltInVideoPicker()) },
                        onPickWithAlternate = { pickVideo(!shouldUseBuiltInVideoPicker()) },
                        onCoverTimeChange = viewModel::onCoverTimeChange,
                        onRemoveVideo = viewModel::onRemoveVideo,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(16.dp)
                    )
                }

                ReplyPanelType.VOICE -> VoicePanel(
                    recorder = recorder,
                    voice = voice,
                    onRemove = {
                        voice?.delete()
                        viewModel.send(NewThreadUiIntent.SetVoice(null))
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(16.dp)
                )

                else -> {}
            }
        }
    }

    VideoPickerDialog(
        dialogState = videoPickerDialogState,
        selectedVideoUri = viewModel.selectedVideo?.uri,
        permissionDenied = videoPickerPermissionDenied,
        partialAccess = videoPickerPartialAccess,
        reloadTrigger = videoPickerReloadTrigger,
        onSelect = { uri ->
            viewModel.onVideoSelected(uri) { msg -> context.toastShort(msg) }
        },
        onOpenSystemPicker = ::launchSystemVideoPicker,
        onRequestPermission = {
            videoPermissionLauncher.launch(PermissionUtils.videoStoragePermission())
        },
    )
    TopicChooserDialog(
        dialogState = topicDialogState,
        selectedTopic = viewModel.topic,
        groups = viewModel.topicGroups,
        isLoading = viewModel.topicLoading,
        error = viewModel.topicError,
        onSearch = viewModel::loadTopics,
        onSelect = viewModel::onTopicChange
    )
    QuestionTagDialog(
        dialogState = questionDialogState,
        isQuestion = viewModel.isQuestion,
        selectedTag = viewModel.questionTag,
        tags = viewModel.questionTags,
        isLoading = viewModel.questionTagsLoading,
        isCreating = viewModel.questionTagCreating,
        error = viewModel.questionTagError,
        onToggleQuestion = viewModel::onQuestionModeChange,
        onSearch = viewModel::loadQuestionTags,
        onSelectTag = viewModel::onQuestionTagChange,
        onCreateTag = viewModel::createQuestionTag
    )
    PublishOptionsDialog(
        dialogState = publishOptionsDialogState,
        visibility = viewModel.visibility,
        isRepostToDynamic = viewModel.isRepostToDynamic,
        contentStatement = viewModel.contentStatement,
        statementOptions = viewModel.contentStatementOptions,
        onVisibilityChange = viewModel::onVisibilityChange,
        onRepostToDynamicChange = viewModel::onRepostToDynamicChange,
        onContentStatementChange = viewModel::onContentStatementChange
    )
    DraftsBoxDialog(
        dialogState = draftsDialogState,
        drafts = viewModel.savedDrafts,
        activeDraftId = viewModel.activeDraftId,
        canSaveCurrent = viewModel.hasUnsavedContent,
        onSaveCurrent = {
            viewModel.saveToDraftBox { saved ->
                if (saved) context.toastShort(R.string.toast_draft_saved)
            }
        },
        onRestore = {
            viewModel.restoreSavedDraft(it)
            context.toastShort(R.string.toast_draft_restored)
        },
        onDelete = viewModel::deleteSavedDraft
    )
    ExitDraftPromptDialog(
        dialogState = exitPromptDialogState,
        onSaveAndExit = {
            viewModel.saveToDraftBox { saved ->
                if (saved) context.toastShort(R.string.toast_draft_saved)
                sheetState.close()
            }
        },
        onDiscardAndExit = {
            viewModel.discardAndClearAutoDraft()
            sheetState.close()
        }
    )
    PollEditorDialog(
        dialogState = pollDialogState,
        poll = viewModel.poll,
        onConfirm = viewModel::onPollChange,
        onRemove = { viewModel.onPollChange(null) }
    )
    ScoreEditorDialog(
        dialogState = scoreDialogState,
        score = viewModel.score ?: NewScore(),
        onScoreChange = viewModel::onScoreChange
    )
    SubmitFailureDialog(
        failure = failure,
        isReply = false,
        onDismiss = { viewModel.send(NewThreadUiIntent.DismissFailure) }
    )
    RiskWarningDialog(onCancel = { sheetState.close() })
}

@Composable
private fun ComposerOptionsStrip(
    topic: SelectedTopic?,
    isQuestion: Boolean,
    questionTag: SelectedQuestionTag?,
    visibility: ThreadVisibility,
    isRepostToDynamic: Boolean,
    contentStatement: String,
    enabled: Boolean,
    onOpenTopic: () -> Unit,
    onOpenQuestion: () -> Unit,
    onOpenPublishOptions: () -> Unit,
) {
    val visibilityLabel = buildList {
        add(
            stringResource(
                id = if (visibility == ThreadVisibility.PRIVATE) {
                    R.string.visibility_private
                } else {
                    R.string.visibility_public_short
                }
            )
        )
        if (isRepostToDynamic) add(stringResource(id = R.string.chip_sync_dynamic))
        if (contentStatement.isNotBlank()) add(stringResource(id = R.string.chip_statement_set))
    }.joinToString("·")

    val hasCustomOptions = visibility == ThreadVisibility.PRIVATE ||
        isRepostToDynamic ||
        contentStatement.isNotBlank()

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "topic") {
            Chip(
                text = topic?.let { "#${it.name}#" } ?: stringResource(id = R.string.chip_add_topic),
                invertColor = topic != null,
                onClick = if (enabled) onOpenTopic else null
            )
        }
        item(key = "question") {
            Chip(
                text = when {
                    isQuestion && questionTag != null ->
                        stringResource(id = R.string.chip_question_with_tag, questionTag.name)

                    isQuestion -> stringResource(id = R.string.chip_question_enabled)
                    else -> stringResource(id = R.string.chip_question_mode)
                },
                invertColor = isQuestion,
                onClick = if (enabled) onOpenQuestion else null
            )
        }
        item(key = "options") {
            Chip(
                text = visibilityLabel,
                invertColor = hasCustomOptions,
                onClick = if (enabled) onOpenPublishOptions else null
            )
        }
    }
}

@Composable
private fun SelectedVideoBar(
    video: SelectedVideo,
    enabled: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val durationText = formatVideoDurationSeconds(video.durationSeconds)
    val sizeMb = if (video.fileSizeBytes > 0L) {
        formatVideoSize(video.fileSizeBytes)
    } else {
        ""
    }
    val meta = listOf(durationText, "${video.width}×${video.height}", sizeMb)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ExtendedTheme.colors.chip.copy(alpha = 0.7f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Videocam,
            contentDescription = null,
            tint = ExtendedTheme.colors.accent,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = "${video.displayName.ifBlank { stringResource(id = R.string.label_selected_video) }} ($meta)",
            style = MaterialTheme.typography.caption,
            color = ExtendedTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(id = R.string.btn_remove_video),
                tint = ExtendedTheme.colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun NewThreadHeader(
    title: String,
    isSubmitting: Boolean,
    canSubmit: Boolean,
    draftCount: Int,
    onClose: () -> Unit,
    onOpenDrafts: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(id = R.string.btn_close)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.subtitle1,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onOpenDrafts, enabled = !isSubmitting) {
            BadgedBox(
                badge = {
                    if (draftCount > 0) {
                        Badge(
                            backgroundColor = ExtendedTheme.colors.accent,
                            contentColor = ExtendedTheme.colors.onAccent,
                        ) {
                            Text(
                                text = "$draftCount",
                                style = MaterialTheme.typography.caption
                            )
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Outlined.Drafts,
                    contentDescription = stringResource(id = R.string.title_draft_box_short)
                )
            }
        }
        if (isSubmitting) {
            CircularProgressIndicator(
                modifier = Modifier
                    .padding(12.dp)
                    .size(24.dp),
                strokeWidth = 2.dp,
                color = ExtendedTheme.colors.accent
            )
        } else {
            IconButton(onClick = onSubmit, enabled = canSubmit) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(id = R.string.btn_post)
                )
            }
        }
    }
}

@Composable
private fun RiskWarningDialog(onCancel: () -> Unit) {
    val context = LocalContext.current
    val dialogState = rememberDialogState()
    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_new_thread_warning)) },
        buttons = {
            DialogPositiveButton(text = stringResource(id = R.string.btn_continue_new_thread))
            DialogNegativeButton(
                text = stringResource(id = R.string.btn_cancel_new_thread),
                onClick = onCancel
            )
        },
    ) {
        Text(
            text = stringResource(id = R.string.message_new_thread_warning),
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
    LaunchedEffect(Unit) {
        if (context.appPreferences.postOrReplyWarning) dialogState.show()
    }
}
