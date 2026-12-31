package com.huanchengfly.tieba.post.ui.widgets.compose.share

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
private val CardHairline = Color(0x141B1C1F)

// 16 classic Tieba emoticons for a rich, playful diagonal sticker cascade:
// 滑稽, 笑眼, 乖, 阴险, 哈哈, 开心, 酷, 吐舌, 疑问, 真棒, 太开心, 花心, 委屈, 睡觉, 呵呵, 惊讶
private val BackgroundEmoticons = intArrayOf(
    R.drawable.image_emoticon25,
    R.drawable.image_emoticon22,
    R.drawable.image_emoticon28,
    R.drawable.image_emoticon16,
    R.drawable.image_emoticon2,
    R.drawable.image_emoticon7,
    R.drawable.image_emoticon5,
    R.drawable.image_emoticon3,
    R.drawable.image_emoticon15,
    R.drawable.image_emoticon13,
    R.drawable.image_emoticon24,
    R.drawable.image_emoticon20,
    R.drawable.image_emoticon19,
    R.drawable.image_emoticon29,
    R.drawable.image_emoticon1,
    R.drawable.image_emoticon32,
)

// Top-right corner triangular emoticon collage: medium-large (28..48dp) stickers with
// organic jitter and gentle ~20-30% overlap, drawn opaque on an offscreen layer so stacked
// stickers never bleed through each other, then masked with a smooth diagonal fade.
private const val PATTERN_STEP_X_DP = 36f
private const val PATTERN_STEP_Y_DP = 32f
private const val PATTERN_TRIANGLE_WIDTH_DP = 250f
private const val PATTERN_TRIANGLE_HEIGHT_DP = 225f
private const val PATTERN_BASE_ALPHA = 0.26f

private fun patternHash(row: Int, col: Int, salt: Int): Float {
    var h = row * 374761393 + col * 668265263 + salt * 1442695041
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return ((h and 0xFFFF) / 65535f) * 2f - 1f // [-1f, 1f]
}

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
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(CardBackground)
                .clipToBounds()
        ) {
            CardEmoticonPattern(modifier = Modifier.matchParentSize())
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 22.dp)
                ) {
                    when (card) {
                        is ThreadShareCard -> ThreadCardContent(
                            card = remember(card) { card.withoutRepeatedTitle() },
                            images = images
                        )

                        is ForumShareCard -> ForumCardContent(card, images)

                        is UserShareCard -> UserCardContent(card, images)

                        is ReplyShareCard -> ReplyCardContent(card, images)
                    }
                }
                CardFooter(card)
            }
        }
    }
}

@Composable
private fun CardEmoticonPattern(modifier: Modifier = Modifier) {
    val painters = BackgroundEmoticons.map { painterResource(id = it) }
    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val stepX = PATTERN_STEP_X_DP.dp.toPx()
        val stepY = PATTERN_STEP_Y_DP.dp.toPx()
        val maxW = PATTERN_TRIANGLE_WIDTH_DP.dp.toPx()
        val maxH = PATTERN_TRIANGLE_HEIGHT_DP.dp.toPx()
        val rows = (PATTERN_TRIANGLE_HEIGHT_DP / PATTERN_STEP_Y_DP).toInt() + 1
        val cols = (PATTERN_TRIANGLE_WIDTH_DP / PATTERN_STEP_X_DP).toInt() + 1

        for (row in 0..rows) {
            val staggerX = if (row % 2 == 1) stepX * 0.5f else 0f
            val baseCy = row * stepY + 12.dp.toPx()
            for (col in 0..cols) {
                val baseRightInset = col * stepX + staggerX + 12.dp.toPx()
                val jitterX = patternHash(row, col, 1) * 6.5f.dp.toPx()
                val jitterY = patternHash(row, col, 2) * 6.0f.dp.toPx()
                val rightInset = baseRightInset + jitterX
                val cy = baseCy + jitterY
                val edgeJitter = patternHash(row, col, 3) * 0.14f
                val dist = rightInset / maxW + cy / maxH
                if (dist + edgeJitter > 1.04f) continue

                val t = dist.coerceIn(0f, 1f)
                val sizeJitter = patternHash(row, col, 4) * 6f
                val iconDp = (46f - 14f * t + sizeJitter).coerceIn(28f, 50f)
                val iconPx = iconDp.dp.toPx()
                val cx = size.width - rightInset
                val iconIdx = (((row * 7 + col * 5 + (if (patternHash(row, col, 5) > 0f) 3 else 0)) % painters.size) + painters.size) % painters.size
                val angle = patternHash(row, col, 6) * 34f
                val iconSize = Size(iconPx, iconPx)

                translate(left = cx - iconPx / 2f, top = cy - iconPx / 2f) {
                    rotate(degrees = angle, pivot = Offset(iconPx / 2f, iconPx / 2f)) {
                        with(painters[iconIdx]) {
                            draw(size = iconSize, alpha = 1f)
                        }
                    }
                }
            }
        }

        // Apply one smooth diagonal fade mask across the opaque offscreen layer
        drawRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.Black.copy(alpha = PATTERN_BASE_ALPHA),
                    0.52f to Color.Black.copy(alpha = PATTERN_BASE_ALPHA * 0.72f),
                    0.88f to Color.Black.copy(alpha = PATTERN_BASE_ALPHA * 0.22f),
                    1.0f to Color.Transparent,
                ),
                start = Offset(size.width, 0f),
                end = Offset(size.width - maxW * 1.02f, maxH * 1.02f),
            ),
            blendMode = BlendMode.DstIn,
        )
    }
}

