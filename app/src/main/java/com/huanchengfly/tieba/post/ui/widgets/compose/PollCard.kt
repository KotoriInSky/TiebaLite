package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.PollInfo
import com.huanchengfly.tieba.post.api.models.protos.PollOption
import com.huanchengfly.tieba.post.api.models.protos.choices
import com.huanchengfly.tieba.post.api.models.protos.isEnded
import com.huanchengfly.tieba.post.api.models.protos.isMultiChoice
import com.huanchengfly.tieba.post.api.models.protos.isVoted
import com.huanchengfly.tieba.post.api.models.protos.shareOf
import com.huanchengfly.tieba.post.api.models.protos.votedOptionIds
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val PREVIEW_OPTIONS = 3

/**
 * A poll in a thread.
 *
 * @param onVote submits the chosen option IDs; without it the card is a read-only preview.
 */
@Composable
fun PollCard(
    poll: ImmutableHolder<PollInfo>,
    modifier: Modifier = Modifier,
    isVoting: Boolean = false,
    onVote: ((Set<Int>) -> Unit)? = null,
) {
    val info = poll.get()
    val choices = info.choices
    val isEnded = remember(info) { info.isEnded() }
    val showResult = info.isVoted || isEnded
    val canVote = onVote != null && !showResult
    // A vote can not be taken back, so choosing and submitting are separate steps
    var selectedIds by remember(info) { mutableStateOf(emptySet<Int>()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(ExtendedTheme.colors.floorCard)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = info.title.ifBlank { stringResource(id = R.string.title_poll) },
            style = MaterialTheme.typography.subtitle1,
            fontWeight = FontWeight.Bold
        )
        (if (onVote == null) choices.take(PREVIEW_OPTIONS) else choices).fastForEach { option ->
            PollOptionRow(
                option = option,
                share = info.shareOf(option).takeIf { showResult },
                isMultiChoice = info.isMultiChoice,
                isSelected = if (showResult) option.id in info.votedOptionIds else option.id in selectedIds,
                enabled = canVote && !isVoting,
                selectable = canVote,
                onSelect = {
                    selectedIds = when {
                        !info.isMultiChoice -> setOf(option.id)
                        option.id in selectedIds -> selectedIds - option.id
                        else -> selectedIds + option.id
                    }
                }
            )
        }
        if (onVote == null && choices.size > PREVIEW_OPTIONS) {
            Text(
                text = stringResource(id = R.string.text_poll_more_options, choices.size),
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary
            )
        }
        if (info.tips.isNotBlank()) {
            Text(
                text = info.tips,
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = pollStatusText(info, isEnded),
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            if (isVoting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = ExtendedTheme.colors.primary
                )
            } else if (canVote) {
                Button(
                    onClick = { onVote(selectedIds) },
                    enabled = selectedIds.isNotEmpty()
                ) {
                    Text(text = stringResource(id = R.string.btn_vote))
                }
            }
        }
    }
}

@Composable
private fun pollStatusText(info: PollInfo, isEnded: Boolean): String {
    val parts = mutableListOf(
        stringResource(id = if (info.isMultiChoice) R.string.text_poll_multi else R.string.text_poll_single),
        stringResource(id = R.string.text_poll_voters, info.total_num.getShortNumString())
    )
    if (info.isVoted) parts += stringResource(id = R.string.text_poll_voted)
    if (isEnded) {
        parts += stringResource(id = R.string.text_poll_ended)
    } else if (info.end_time > 0) {
        parts += stringResource(
            id = R.string.text_poll_end_time,
            remember(info.end_time) {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    .format(Date(info.end_time * 1000L))
            }
        )
    }
    return parts.joinToString(" · ")
}

@Composable
private fun PollOptionRow(
    option: PollOption,
    share: Float?,
    isMultiChoice: Boolean,
    isSelected: Boolean,
    enabled: Boolean,
    selectable: Boolean,
    onSelect: () -> Unit,
) {
    val barColor = ExtendedTheme.colors.accent.copy(alpha = if (isSelected) 0.3f else 0.12f)
    val isHighlighted = selectable && isSelected
    val rowColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            ExtendedTheme.colors.accent.copy(alpha = 0.2f)
        } else {
            // Not colors.chip: it equals the card color in some themes
            ExtendedTheme.colors.text.copy(alpha = 0.06f)
        },
        label = "pollOptionColor"
    )
    val selectModifier = when {
        !selectable -> Modifier
        isMultiChoice -> Modifier.toggleable(
            value = isSelected,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = { onSelect() }
        )

        else -> Modifier.selectable(
            selected = isSelected,
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onSelect
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(rowColor)
            .then(selectModifier)
    ) {
        if (share != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(color = barColor, size = size.copy(width = size.width * share))
                    }
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (option.image.isNotBlank()) {
                NetworkImage(
                    imageUri = option.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
            Text(
                text = option.text,
                color = if (isSelected) ExtendedTheme.colors.accent else ExtendedTheme.colors.text,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (share != null) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(id = R.string.text_poll_voted),
                        tint = ExtendedTheme.colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = stringResource(
                        id = R.string.text_poll_share,
                        option.num.getShortNumString(),
                        (share * 100).roundToInt()
                    ),
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.textSecondary
                )
            }
        }
    }
}
