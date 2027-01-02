package com.huanchengfly.tieba.post.ui.page.reply

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Badge
import androidx.compose.material.BadgedBox
import androidx.compose.material.Checkbox
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.InsertPhoto
import androidx.compose.material.icons.outlined.KeyboardVoice
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog as PlatformDialog
import androidx.core.widget.addTextChangedListener
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.github.panpf.sketch.compose.AsyncImage
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.emitGlobalEvent
import com.huanchengfly.tieba.post.arch.onEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.models.database.Draft
import com.huanchengfly.tieba.post.pxToDpFloat
import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import com.huanchengfly.tieba.post.repository.toContentTag
import com.huanchengfly.tieba.post.toMD5
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.destinations.ReplyPageDestination
import com.huanchengfly.tieba.post.ui.page.pictureeditor.EditPictureContract
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPanelType.EMOJI
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPanelType.IMAGE
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPanelType.NONE
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPanelType.VOICE
import com.huanchengfly.tieba.post.ui.utils.imeNestedScroll
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.MyBackHandler
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.EditorSheetStyle
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.FittedEditorSheet
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.KeyboardSpace
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.KeyboardSpaceBox
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.SubmitFailureDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.rememberEditorSheetState
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.rememberKeyboardSpace
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.edittext.widget.UndoableEditText
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.Emoticon
import com.huanchengfly.tieba.post.utils.EmoticonManager
import com.huanchengfly.tieba.post.utils.PickMediasRequest
import com.huanchengfly.tieba.post.utils.PostImageFile
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.TiebaEmoticons
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.hideKeyboard
import com.huanchengfly.tieba.post.utils.showKeyboard
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import org.litepal.LitePal
import org.litepal.extension.deleteAllAsync
import org.litepal.extension.findFirstAsync
import java.util.UUID
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ReplyArgs(
    val forumId: Long,
    val forumName: String,
    val threadId: Long,
    val postId: Long? = null,
    val subPostId: Long? = null,
    val replyUserId: Long? = null,
    val replyUserName: String? = null,
    val replyUserPortrait: String? = null,
    val tbs: String? = null,
)

/**
 * The content of a reply as the server expects it. The pictures of [imageTags] come after the text,
 * and a reply to a sub post begins with whom it is for.
 */
internal fun buildReplyContent(
    text: String,
    imageTags: List<String> = emptyList(),
    subPostId: Long? = null,
    replyUserName: String? = null,
    replyUserPortrait: String? = null,
): String {
    val content = (listOf(text) + imageTags).joinToString("\n")
    val isToSubPost = subPostId != null && subPostId != 0L
    return if (!isToSubPost || replyUserName == null || replyUserPortrait == null) {
        content
    } else {
        "回复 #(reply, ${replyUserPortrait}, ${replyUserName}) :$content"
    }
}

/** Reserved right from the start, so that the sheet opens at its final position. */
@Composable
private fun rememberReplyKeyboardSpace(): KeyboardSpace {
    val context = LocalContext.current
    // With the warning in front the keyboard has to wait
    return rememberKeyboardSpace(
        waitForKeyboard = remember { !context.appPreferences.postOrReplyWarning }
    )
}