@Composable
private fun ForumHeaderInline(
    forumName: String,
    forumAvatar: String?,
    images: CardImages,
    trailingText: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (forumName.isNotEmpty()) {
            if (!forumAvatar.isNullOrEmpty()) {
                CardImage(forumAvatar, images, Modifier.size(18.dp).clip(CircleShape))
            }
            CardLine(
                text = stringResource(id = R.string.title_forum, forumName),
                size = 12,
                color = CardAccent,
                weight = FontWeight.Medium,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        if (!trailingText.isNullOrBlank()) {
            if (forumName.isNotEmpty()) {
                CardLine(text = "·", size = 12, color = CardSecondaryText)
            }
            CardLine(text = trailingText, size = 12, color = CardSecondaryText)
        }
    }
}

@Composable
private fun ThreadCardContent(card: ThreadShareCard, images: CardImages) {
    if (card.forumName.isNotEmpty()) {
        ForumHeaderInline(card.forumName, card.forumAvatar, images)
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
    if (card.pictures.isNotEmpty()) CardPictures(card.pictures, card.isVideo, images)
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
private fun CardPictures(pictures: List<SharePicture>, isVideo: Boolean, images: CardImages) {
    val shape = RoundedCornerShape(10.dp)
    val single = pictures.singleOrNull()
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
            if (isVideo) {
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
    val shown = pictures.take(3)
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
                if (index == shown.lastIndex && pictures.size > shown.size) {
                    Text(
                        text = stringResource(id = R.string.share_card_pictures, pictures.size),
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
private fun UserCardContent(card: UserShareCard, images: CardImages) {
    val hasStats = card.concernNum > 0 || card.fansNum > 0 || card.totalAgreeNum > 0
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        CardImage(
            url = card.avatar,
            images = images,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = card.name.ifBlank { "—" },
                color = CardText,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (card.tbAge.isNotBlank() || card.badge.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (card.tbAge.isNotBlank()) {
                        CardLine(
                            text = stringResource(id = R.string.text_profile_tb_age, card.tbAge),
                            size = 12,
                            color = CardSecondaryText
                        )
                    }
                    if (card.tbAge.isNotBlank() && card.badge.isNotBlank()) {
                        CardLine(text = "·", size = 12, color = CardSecondaryText)
                    }
                    if (card.badge.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = CardAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            CardLine(
                                text = card.badge,
                                size = 12,
                                color = CardAccent,
                                weight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
    if (card.intro.isNotBlank()) {
        Text(
            text = card.intro.trim(),
            color = CardText.copy(alpha = 0.88f),
            fontSize = 14.sp,
            lineHeight = 22.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (hasStats) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
        ) {
            UserStatCell(
                value = card.concernNum.getShortNumString(),
                label = stringResource(id = R.string.text_stat_follow),
                modifier = Modifier.weight(1f)
            )
            UserStatCell(
                value = card.fansNum.getShortNumString(),
                label = stringResource(id = R.string.text_stat_fans),
                modifier = Modifier.weight(1f)
            )
            UserStatCell(
                value = card.totalAgreeNum.getShortNumString(),
                label = stringResource(id = R.string.text_stat_agrees),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun UserStatCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
    ) {
        Text(
            text = value,
            color = CardText,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
        Text(
            text = label,
            color = CardSecondaryText,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ReplyCardContent(card: ReplyShareCard, images: CardImages) {
    val floorText = when {
        card.isSubPost && card.floor > 0 ->
            stringResource(id = R.string.share_card_sub_post_floor, card.floor)
        card.isSubPost ->
            stringResource(id = R.string.share_card_sub_post)
        card.floor > 0 ->
            stringResource(id = R.string.share_card_floor, card.floor)
        else -> null
    }
    if (card.forumName.isNotEmpty() || floorText != null) {
        ForumHeaderInline(
            forumName = card.forumName,
            forumAvatar = card.forumAvatar,
            images = images,
            trailingText = floorText
        )
    }
    if (card.author != null && card.author.name.isNotBlank()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CardImage(card.author.avatar, images, Modifier.size(28.dp).clip(CircleShape))
            CardLine(
                text = card.author.name,
                size = 14,
                color = CardText,
                weight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (card.isLz) {
                Text(
                    text = stringResource(id = R.string.tip_lz),
                    color = CardAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
    if (card.text.isNotBlank()) {
        EmoticonText(
            text = card.text.trim(),
            color = CardText,
            fontSize = 16.sp,
            lineSpacing = 5.sp,
            maxLines = if (card.pictures.isEmpty()) 14 else 8,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (card.pictures.isNotEmpty()) {
        CardPictures(card.pictures, isVideo = false, images = images)
    }
    if (card.agreeNum > 0) {
        CardLine(
            text = stringResource(id = R.string.share_card_likes, card.agreeNum.getShortNumString()),
            size = 12,
            color = CardSecondaryText
        )
    }
    if (card.threadTitle.isNotBlank()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(CardHairline)
            )
            Text(
                text = "${stringResource(id = R.string.share_card_origin_thread)} · ${card.threadTitle.trim()}",
                color = CardSecondaryText,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun CardFooter(card: ShareCard) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(CardHairline)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(CardShade.copy(alpha = 0.72f))
                .padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp)
            ) {
                CardLine(
                    text = stringResource(
                        id = when (card) {
                            is ForumShareCard -> R.string.share_card_scan_forum
                            is UserShareCard -> R.string.share_card_scan_user
                            is ReplyShareCard -> R.string.share_card_scan_reply
                            is ThreadShareCard -> R.string.share_card_scan_thread
                        }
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
                    .padding(7.dp)
                    .size(QrCodeSize)
            )
        }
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
