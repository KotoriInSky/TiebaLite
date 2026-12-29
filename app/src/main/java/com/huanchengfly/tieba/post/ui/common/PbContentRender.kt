package com.huanchengfly.tieba.post.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import com.github.panpf.sketch.compose.AsyncImage
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivity.Companion.LocalWindowSizeClass
import com.huanchengfly.tieba.post.models.PhotoViewData
import com.huanchengfly.tieba.post.models.PicItem
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowWidthSizeClass
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.WebViewPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.ui.widgets.compose.NetworkImage
import com.huanchengfly.tieba.post.ui.widgets.compose.VoicePlayer
import com.huanchengfly.tieba.post.ui.widgets.voiceUrlOf
import com.huanchengfly.tieba.post.utils.EmoticonUtil.emoticonString
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.launchUrl
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

@Stable
interface PbContentRender {
    @Composable
    fun Render()

    fun toAnnotationString(): AnnotatedString {
        return buildAnnotatedString {}
    }
}

@Stable
data class TextContentRender(
    val text: AnnotatedString
) : PbContentRender {
    constructor(text: String) : this(AnnotatedString(text))

    override fun toString(): String {
        return text.toString()
    }

    @Composable
    override fun Render() {
        PbContentText(
            text = text,
            fontSize = 15.sp,
            style = MaterialTheme.typography.body1,
            lineSpacing = 0.8.sp
        )
    }

    override fun toAnnotationString(): AnnotatedString {
        return text
    }

    operator fun plus(text: String): TextContentRender {
        return TextContentRender(this.text + AnnotatedString(text))
    }

    operator fun plus(text: AnnotatedString): TextContentRender {
        return TextContentRender(this.text + text)
    }

    companion object {
        fun MutableList<PbContentRender>.appendText(
            text: String
        ) {
            val lastRender = lastOrNull()
            if (lastRender is TextContentRender) {
                removeLast()
                add(lastRender + text)
            } else
                add(TextContentRender(text))
        }

        fun MutableList<PbContentRender>.appendText(
            text: AnnotatedString
        ) {
            val lastRender = lastOrNull()
            if (lastRender is TextContentRender) {
                removeLast()
                add(lastRender + text)
            } else
                add(TextContentRender(text))
        }
    }
}

@Stable
data class PicContentRender(
    val picUrl: String,
    val originUrl: String,
    val showOriginBtn: Boolean,
    val originSize: Int,
    val width: Int,
    val height: Int,
    val picId: String,
    val photoViewData: PhotoViewData? = null,
) : PbContentRender {
    @Composable
    override fun Render() {
        val widthFraction =
            if (LocalWindowSizeClass.current.widthSizeClass == WindowWidthSizeClass.Compact) 1f else 0.5f
        val context = LocalContext.current

        NetworkImage(
            imageUri = picUrl,
            contentDescription = null,
            modifier = Modifier
                .clip(RoundedCornerShape(context.appPreferences.radius.dp))
                .fillMaxWidth(widthFraction)
                .aspectRatio(width * 1f / height),
            photoViewData = photoViewData,
            contentScale = ContentScale.Crop
        )
    }

    override fun toString(): String {
        return "[图片]"
    }

    override fun toAnnotationString(): AnnotatedString = AnnotatedString(toString())
}

/** The pictures of a sub post, small enough to stay next to its text. */
@Stable
data class ThumbnailsContentRender(
    val pics: ImmutableList<PicContentRender>,
) : PbContentRender {
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Render() {
        val shape = RoundedCornerShape(LocalContext.current.appPreferences.radius.dp)

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            pics.fastForEach { pic ->
                NetworkImage(
                    imageUri = pic.picUrl,
                    contentDescription = stringResource(id = R.string.desc_image),
                    modifier = Modifier
                        .clip(shape)
                        .size(
                            if (pics.size == 1) {
                                thumbnailSize(pic.width, pic.height)
                            } else {
                                DpSize(ThumbnailCellSize, ThumbnailCellSize)
                            }
                        ),
                    photoViewData = pic.photoViewData,
                    contentScale = ContentScale.Crop
                )
            }
        }
    }

    override fun toString(): String = pics.joinToString("\n")

    override fun toAnnotationString(): AnnotatedString =
        AnnotatedString(pics.joinToString(""))
}

private val ThumbnailCellSize = 96.dp
private val MaxThumbnailWidth = 160.dp
private val MaxThumbnailHeight = 200.dp
private val MinThumbnailSide = 48.dp

/**
 * Fits a picture of [width] x [height] into the space of a thumbnail without enlarging it.
 * Only the ends of a very long picture are cut off.
 */
internal fun thumbnailSize(width: Int, height: Int): DpSize {
    val scale = minOf(1f, MaxThumbnailWidth.value / width, MaxThumbnailHeight.value / height)
    return DpSize(
        width = (width * scale).dp.coerceAtLeast(MinThumbnailSide),
        height = (height * scale).dp.coerceAtLeast(MinThumbnailSide)
    )
}

