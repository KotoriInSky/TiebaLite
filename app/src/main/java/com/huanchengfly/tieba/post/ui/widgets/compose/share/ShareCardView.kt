package com.huanchengfly.tieba.post.ui.widgets.compose.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.panpf.sketch.compose.AsyncImage
import com.github.panpf.sketch.compose.rememberAsyncImageState
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString

// Others see the picture as well, so it looks the same whatever theme is chosen here
private val CardBackground = Color.White
private val CardText = Color(0xFF1B1C1F)
private val CardSecondaryText = Color(0xFF7C7F88)
private val CardAccent = Color(0xFF3F6EF0)
private val CardShade = Color(0xFFF3F5F9)

/** Tells when all pictures of a card are there, or known not to come. */
@Stable
internal class CardImages {
    private val finished = mutableStateMapOf<Any, Boolean>()

    val areFinished: Boolean
        get() = finished.values.all { it }

    fun update(key: Any, isFinished: Boolean) {
        finished[key] = isFinished
    }
}

@Composable
internal fun ShareCardView(card: ShareCard, images: CardImages, modifier: Modifier = Modifier) {
    // The size of the text on this device is nothing others should have to live with
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1f)) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(CardBackground)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                when (card) {
                    is ThreadShareCard -> ThreadCardContent(
                        card = remember(card) { card.withoutRepeatedTitle() },
                        images = images
                    )

                    is ForumShareCard -> ForumCardContent(card, images)
                }
            }
            CardFooter(card)
        }
    }
}

@Composable
private fun ThreadCardContent(card: ThreadShareCard, images: CardImages) {
    if (card.forumName.isNotEmpty()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(CardShade)
                .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
        ) {
            if (!card.forumAvatar.isNullOrEmpty()) {
                CardImage(card.forumAvatar, images, Modifier.size(20.dp).clip(CircleShape))
            }
            CardLine(
                text = stringResource(id = R.string.title_forum, card.forumName),
                size = 12,
                color = CardAccent,
                modifier = Modifier.padding(start = if (card.forumAvatar.isNullOrEmpty()) 6.dp else 0.dp)
            )
        }
    }
    if (card.title.isNotBlank()) {
        EmoticonText(
            text = card.title.trim(),
            color = CardText,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            lineSpacing = 2.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (card.author != null && card.author.name.isNotBlank()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CardImage(card.author.avatar, images, Modifier.size(24.dp).clip(CircleShape))
            CardLine(text = card.author.name, size = 13, color = CardSecondaryText)
        }
    }
    if (card.text.isNotBlank()) {
        EmoticonText(
            text = card.text.trim(),
            color = CardText,
            fontSize = 15.sp,
            lineSpacing = 4.sp,
            maxLines = if (card.pictures.isEmpty()) 14 else 8,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (card.pictures.isNotEmpty()) CardPictures(card, images)
    if (card.replyNum > 0 || card.agreeNum > 0) {
        CardLine(
            text = listOfNotNull(
                card.replyNum.takeIf { it > 0 }
                    ?.let { stringResource(id = R.string.share_card_replies, it.getShortNumString()) },
                card.agreeNum.takeIf { it > 0 }
                    ?.let { stringResource(id = R.string.share_card_likes, it.getShortNumString()) }
            ).joinToString(" · "),
            size = 12,
            color = CardSecondaryText
        )
    }
}

@Composable
private fun CardPictures(card: ThreadShareCard, images: CardImages) {
    val shape = RoundedCornerShape(10.dp)
    val single = card.pictures.singleOrNull()
    if (single != null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                // Long pictures would make a card nobody can read
                .aspectRatio((single.ratio ?: 1.5f).coerceIn(0.8f, 2.4f))
                .clip(shape)
        ) {
            CardImage(single.url, images, Modifier.fillMaxSize())
            if (card.isVideo) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(8.dp)
                )
            }
        }
        return
    }
    val shown = card.pictures.take(3)
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
    ) {
        shown.forEachIndexed { index, picture ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(if (shown.size == 2) 0.9f else 0.8f)
            ) {
                CardImage(picture.url, images, Modifier.fillMaxSize(), key = index)
                if (index == shown.lastIndex && card.pictures.size > shown.size) {
                    Text(
                        text = stringResource(id = R.string.share_card_pictures, card.pictures.size),
                        color = Color.White,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ForumCardContent(card: ForumShareCard, images: CardImages) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!card.avatar.isNullOrEmpty()) {
            CardImage(card.avatar, images, Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardLine(
                text = stringResource(id = R.string.title_forum, card.forumName),
                size = 21,
                color = CardText,
                weight = FontWeight.Bold
            )
            if (card.memberNum > 0 || card.threadNum > 0) {
                CardLine(
                    text = stringResource(
                        id = R.string.share_card_forum_numbers,
                        card.memberNum.getShortNumString(),
                        card.threadNum.getShortNumString()
                    ),
                    size = 13,
                    color = CardSecondaryText
                )
            }
        }
    }
    if (card.slogan.isNotBlank()) {
        Text(
            text = card.slogan.trim(),
            color = CardText,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CardFooter(card: ShareCard) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardShade)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
        ) {
            CardLine(
                text = stringResource(
                    id = if (card is ForumShareCard) R.string.share_card_scan_forum
                    else R.string.share_card_scan_thread
                ),
                size = 14,
                color = CardText,
                weight = FontWeight.Bold
            )
            CardLine(
                text = stringResource(id = R.string.share_card_source),
                size = 12,
                color = CardSecondaryText
            )
        }
        QrCode(
            text = card.url,
            color = CardText,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White)
                .padding(8.dp)
                .size(QrCodeSize)
        )
    }
}

@Composable
private fun CardLine(
    text: String,
    size: Int,
    color: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight? = null,
) {
    Text(
        text = text,
        color = color,
        fontSize = size.sp,
        fontWeight = weight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/** Also loaded when pictures are turned off: this one was asked for. */
@Composable
private fun CardImage(
    url: String?,
    images: CardImages,
    modifier: Modifier,
    key: Any = Unit,
) {
    val state = rememberAsyncImageState()
    val isFinished = state.result != null
    LaunchedEffect(isFinished) { images.update(key to url, isFinished) }
    AsyncImage(
        imageUri = url,
        contentDescription = null,
        state = state,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(CardShade)
    )
}

private val QrCodeSize: Dp = 68.dp
