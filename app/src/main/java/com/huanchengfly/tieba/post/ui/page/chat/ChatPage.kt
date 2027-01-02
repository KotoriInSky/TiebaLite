package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.components.voice.RecordedVoice
import com.huanchengfly.tieba.post.models.database.PrivateChatPeer
import com.huanchengfly.tieba.post.models.database.PrivateMessage
import com.huanchengfly.tieba.post.repository.ChatConnection
import com.huanchengfly.tieba.post.repository.PrivateMessageRepository
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.page.pictureeditor.replacePicture
import com.huanchengfly.tieba.post.ui.page.reply.EmoticonPanel
import com.huanchengfly.tieba.post.ui.page.reply.ImagePanel
import com.huanchengfly.tieba.post.ui.page.reply.ImageUpload
import com.huanchengfly.tieba.post.ui.page.reply.ImageUploads
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPanelType
import com.huanchengfly.tieba.post.ui.page.reply.VoicePanel
import com.huanchengfly.tieba.post.ui.page.reply.noImageUploads
import com.huanchengfly.tieba.post.ui.page.reply.rememberImagePanelActions
import com.huanchengfly.tieba.post.ui.page.reply.rememberVoiceRecorder
import com.huanchengfly.tieba.post.ui.page.reply.uploadPictures
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.MyBackHandler
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.KeyboardSpaceBox
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.rememberKeyboardSpace
import com.huanchengfly.tieba.post.utils.StringUtil
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatViewModel(peerId: Long) : ViewModel() {
    /** Newest first. */
    val messages = PrivateMessageRepository.messages(peerId)
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), persistentListOf())

    var isRefreshing by mutableStateOf(false)
        private set

    /** Recorded but not sent yet */
    var voice by mutableStateOf<RecordedVoice?>(null)
        private set

    var isSendingVoice by mutableStateOf(false)
        private set

    fun onVoiceRecorded(voice: RecordedVoice) {
        removeVoice()
        this.voice = voice
    }

    fun removeVoice() {
        voice?.delete()
        voice = null
    }

    fun sendVoice(peer: PrivateChatPeer) {
        val voice = voice ?: return
        if (isSendingVoice) return
        isSendingVoice = true
        viewModelScope.launch {
            // After a failure it is still there to be sent again
            if (PrivateMessageRepository.sendVoice(peer, voice)) this@ChatViewModel.voice = null
            isSendingVoice = false
        }
    }

    /** Picked but not sent yet */
    var images by mutableStateOf<ImmutableList<String>>(persistentListOf())
        private set

    var isOriginImage by mutableStateOf(false)

    var uploads by mutableStateOf(noImageUploads())
        private set

    var isSendingImages by mutableStateOf(false)
        private set

    fun addImages(uris: List<String>) {
        images = (images + uris).distinct().take(MAX_IMAGES).toImmutableList()
    }

    fun removeImage(index: Int) {
        images.getOrNull(index)?.let(::removeImage)
    }

    fun replaceImage(original: String, edited: String) {
        images = images.replacePicture(original, edited).toImmutableList()
        uploads = uploads.remove(original)
    }

    private fun removeImage(image: String) {
        images = (images - image).toImmutableList()
        uploads = uploads.remove(image)
    }

    /** Every picture is a message. After a failure the rest is still there to be sent again. */
    fun sendImages(peer: PrivateChatPeer) {
        if (isSendingImages || images.isEmpty()) return
        isSendingImages = true
        viewModelScope.launch {
            // Goes on if the page is left
            withContext(NonCancellable) {
                uploadPictures(images, uploads) {
                    PrivateMessageRepository.uploadPicture(it, isOriginImage)
                }.collect { (_, image, upload) ->
                    uploads = uploads.put(image, upload)
                    when (upload) {
                        ImageUpload.Uploading -> {}
                        is ImageUpload.Failed ->
                            App.INSTANCE.toastShort(upload.error.getErrorMessage())

                        is ImageUpload.Done -> {
                            PrivateMessageRepository.sendPicture(peer, upload.result)
                            removeImage(image)
                        }
                    }
                }
                isSendingImages = false
            }
        }
    }

    override fun onCleared() {
        // Still needed if it is on its way
        if (!isSendingVoice) removeVoice()
    }

    fun refresh() {
        if (isRefreshing) return
        viewModelScope.launch {
            isRefreshing = true
            try {
                PrivateMessageRepository.refresh()
            } finally {
                isRefreshing = false
            }
        }
    }
}

