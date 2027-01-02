package com.huanchengfly.tieba.post.ui.widgets.compose.share

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.EditorSheetStyle
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.FittedEditorSheet
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.KeyboardSpaceBox
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.rememberEditorSheetState
import com.huanchengfly.tieba.post.ui.widgets.compose.editor.rememberKeyboardSpace
import com.huanchengfly.tieba.post.utils.PermissionUtils
import com.huanchengfly.tieba.post.utils.PermissionUtils.PermissionData
import com.huanchengfly.tieba.post.utils.ShareTarget
import com.huanchengfly.tieba.post.utils.ShareUtil
import com.huanchengfly.tieba.post.utils.TiebaUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shows the picture to share, and below it where it can go.
 *
 * @param card only asked for once the sheet opens
 */
@Composable
fun ShareSheet(state: DialogState, card: () -> ShareCard) {
    if (!state.show) return
    val sheetState = rememberEditorSheetState()
    // What is shared does not change while the sheet is open
    val shared = remember { card() }
    Dialog(
        onDismissRequest = { sheetState.close() },
        properties = EditorSheetStyle.properties
    ) {
        val bottomSpace = rememberKeyboardSpace(waitForKeyboard = false)
        FittedEditorSheet(
            state = sheetState,
            keyboardSpace = bottomSpace,
            onBack = { sheetState.close() },
            onClosed = { state.show = false }
        ) { dragModifier, fillHeight ->
            Text(
                text = stringResource(id = R.string.title_share),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = dragModifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            )
            ShareSheetContent(card = shared, fillHeight = fillHeight, onDone = { sheetState.close() })
            KeyboardSpaceBox(space = bottomSpace)
        }
    }
}

private enum class ShareAction { MORE, SAVE }

@Composable
private fun ColumnScope.ShareSheetContent(
    card: ShareCard,
    fillHeight: Boolean,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val images = remember { CardImages() }
    val targets by produceState<List<ShareTarget>?>(null) { value = ShareUtil.findTargets(context) }
    // Everything there is to choose from shows up at once
    val buttonsAlpha by animateFloatAsState(
        targetValue = if (targets != null) 1f else 0f,
        animationSpec = tween(200),
        label = "ShareButtons"
    )
    // The target or action that waits for the picture
    var working by remember { mutableStateOf<Any?>(null) }

    fun withPicture(key: Any, use: suspend (Bitmap) -> Unit) {
        if (working != null) return
        working = key
        scope.launch {
            try {
                use(layer.takePicture(images))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context.toastShort(R.string.toast_share_failed)
            } finally {
                working = null
            }
        }
    }

    fun send(key: Any, target: ShareTarget?) = withPicture(key) {
        ShareUtil.sendPicture(context, ShareUtil.writeForSharing(context, it), target)
        onDone()
    }

    val maxCardHeight = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = fillHeight)
            .then(if (fillHeight) Modifier else Modifier.heightIn(max = maxCardHeight))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        val cardShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .then(
                    if (ExtendedTheme.colors.isNightMode) {
                        Modifier
                            .clip(cardShape)
                            .border(0.5.dp, ExtendedTheme.colors.divider, cardShape)
                    } else {
                        Modifier.shadow(6.dp, cardShape)
                    }
                )
        ) {
            ShareCardView(
                card = card,
                images = images,
                // All of it, also what is scrolled out of sight
                modifier = Modifier.drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
            )
        }
    }
    ShareRow(alpha = { buttonsAlpha }) {
        targets.orEmpty().forEach { target ->
            ShareButton(
                text = stringResource(id = target.name),
                isWorking = working === target,
                onClick = { send(target, target) }
            ) {
                Image(
                    painter = rememberDrawablePainter(drawable = target.icon),
                    contentDescription = null,
                    modifier = Modifier
                        .size(IconSize)
                        .clip(CircleShape)
                )
            }
        }
        ShareButton(
            text = stringResource(id = R.string.share_more),
            isWorking = working == ShareAction.MORE,
            onClick = { send(ShareAction.MORE, null) }
        ) { ShareIcon(Icons.Rounded.MoreHoriz) }
    }
    ShareRow(alpha = { buttonsAlpha }) {
        ShareButton(
            text = stringResource(id = R.string.share_save_picture),
            isWorking = working == ShareAction.SAVE,
            onClick = {
                withStoragePermission(context) {
                    withPicture(ShareAction.SAVE) {
                        val folder = ShareUtil.saveToGallery(context, it)
                        context.toastShort(context.getString(R.string.toast_photo_saved, folder))
                        onDone()
                    }
                }
            }
        ) { ShareIcon(Icons.Rounded.Download) }
        ShareButton(
            text = stringResource(id = R.string.share_link),
            onClick = {
                TiebaUtil.shareText(context, card.url, card.linkTitle(context))
                onDone()
            }
        ) { ShareIcon(Icons.Rounded.Link) }
        ShareButton(
            text = stringResource(id = R.string.title_copy_link),
            onClick = {
                TiebaUtil.copyText(context, card.url)
                onDone()
            }
        ) { ShareIcon(Icons.Rounded.ContentCopy) }
    }
}

private fun ShareCard.linkTitle(context: Context): String? = when (this) {
    is ThreadShareCard -> title.ifBlank { text.lineSequence().first().take(50) }.ifBlank { null }
    is ForumShareCard -> context.getString(R.string.title_forum, forumName)
    is UserShareCard -> name.ifBlank { null }
    is ReplyShareCard -> text.lineSequence().firstOrNull()?.take(50)?.ifBlank { null }
        ?: threadTitle.ifBlank { null }
}

/** Pictures that take too long are left out. */
private suspend fun GraphicsLayer.takePicture(images: CardImages): Bitmap {
    withTimeoutOrNull(IMAGE_TIMEOUT_MILLIS) { snapshotFlow { images.areFinished }.first { it } }
    // The last one has to be drawn first
    repeat(2) { withFrameNanos { } }
    return toImageBitmap().asAndroidBitmap()
}

private fun withStoragePermission(context: Context, onGranted: () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return onGranted()
    PermissionUtils.askPermission(
        context,
        PermissionData(
            listOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ),
            context.getString(R.string.tip_permission_storage)
        ),
        R.string.toast_no_permission_save_photo,
        onGranted
    )
}

@Composable
private fun ShareRow(alpha: () -> Float, content: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha() }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) { content() }
}

@Composable
private fun ShareButton(
    text: String,
    onClick: () -> Unit,
    isWorking: Boolean = false,
    icon: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .width(68.dp)
            .padding(vertical = 6.dp)
    ) {
        AnimatedContent(
            targetState = isWorking,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            contentAlignment = Alignment.Center,
            label = "ShareIcon"
        ) { showProgress ->
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(IconSize)) {
                if (showProgress) {
                    CircularProgressIndicator(
                        color = ExtendedTheme.colors.primary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    icon()
                }
            }
        }
        Text(
            text = text,
            fontSize = 12.sp,
            color = ExtendedTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShareIcon(icon: ImageVector) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(ExtendedTheme.colors.chip)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = ExtendedTheme.colors.text)
    }
}

private val IconSize = 48.dp
private const val IMAGE_TIMEOUT_MILLIS = 8_000L