@Composable
fun ReplyDialog(
    args: ReplyArgs,
    state: DialogState = rememberDialogState(),
) {
    if (!state.show) return
    val parentOwner = checkNotNull(LocalViewModelStoreOwner.current) {
        "No ViewModelStoreOwner was provided via LocalViewModelStoreOwner"
    }
    val dialogViewModelStoreOwner = remember(parentOwner) {
        val store = ViewModelStore()
        if (parentOwner is HasDefaultViewModelProviderFactory) {
            object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
                override val viewModelStore: ViewModelStore = store
                override val defaultViewModelProviderFactory: ViewModelProvider.Factory
                    get() = parentOwner.defaultViewModelProviderFactory
                override val defaultViewModelCreationExtras: CreationExtras
                    get() = parentOwner.defaultViewModelCreationExtras
            }
        } else {
            object : ViewModelStoreOwner {
                override val viewModelStore: ViewModelStore = store
            }
        }
    }
    DisposableEffect(dialogViewModelStoreOwner) {
        onDispose {
            dialogViewModelStoreOwner.viewModelStore.clear()
        }
    }
    val sheetState = rememberEditorSheetState()
    CompositionLocalProvider(LocalViewModelStoreOwner provides dialogViewModelStoreOwner) {
        PlatformDialog(
            onDismissRequest = { sheetState.close() },
            properties = EditorSheetStyle.properties
        ) {
            val keyboardSpace = rememberReplyKeyboardSpace()
            FittedEditorSheet(
                state = sheetState,
                keyboardSpace = keyboardSpace,
                onBack = { sheetState.close() },
                onClosed = { state.show = false }
            ) { dragModifier, fillHeight ->
                ReplyPageContent(
                    viewModel = pageViewModel<ReplyViewModel>(),
                    onBack = { sheetState.close() },
                    forumId = args.forumId,
                    forumName = args.forumName,
                    threadId = args.threadId,
                    postId = args.postId,
                    subPostId = args.subPostId,
                    replyUserId = args.replyUserId,
                    replyUserName = args.replyUserName,
                    replyUserPortrait = args.replyUserPortrait,
                    tbs = args.tbs,
                    keyboardSpace = keyboardSpace,
                    modifier = if (fillHeight) Modifier.weight(1f) else Modifier,
                    fillHeight = fillHeight,
                    headerModifier = dragModifier,
                    isDialog = true
                )
            }
        }
    }
}