@Destination
@Composable
fun ChatPage(
    peerId: Long,
    navigator: DestinationsNavigator,
    name: String = "",
    portrait: String = "",
    official: Boolean = false,
    userName: String? = null,
) {
    val viewModel = viewModel { ChatViewModel(peerId) }
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val peer = remember(peerId, name, portrait, userName) {
        PrivateChatPeer(uid = peerId, name = name, portrait = portrait, userName = userName)
    }
    val context = LocalContext.current
    val newestId = messages.firstOrNull()?.id

    LaunchedEffect(newestId) {
        if (newestId != null) PrivateMessageRepository.markRead(peerId)
    }
    LaunchedEffect(Unit) {
        PrivateMessageRepository.sendErrors.collect { context.toastShort(it) }
    }

    ProvideNavigator(navigator = navigator) {
        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                Toolbar(
                    title = {
                        Text(
                            text = peer.displayName(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                navigator.navigate(UserProfilePageDestination(peerId))
                            }
                        )
                    },
                    navigationIcon = { BackNavigationIcon { navigator.navigateUp() } },
                    actions = {
                        RefreshAction(
                            isRefreshing = viewModel.isRefreshing,
                            onRefresh = viewModel::refresh
                        )
                    }
                )
            },
            modifier = Modifier.fillMaxSize()
        ) { paddingValues ->
            ChatConnectionContent(
                onDecline = { navigator.navigateUp() },
                modifier = Modifier.padding(paddingValues)
            ) { connection ->
                val isCaughtUp by rememberIsCaughtUp(connection == ChatConnection.Online)
                Column(modifier = Modifier.fillMaxSize()) {
                    MessageList(
                        messages = messages,
                        key = { it.id },
                        timeSeconds = { it.timeSeconds },
                        isOwn = { it.outgoing && it.status != PrivateMessage.STATUS_SENT },
                        isCaughtUp = isCaughtUp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) { message ->
                        MessageItem(message = message, peer = peer)
                    }
                    if (!official) {
                        MessageInput(
                            canSend = connection == ChatConnection.Online,
                            onSend = { text, clear ->
                                PrivateMessageRepository.sendText(peer, text)
                                clear()
                            },
                            voiceInput = VoiceInput(
                                voice = viewModel.voice,
                                isSending = viewModel.isSendingVoice,
                                onRecorded = viewModel::onVoiceRecorded,
                                onRemove = viewModel::removeVoice,
                                onSend = { viewModel.sendVoice(peer) }
                            ),
                            imageInput = ImageInput(
                                images = viewModel.images,
                                uploads = viewModel.uploads,
                                isOriginImage = viewModel.isOriginImage,
                                isSending = viewModel.isSendingImages,
                                onAdd = viewModel::addImages,
                                onRemove = viewModel::removeImage,
                                onReplace = viewModel::replaceImage,
                                onIsOriginImageChange = { viewModel.isOriginImage = it },
                                onSend = { viewModel.sendImages(peer) }
                            )
                        )
                    }
                }
            }
        }
    }
}

/** Whether the messages that were missed are on the screen. */
@Composable
private fun rememberIsCaughtUp(isOnline: Boolean): State<Boolean> {
    val lifecycleOwner = LocalLifecycleOwner.current
    return produceState(initialValue = false, isOnline, lifecycleOwner) {
        if (!isOnline) return@produceState
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                // They were fetched before it went online, but have yet to be read from the device
                delay(READ_MISSED_MILLIS)
                value = true
                awaitCancellation()
            } finally {
                value = false
            }
        }
    }
}

private const val READ_MISSED_MILLIS = 1_000L

/** The arrow turns until the refresh is done, and always finishes its last turn. */
@Composable
private fun RefreshAction(isRefreshing: Boolean, onRefresh: () -> Unit) {
    val rotation = remember { Animatable(0f) }
    val stillRefreshing by rememberUpdatedState(isRefreshing)
    LaunchedEffect(isRefreshing) {
        // Goes on from where it was when the refresh ends in the middle of a turn
        if (!isRefreshing && rotation.value == 0f) return@LaunchedEffect
        do {
            rotation.animateTo(360f, tween(((360 - rotation.value) * 2).toInt(), easing = LinearEasing))
            rotation.snapTo(0f)
        } while (stillRefreshing)
    }
    IconButton(onClick = onRefresh) {
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = stringResource(id = R.string.btn_refresh),
            tint = ExtendedTheme.colors.onTopBar,
            modifier = Modifier.graphicsLayer { rotationZ = rotation.value }
        )
    }
}