/**
 * Shows the pictures as thumbnails. A tap on one opens all pictures of the sub post.
 */
internal fun List<PbContentRender>.withThumbnails(subPostId: Long): ImmutableList<PbContentRender> {
    // The pager of the viewer needs every picture to be different
    val pics = filterIsInstance<PicContentRender>().distinctBy { it.picId }
    if (pics.isEmpty()) return toImmutableList()

    val picItems = pics.mapIndexed { index, pic ->
        PicItem(
            picId = pic.picId,
            picIndex = index + 1,
            url = pic.picUrl,
            originUrl = pic.originUrl,
            showOriginBtn = pic.showOriginBtn,
            originSize = pic.originSize,
            postId = subPostId
        )
    }.toImmutableList()

    val renders = mutableListOf<PbContentRender>()
    forEach { render ->
        val last = renders.lastOrNull()
        when {
            render is PicContentRender -> {
                // Without data for loading more: the server does not list pictures of sub posts
                val pic = render.copy(
                    photoViewData = PhotoViewData(
                        picItems = picItems,
                        index = pics.indexOfFirst { it.picId == render.picId }
                    )
                )
                if (last is ThumbnailsContentRender) {
                    renders[renders.lastIndex] =
                        ThumbnailsContentRender((last.pics + pic).toImmutableList())
                } else {
                    renders += ThumbnailsContentRender(persistentListOf(pic))
                }
            }

            // The server puts a space between two pictures
            render is TextContentRender && render.text.isBlank() -> {}

            else -> renders += render
        }
    }
    return renders.toImmutableList()
}

@Stable
data class VoiceContentRender(
    val voiceMd5: String,
    val duration: Int
) : PbContentRender {
    @Composable
    override fun Render() {
        val voiceUrl = remember(voiceMd5) { voiceUrlOf(voiceMd5) }
        VoicePlayer(url = voiceUrl, duration = duration)
    }

    override fun toString(): String {
        return "[语音]"
    }
}

@Stable
data class VideoContentRender(
    val videoUrl: String,
    val picUrl: String,
    val webUrl: String,
    val width: Int,
    val height: Int
) : PbContentRender {
    @Composable
    override fun Render() {
        val widthFraction =
            if (LocalWindowSizeClass.current.widthSizeClass == WindowWidthSizeClass.Compact) 1f else 0.5f
        val context = LocalContext.current
        val navigator = LocalNavigator.current

        if (picUrl.isNotBlank()) {
            val picModifier = Modifier
                .clip(RoundedCornerShape(context.appPreferences.radius.dp))
                .fillMaxWidth(widthFraction)
                .aspectRatio(width * 1f / height)

            if (videoUrl.isNotBlank()) {
                Box(
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                ) {
                    com.huanchengfly.tieba.post.ui.widgets.compose.VideoPlayer(
                        videoUrl = videoUrl,
                        thumbnailUrl = picUrl,
                        modifier = picModifier
                    )
                }
            } else {
                AsyncImage(
                    imageUri = picUrl,
                    contentDescription = stringResource(id = R.string.desc_video),
                    modifier = picModifier
                        .clickable {
                            navigator.navigate(
                                WebViewPageDestination(webUrl)
                            )
                        },
                    contentScale = ContentScale.Crop
                )
            }
        }
    }

    override fun toString(): String {
        return "[视频]"
    }
}

@Composable
fun PbContentText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    lineSpacing: TextUnit = 0.sp,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    emoticonSize: Float = 0.9f,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    val emoticonText = remember(text) { text.emoticonString }
    PbContentText(
        text = emoticonText,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        lineSpacing = lineSpacing,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        emoticonSize = emoticonSize,
        inlineContent = emptyMap(),
        onTextLayout = onTextLayout,
        style = style
    )
}

@Composable
fun PbContentText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    lineSpacing: TextUnit = 0.sp,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    emoticonSize: Float = 0.9f,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current

    val layoutResult = remember { mutableStateOf<TextLayoutResult?>(null) }
    EmoticonText(
        text = text,
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val change = awaitFirstDown()
                val annotation =
                    layoutResult.value?.getOffsetForPosition(change.position)?.let { offset ->
                        text.getStringAnnotations(start = offset, end = offset)
                            .firstOrNull { it.tag == "url" || it.tag == "user" }
                    }
                if (annotation != null) {
                    if (change.pressed != change.previousPressed) change.consume()
                    val up =
                        waitForUpOrCancellation()?.also { if (it.pressed != it.previousPressed) it.consume() }
                    if (up != null) {
                        when (annotation.tag) {
                            "url" -> {
                                val url = annotation.item
                                launchUrl(context, navigator, url)
                            }

                            "user" -> {
                                val uid = annotation.item.toLong()
                                navigator.navigate(UserProfilePageDestination(uid))
                            }
                        }
                    }
                }
            }
        },
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        lineSpacing = lineSpacing,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        emoticonSize = emoticonSize,
        inlineContent = inlineContent,
        onTextLayout = {
            layoutResult.value = it
            onTextLayout(it)
        },
        style = style
    )
}