@OptIn(
    ExperimentalLayoutApi::class,
    FlowPreview::class
)
@Composable
internal fun ReplyPageContent(
    viewModel: ReplyViewModel,
    keyboardSpace: KeyboardSpace,
    onBack: () -> Unit,
    forumId: Long,
    forumName: String,
    threadId: Long,
    postId: Long? = null,
    subPostId: Long? = null,
    replyUserId: Long? = null,
    replyUserName: String? = null,
    replyUserPortrait: String? = null,
    tbs: String? = null,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    fillHeight: Boolean = false,
    isDialog: Boolean = false,
) {
    val hash = remember(forumId, threadId, postId, subPostId) {
        "${threadId}_${postId}_${subPostId}".toMD5()
    }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val curTbs = remember(tbs) { tbs ?: AccountUtil.getAccountInfo { this.tbs }.orEmpty() }

    val isUploading by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::isUploading,
        initial = false
    )
    val isSending by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::isSending,
        initial = false
    )
    val failure by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::failure,
        initial = null
    )
    val isReplying by remember { derivedStateOf { isUploading || isSending } }
    val replySuccess by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::replySuccess,
        initial = false
    )
    val curKeyboardType by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::replyPanelType,
        initial = NONE
    )
    val selectedImageList by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::selectedImageList,
        initial = persistentListOf()
    )
    val isOriginImage by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::isOriginImage,
        initial = false
    )
    val uploads by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::uploads,
        initial = noImageUploads()
    )

    val voice by viewModel.uiState.collectPartialAsState(
        prop1 = ReplyUiState::voice,
        initial = null
    )
    val recorder = rememberVoiceRecorder { viewModel.send(ReplyUiIntent.SetVoice(it)) }
    LaunchedEffect(curKeyboardType) {
        // Nobody would see that it still records
        if (curKeyboardType != VOICE) recorder.finish()
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    var initialText by remember { mutableStateOf("") }
    var waitEditTextToSet by remember { mutableStateOf(false) }
    var editTextView by remember { mutableStateOf<UndoableEditText?>(null) }
    // A reply to a floor becomes a sub post, where the pictures stay behind the text
    val hasInlinePictures = postId == null || postId == 0L
    var inlinePictures by remember { mutableStateOf<InlinePictures?>(null) }
    val picturePlaceholder = ExtendedTheme.colors.chip.toArgb()
    fun getText(): String {
        return editTextView?.text?.toString().orEmpty()
    }

    /** @param imageTags the markup of each uploaded picture */
    fun getReplyContent(imageTags: Map<String, String> = emptyMap()): String = buildReplyContent(
        text = if (hasInlinePictures) {
            fillPictureMarks(getText(), viewModel.pictureMarks.toMap(), imageTags)
        } else {
            getText()
        },
        imageTags = if (hasInlinePictures) emptyList() else imageTags.values.toList(),
        subPostId = subPostId,
        replyUserName = replyUserName,
        replyUserPortrait = replyUserPortrait
    )

    fun setText(text: String) {
        if (editTextView != null) {
            editTextView?.setText(StringUtil.getEmoticonContent(editTextView!!, text))
            editTextView?.setSelection(text.length)
        } else {
            initialText = text
            waitEditTextToSet = true
        }
    }

    fun insertText(text: String) {
        editTextView?.apply {
            val start = selectionStart.coerceAtLeast(0)
            this.text?.insert(start, text)
            this.setText(StringUtil.getEmoticonContent(this, this.text))
            setSelection(start + text.length)
        }
    }

    val curTextFlow = remember { MutableStateFlow("") }
    val curText by curTextFlow.collectAsState()
    LaunchedEffect(Unit) {
        curTextFlow
            .sample(500)
            .distinctUntilChanged()
            .collect {
                Log.i("ReplyPage", "collect: $it")
                if (!replySuccess) {
                    thread {
                        Draft(hash, withoutPictures(it)).saveOrUpdate("hash = ?", hash)
                    }
                }
            }
    }
    LaunchedEffect(Unit) {
        if (viewModel.text.isNotEmpty()) {
            setText(viewModel.text)
            return@LaunchedEffect
        }
        LitePal.where("hash = ?", hash).findFirstAsync<Draft?>()
            .listen {
                if (it != null) {
                    setText(it.content)
                }
            }
    }
    val textLength by remember { derivedStateOf { withoutPictures(curText).length } }
    val isTextEmpty by remember { derivedStateOf { curText.isEmpty() } }

    viewModel.onEvent<ReplyUiEvent.ReplySuccess> {
        if (it.expInc.isEmpty()) {
            context.toastShort(R.string.toast_reply_success_default)
        } else {
            context.toastShort(R.string.toast_reply_success, it.expInc)
        }
        LitePal.deleteAllAsync<Draft>("hash = ?", hash).listen { onBack() }
    }

    var waitUploadSuccessToSend by remember { mutableStateOf(false) }
    var uploadingImages by remember { mutableStateOf(emptyList<String>()) }
    viewModel.onEvent<ReplyUiEvent.UploadSuccess> {
        if (waitUploadSuccessToSend) {
            waitUploadSuccessToSend = false
            viewModel.send(
                ReplyUiIntent.Send(
                    getReplyContent(
                        uploadingImages
                            .zip(it.resultList.map { image -> image.toContentTag() })
                            .toMap()
                    ),
                    forumId,
                    forumName,
                    threadId,
                    curTbs,
                    postId,
                    subPostId,
                    replyUserId,
                    viewModel.uiState.value.voice,
                )
            )
        }
    }

    val showWarning = remember { context.appPreferences.postOrReplyWarning }

    fun showKeyboard() {
        editTextView?.apply {
            showKeyboard(context, this)
            requestFocus()
        }
        keyboardController?.show()
    }

    fun hideKeyboard() {
        editTextView?.apply {
            hideKeyboard(context, this)
            clearFocus()
        }
        keyboardController?.hide()
    }

    fun switchToPanel(type: ReplyPanelType) {
        if (curKeyboardType == type || type == NONE) {
            if (curKeyboardType != NONE) {
                keyboardSpace.waitForKeyboard()
                showKeyboard()
            }
            viewModel.send(ReplyUiIntent.SwitchPanel(NONE))
        } else {
            keyboardSpace.showPanel()
            hideKeyboard()
            viewModel.send(ReplyUiIntent.SwitchPanel(type))
        }
    }

    val imagePanelActions = rememberImagePanelActions(
        onNewImageSelected = { uris ->
            val images = uris.map { it.toString() }
            inlinePictures?.insert(images)
                ?: viewModel.send(ReplyUiIntent.AddImage(images))
        },
        onReplaceImage = { original, edited ->
            inlinePictures?.replace(original, edited)
                ?: viewModel.send(ReplyUiIntent.ReplaceImage(original, edited))
        },
        onRestoreImagePanel = {
            keyboardSpace.showPanel()
            hideKeyboard()
            viewModel.send(ReplyUiIntent.SwitchPanel(IMAGE))
        }
    )

    MyBackHandler(
        enabled = curKeyboardType != NONE,
        currentScreen = ReplyPageDestination.takeUnless { isDialog }
    ) {
        switchToPanel(NONE)
    }

    val textMeasurer = rememberTextMeasurer()

    val minResult = textMeasurer.measure(
        AnnotatedString("\n\n"),
        style = LocalTextStyle.current
    ).size.height.pxToDpFloat().dp

    val maxResult = textMeasurer.measure(
        AnnotatedString("\n\n\n\n\n"),
        style = LocalTextStyle.current
    ).size.height.pxToDpFloat().dp +
            // Room for a picture and the text around it
            if (hasInlinePictures && selectedImageList.isNotEmpty()) {
                InlinePictures.LINE_HEIGHT_DP.dp
            } else {
                0.dp
            }

    val canSend by remember {
        derivedStateOf {
            !recorder.isRecording &&
                    (!isTextEmpty || selectedImageList.isNotEmpty() || voice != null)
        }
    }

    val textFieldScrollState = rememberScrollState()
    val mentionDialogState = rememberDialogState()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Bottom
    ) {
        Row(
            modifier = headerModifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(id = R.string.title_reply),
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "$textLength",
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary
            )
        }
        VerticalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        Box(
            modifier = Modifier
                .then(if (fillHeight) Modifier.weight(1f) else Modifier.wrapContentHeight())
                .fillMaxWidth()
                // The text view is only as high as its text
                .pointerInput(Unit) { detectTapGestures { showKeyboard() } }
                .imeNestedScroll(textFieldScrollState),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .then(
                        if (fillHeight) {
                            Modifier.fillMaxHeight()
                        } else {
                            Modifier.requiredHeightIn(min = minResult, max = maxResult)
                        }
                    )
                    .verticalScroll(textFieldScrollState)
            ) {
                AndroidView(
                    factory = { ctx ->
                        (View.inflate(
                            ctx,
                            R.layout.layout_reply_edit_text,
                            null
                        ) as UndoableEditText).apply {
                            editTextView = this
                            if (subPostId != null && subPostId != 0L && replyUserName != null) {
                                hint = ctx.getString(R.string.hint_reply, replyUserName)
                            }
                            setOnFocusChangeListener { _, hasFocus ->
                                if (hasFocus) {
                                    switchToPanel(NONE)
                                }
                            }
                            setOnMentionTypedListener {
                                hideKeyboard()
                                mentionDialogState.show()
                            }
                            addTextChangedListener(
                                afterTextChanged = {
                                    viewModel.text = it?.toString().orEmpty()
                                    coroutineScope.launch {
                                        curTextFlow.emit(it?.toString() ?: "")
                                    }
                                }
                            )
                            if (hasInlinePictures) {
                                inlinePictures = InlinePictures(
                                    editText = this,
                                    marks = viewModel.pictureMarks,
                                    scope = coroutineScope,
                                    placeholderColor = picturePlaceholder,
                                    maxImages = ReplyUiState.MAX_IMAGES,
                                    onImagesChange = { viewModel.send(ReplyUiIntent.SetImages(it)) }
                                )
                            }
                            if (waitEditTextToSet) {
                                waitEditTextToSet = false
                                this.setText(StringUtil.getEmoticonContent(this, initialText))
                                this.setSelection(initialText.length)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(align = Alignment.Top)
                )
            }
//            BaseTextField(
//                value = text,
//                onValueChange = { text = it },
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(16.dp)
//                    .requiredHeightIn(min = minResult, max = maxResult)
//                    .focusRequester(focusRequester)
//                    .verticalScroll(textFieldScrollState)
//                    .onFocusChanged {
//                        Log.i("ReplyPage", "onFocusChanged: $it")
//                        if (it.hasFocus) {
//                            switchToKeyboard(NONE)
//                        }
//                    },
//                placeholder = { Text(text = stringResource(id = R.string.tip_reply)) },
//            )
        }
        Row(
            modifier = headerModifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            IconButton(
                onClick = { switchToPanel(EMOJI) },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.EmojiEmotions,
                    contentDescription = stringResource(id = R.string.insert_emotions),
                    modifier = Modifier.size(24.dp)
                )
            }
            IconButton(
                onClick = {
                    if (curKeyboardType == NONE) hideKeyboard()
                    mentionDialogState.show()
                },
                enabled = !isReplying,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AlternateEmail,
                    contentDescription = stringResource(id = R.string.insert_mention),
                    modifier = Modifier.size(24.dp)
                )
            }
            IconButton(
                onClick = { switchToPanel(IMAGE) },
                modifier = Modifier.size(24.dp)
            ) {
                BadgedBox(
                    badge = {
                        if (selectedImageList.isNotEmpty()) {
                            Badge(
                                backgroundColor = ExtendedTheme.colors.accent,
                                contentColor = ExtendedTheme.colors.onAccent,
                            ) {
                                Text(
                                    text = "${selectedImageList.size}",
                                    style = MaterialTheme.typography.caption
                                )
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.InsertPhoto,
                        contentDescription = stringResource(id = R.string.insert_photo),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            IconButton(
                onClick = { switchToPanel(VOICE) },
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
                        contentDescription = stringResource(id = R.string.insert_voice),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (isReplying) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = ExtendedTheme.colors.primary
                )
            } else {
                IconButton(
                    onClick = {
                        val images = if (hasInlinePictures) {
                            viewModel.pictureMarks.imagesIn(getText())
                        } else {
                            selectedImageList
                        }
                        if (images.isEmpty()) {
                            viewModel.send(
                                ReplyUiIntent.Send(
                                    content = getReplyContent(),
                                    forumId = forumId,
                                    forumName = forumName,
                                    threadId = threadId,
                                    tbs = curTbs,
                                    postId = postId,
                                    subPostId = subPostId,
                                    replyUserId = replyUserId,
                                    voice = voice
                                )
                            )
                        } else {
                            waitUploadSuccessToSend = true
                            uploadingImages = images
                            viewModel.send(
                                ReplyUiIntent.UploadImages(
                                    forumName,
                                    images,
                                    isOriginImage,
                                    viewModel.uiState.value.uploads
                                )
                            )
                        }
                    },
                    enabled = canSend,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(id = R.string.send_reply),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
        // On the box and not on the panel, which may go away while a finger is still on it
        KeyboardSpaceBox(space = keyboardSpace, modifier = headerModifier) {
            when (curKeyboardType) {
                EMOJI -> {
                    EmoticonPanel(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp),
                        onEmoticonClick = { emoticon ->
                            insertText("#(${emoticon.name})")
                        }
                    )
                }

                IMAGE -> {
                    ImagePanel(
                        selectedImages = selectedImageList,
                        actions = imagePanelActions,
                        onRemoveImage = { index ->
                            inlinePictures
                                ?.let { selectedImageList.getOrNull(index)?.let(it::remove) }
                                ?: viewModel.send(ReplyUiIntent.RemoveImage(index))
                        },
                        onMoveImageToCursor = inlinePictures?.let { it::moveToCursor },
                        isOriginImage = isOriginImage,
                        onIsOriginImageChange = {
                            viewModel.send(ReplyUiIntent.ToggleIsOriginImage(it))
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(16.dp),
                        uploads = uploads,
                        enabled = !isReplying,
                    )
                }

                VOICE -> {
                    VoicePanel(
                        recorder = recorder,
                        voice = voice,
                        onRemove = {
                            voice?.delete()
                            viewModel.send(ReplyUiIntent.SetVoice(null))
                        },
                        enabled = !isReplying,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(16.dp)
                    )
                }

                else -> {}
            }
        }
    }

    val warningDialogState = rememberDialogState()
    val windowInfo = LocalWindowInfo.current
    fun continueTyping() {
        if (curKeyboardType == NONE) coroutineScope.launch {
            // The dialog has to be gone before the keyboard can open
            snapshotFlow { windowInfo.isWindowFocused }.first { it }
            keyboardSpace.waitForKeyboard()
            showKeyboard()
        }
    }
    MentionDialog(
        dialogState = mentionDialogState,
        // Nobody was chosen, so the typed @ is only text
        onDismiss = { if (editTextView?.isMentionTyped == true) continueTyping() },
        onSelect = { mention ->
            editTextView?.removeTypedMention()
            insertText(mention)
            continueTyping()
        }
    )
    LaunchedEffect(editTextView) {
        if (editTextView == null) return@LaunchedEffect
        // A window without focus cannot open the keyboard
        snapshotFlow { windowInfo.isWindowFocused && !warningDialogState.show }.first { it }
        if (curKeyboardType == NONE) {
            keyboardSpace.waitForKeyboard()
            showKeyboard()
        } else {
            keyboardSpace.showPanel()
        }
    }
    DisposableEffect(editTextView) {
        onDispose {
            if (editTextView != null) {
                hideKeyboard()
            }
        }
    }

    fun getDispatchUri(): Uri {
        return if (postId != null) {
            Uri.parse("com.baidu.tieba://unidispatch/pb?obj_locate=comment_lzl_cut_guide&obj_source=wise&obj_name=index&obj_param2=chrome&has_token=0&qd=scheme&refer=tieba.baidu.com&wise_sample_id=3000232_2&hightlight_anchor_pid=${postId}&is_anchor_to_comment=1&comment_sort_type=0&fr=bpush&tid=${threadId}")
        } else {
            Uri.parse("com.baidu.tieba://unidispatch/pb?obj_locate=pb_reply&obj_source=wise&obj_name=index&obj_param2=chrome&has_token=0&qd=scheme&refer=tieba.baidu.com&wise_sample_id=3000232_2-99999_9&fr=bpush&tid=${threadId}")
        }
    }

    fun launchOfficialApp() {
        val intent = Intent(Intent.ACTION_VIEW).setData(getDispatchUri())
        val resolveInfos =
            context.packageManager.queryIntentActivities(
                intent,
                PackageManager.MATCH_DEFAULT_ONLY
            ).filter { it.activityInfo.packageName != context.packageName }
        try {
            if (resolveInfos.isNotEmpty()) {
                context.startActivity(intent)
            } else {
                context.toastShort(R.string.toast_official_client_not_install)
            }
        } catch (e: ActivityNotFoundException) {
            context.toastShort(R.string.toast_official_client_not_install)
        }
    }

    Dialog(
        dialogState = warningDialogState,
        title = { Text(text = stringResource(id = R.string.title_dialog_reply_warning)) },
        buttons = {
            DialogPositiveButton(
                text = stringResource(id = R.string.button_official_client_reply),
                onClick = { launchOfficialApp() }
            )
            DialogNegativeButton(text = stringResource(id = R.string.btn_continue_reply))
            DialogNegativeButton(
                text = stringResource(id = R.string.btn_cancel_reply),
                onClick = { onBack() }
            )
        },
    ) {
        Text(
            text = stringResource(id = R.string.message_dialog_reply_warning),
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }

    LaunchedEffect(Unit) {
        if (showWarning) {
            warningDialogState.show()
        }
    }

    SubmitFailureDialog(
        failure = failure,
        isReply = true,
        onDismiss = { viewModel.send(ReplyUiIntent.DismissFailure) }
    )
}

@Destination(style = EditorSheetStyle::class)
@Composable
fun ReplyPage(
    navigator: DestinationsNavigator,
    forumId: Long,
    forumName: String,
    threadId: Long,
    postId: Long? = null,
    subPostId: Long? = null,
    replyUserId: Long? = null,
    replyUserName: String? = null,
    replyUserPortrait: String? = null,
    tbs: String? = null,
    viewModel: ReplyViewModel = pageViewModel(),
) {
    val sheetState = rememberEditorSheetState()
    val keyboardSpace = rememberReplyKeyboardSpace()
    FittedEditorSheet(
        state = sheetState,
        keyboardSpace = keyboardSpace,
        onBack = { sheetState.close() },
        onClosed = { navigator.navigateUp() }
    ) { dragModifier, fillHeight ->
        ReplyPageContent(
            viewModel = viewModel,
            onBack = { sheetState.close() },
            forumId = forumId,
            forumName = forumName,
            threadId = threadId,
            postId = postId,
            subPostId = subPostId,
            replyUserId = replyUserId,
            replyUserName = replyUserName,
            replyUserPortrait = replyUserPortrait,
            tbs = tbs,
            keyboardSpace = keyboardSpace,
            modifier = if (fillHeight) Modifier.weight(1f) else Modifier,
            fillHeight = fillHeight,
            headerModifier = dragModifier
        )
    }
}

@Composable
internal fun EmoticonPanel(
    modifier: Modifier = Modifier,
    onEmoticonClick: (Emoticon) -> Unit,
) {
    Column(
        modifier = modifier
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(48.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        ) {
            items(TiebaEmoticons.panel) { emoticon ->
                AsyncImage(
                    imageUri = EmoticonManager.rememberEmoticonUri(id = emoticon.id),
                    contentDescription = stringResource(
                        id = R.string.emoticon,
                        emoticon.name
                    ),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(48.dp)
                        .padding(8.dp)
                        .clickable { onEmoticonClick(emoticon) },
                )
            }
        }
    }
}

@Stable
internal class ImagePanelActions(
    val onAddImages: (maxCount: Int) -> Unit,
    val onEditImage: (image: String) -> Unit,
)

/**
 * Registers image selection and editing listeners at the host page scope (outside conditional
 * panel composition), so returning from an opaque activity (such as the camera, system photo
 * picker, or picture editor) never drops results even if focus briefly closes the image panel.
 */
@Composable
internal fun rememberImagePanelActions(
    onNewImageSelected: (List<Uri>) -> Unit,
    onReplaceImage: (original: String, edited: String) -> Unit,
    onRestoreImagePanel: () -> Unit = {},
): ImagePanelActions {
    val requestId = rememberSaveable { UUID.randomUUID().toString() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentOnNewImageSelected by rememberUpdatedState(onNewImageSelected)
    val currentOnReplaceImage by rememberUpdatedState(onReplaceImage)
    val currentOnRestoreImagePanel by rememberUpdatedState(onRestoreImagePanel)

    onGlobalEvent<GlobalEvent.SelectedImages>(
        coroutineScope,
        filter = { it.id == requestId }
    ) { event ->
        if (event.images.isNotEmpty()) {
            currentOnNewImageSelected(event.images)
            currentOnRestoreImagePanel()
        }
    }

    val editorLauncher = rememberLauncherForActivityResult(EditPictureContract) { result ->
        if (result != null) {
            currentOnReplaceImage(result.original, result.edited)
            currentOnRestoreImagePanel()
        }
    }

    return remember(requestId, coroutineScope, context, editorLauncher) {
        ImagePanelActions(
            onAddImages = { maxCount ->
                if (maxCount > 0) {
                    coroutineScope.emitGlobalEvent(
                        GlobalEvent.StartSelectImages(
                            requestId,
                            maxCount,
                            PickMediasRequest.ImageOnly
                        )
                    )
                }
            },
            onEditImage = { image ->
                coroutineScope.launch {
                    // If it cannot be read, the editor says so
                    val isGif = withContext(Dispatchers.IO) {
                        runCatchingExceptions {
                            context.contentResolver.openInputStream(Uri.parse(image))
                                ?.use(PostImageFile::isGif)
                        }.getOrNull() == true
                    }
                    if (isGif) {
                        context.toastShort(R.string.toast_gif_not_editable)
                    } else {
                        editorLauncher.launch(image)
                    }
                }
            }
        )
    }
}

@Composable
internal fun ImagePanel(
    selectedImages: ImmutableList<String>,
    actions: ImagePanelActions,
    onRemoveImage: (Int) -> Unit,
    isOriginImage: Boolean,
    onIsOriginImageChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    uploads: ImageUploads = noImageUploads(),
    enabled: Boolean = true,
    onMoveImageToCursor: ((image: String) -> Unit)? = null,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        PickedImageRow(
            images = selectedImages,
            uploads = uploads,
            enabled = enabled,
            canAdd = selectedImages.size < 9,
            onAdd = { actions.onAddImages(9 - selectedImages.size) },
            onRemove = onRemoveImage,
            onEdit = actions.onEditImage,
            onMoveToCursor = onMoveImageToCursor,
            modifier = Modifier.fillMaxHeight(0.5f)
        )
        Row(
            modifier = Modifier
                .padding(vertical = 16.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = enabled
                ) {
                    onIsOriginImageChange(!isOriginImage)
                },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isOriginImage,
                onCheckedChange = onIsOriginImageChange,
                enabled = enabled
            )
            Text(text = stringResource(id = R.string.origin_image))
        }
    }
}