@Composable
private fun MessageItem(message: PrivateMessage, peer: PrivateChatPeer) {
    val navigator = LocalNavigator.current
    val content = remember(message.type, message.content) {
        ChatContent.parse(message.type, message.content)
    }
    MessageRow(
        outgoing = message.outgoing,
        leading = {
            if (message.outgoing) {
                SendStatus(message)
            } else {
                Avatar(
                    data = StringUtil.getAvatarUrl(peer.portrait),
                    size = Sizes.Small,
                    contentDescription = null,
                    modifier = Modifier.clickable {
                        navigator.navigate(UserProfilePageDestination(peer.uid))
                    }
                )
            }
        }
    ) {
        MessageBubble(content = content, outgoing = message.outgoing)
    }
}

@Composable
private fun SendStatus(message: PrivateMessage) {
    AnimatedContent(
        targetState = message.status,
        transitionSpec = {
            (fadeIn(tween(MESSAGE_ANIMATION_MILLIS)) + scaleIn(tween(MESSAGE_ANIMATION_MILLIS)))
                .togetherWith(fadeOut(tween(MESSAGE_ANIMATION_MILLIS)))
        },
        contentAlignment = Alignment.Center,
        label = "SendStatus"
    ) { status ->
        when (status) {
            PrivateMessage.STATUS_SENDING -> CircularProgressIndicator(
                color = ExtendedTheme.colors.textSecondary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )

            PrivateMessage.STATUS_FAILED -> IconButton(
                onClick = { PrivateMessageRepository.resend(message) },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = stringResource(id = R.string.button_chat_resend),
                    tint = MaterialTheme.colors.error
                )
            }
        }
    }
}

internal class VoiceInput(
    val voice: RecordedVoice?,
    val isSending: Boolean,
    val onRecorded: (RecordedVoice) -> Unit,
    val onRemove: () -> Unit,
    val onSend: () -> Unit,
)

internal class ImageInput(
    val images: ImmutableList<String>,
    val uploads: ImageUploads,
    val isOriginImage: Boolean,
    val isSending: Boolean,
    val onAdd: (List<String>) -> Unit,
    val onRemove: (index: Int) -> Unit,
    val onReplace: (original: String, edited: String) -> Unit,
    val onIsOriginImageChange: (Boolean) -> Unit,
    val onSend: () -> Unit,
)

/**
 * The text stays until [onSend] calls the function it is given. Voices and pictures are messages
 * of their own, and can only be sent where there is a [voiceInput] or [imageInput].
 */
@Composable
internal fun MessageInput(
    canSend: Boolean,
    onSend: (text: String, clear: () -> Unit) -> Unit,
    voiceInput: VoiceInput? = null,
    imageInput: ImageInput? = null,
) {
    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    var panel by rememberSaveable { mutableStateOf(ReplyPanelType.NONE) }
    val focusManager = LocalFocusManager.current
    val keyboardSpace = rememberKeyboardSpace(waitForKeyboard = false)

    val recorder = voiceInput?.let { rememberVoiceRecorder(it.onRecorded) }
    val imagePanelActions = imageInput?.let { currentImageInput ->
        rememberImagePanelActions(
            onNewImageSelected = { uris ->
                currentImageInput.onAdd(uris.map { it.toString() })
            },
            onReplaceImage = currentImageInput.onReplace,
            onRestoreImagePanel = {
                panel = ReplyPanelType.IMAGE
                keyboardSpace.showPanel()
                focusManager.clearFocus()
            }
        )
    }
    val sendsVoice = panel == ReplyPanelType.VOICE && voiceInput?.voice != null
    val sendsImages = panel == ReplyPanelType.IMAGE && imageInput?.images?.isNotEmpty() == true
    val isSending = sendsVoice && voiceInput?.isSending == true ||
            sendsImages && imageInput?.isSending == true

    fun closePanel() {
        panel = ReplyPanelType.NONE
        keyboardSpace.release()
    }

    fun togglePanel(type: ReplyPanelType) {
        if (panel == type) {
            closePanel()
        } else {
            panel = type
            keyboardSpace.showPanel()
            focusManager.clearFocus()
        }
    }

    LaunchedEffect(Unit) {
        // Restored after the page was left with the panel open
        if (panel != ReplyPanelType.NONE) keyboardSpace.showPanel()
    }
    LaunchedEffect(panel) {
        // Nobody would see that it still records
        if (panel != ReplyPanelType.VOICE) recorder?.finish()
    }
    MyBackHandler(enabled = panel != ReplyPanelType.NONE) { closePanel() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        IconButton(
            onClick = { togglePanel(ReplyPanelType.EMOJI) },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.EmojiEmotions,
                contentDescription = stringResource(id = R.string.insert_emotions),
                tint = if (panel == ReplyPanelType.EMOJI) ExtendedTheme.colors.accent
                else ExtendedTheme.colors.text
            )
        }
        if (imageInput != null) {
            IconButton(
                onClick = { togglePanel(ReplyPanelType.IMAGE) },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.InsertPhoto,
                    contentDescription = stringResource(id = R.string.insert_photo),
                    // Also shows that there are pictures that were not sent
                    tint = if (panel == ReplyPanelType.IMAGE || imageInput.images.isNotEmpty()) {
                        ExtendedTheme.colors.accent
                    } else {
                        ExtendedTheme.colors.text
                    }
                )
            }
        }
        if (voiceInput != null) {
            IconButton(
                onClick = { togglePanel(ReplyPanelType.VOICE) },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardVoice,
                    contentDescription = stringResource(id = R.string.insert_voice),
                    // Also shows that there is a voice that was not sent
                    tint = if (panel == ReplyPanelType.VOICE || voiceInput.voice != null) {
                        ExtendedTheme.colors.accent
                    } else {
                        ExtendedTheme.colors.text
                    }
                )
            }
        }
        BasicTextField(
            value = input,
            onValueChange = { input = it },
            textStyle = LocalTextStyle.current.copy(color = ExtendedTheme.colors.text),
            cursorBrush = SolidColor(ExtendedTheme.colors.accent),
            maxLines = 5,
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (input.text.isEmpty()) {
                        Text(
                            text = stringResource(id = R.string.hint_chat_input),
                            color = ExtendedTheme.colors.textSecondary
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(ExtendedTheme.colors.chip)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .onFocusChanged {
                    if (it.isFocused && panel != ReplyPanelType.NONE) {
                        panel = ReplyPanelType.NONE
                        keyboardSpace.waitForKeyboard()
                    }
                }
        )
        IconButton(
            onClick = {
                when {
                    sendsVoice -> voiceInput?.onSend?.invoke()
                    sendsImages -> imageInput?.onSend?.invoke()
                    else -> onSend(input.text.trim()) { input = TextFieldValue() }
                }
            },
            enabled = canSend && if (sendsVoice || sendsImages) {
                !isSending
            } else {
                input.text.isNotBlank() && recorder?.isRecording != true
            },
            modifier = Modifier.size(40.dp)
        ) {
            if (isSending) {
                CircularProgressIndicator(
                    color = ExtendedTheme.colors.textSecondary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(id = R.string.button_chat_send)
                )
            }
        }
    }
    KeyboardSpaceBox(space = keyboardSpace) {
        if (panel == ReplyPanelType.EMOJI) {
            EmoticonPanel(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp),
                onEmoticonClick = { input = input.insert("#(${it.name})") }
            )
        } else if (panel == ReplyPanelType.IMAGE && imageInput != null && imagePanelActions != null) {
            ImagePanel(
                selectedImages = imageInput.images,
                actions = imagePanelActions,
                onRemoveImage = imageInput.onRemove,
                isOriginImage = imageInput.isOriginImage,
                onIsOriginImageChange = imageInput.onIsOriginImageChange,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(16.dp),
                uploads = imageInput.uploads,
                enabled = !imageInput.isSending
            )
        } else if (panel == ReplyPanelType.VOICE && voiceInput != null && recorder != null) {
            VoicePanel(
                recorder = recorder,
                voice = voiceInput.voice,
                onRemove = voiceInput.onRemove,
                enabled = !voiceInput.isSending,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(16.dp)
            )
        }
    }
}

private const val MAX_IMAGES = 9

/** Replaces the selection and puts the cursor behind the new [content]. */
internal fun TextFieldValue.insert(content: String): TextFieldValue = TextFieldValue(
    text = text.replaceRange(selection.min, selection.max, content),
    selection = TextRange(selection.min + content.length)
)
