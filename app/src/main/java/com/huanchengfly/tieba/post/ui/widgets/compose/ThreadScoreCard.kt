package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.ThreadScoreItem
import com.huanchengfly.tieba.post.repository.SCORE_PER_STAR
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.thread.ThreadScoreUiState
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString

private const val MAX_STARS = 5

/** The things that can be rated in a rating thread. */
@Composable
fun ThreadScoreCard(
    state: ThreadScoreUiState,
    onRate: (itemId: Long, stars: Int) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(ExtendedTheme.colors.floorCard)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(id = R.string.title_score, state.totalUserNum.getShortNumString()),
            style = MaterialTheme.typography.subtitle1,
            fontWeight = FontWeight.Bold
        )
        state.items.forEach { item ->
            key(item.id) {
                ScoreItem(
                    item = item,
                    isRating = state.ratingItemId == item.id,
                    enabled = state.ratingItemId == null,
                    onRate = { onRate(item.id, it) }
                )
            }
        }
        if (state.errorMessage != null) {
            Text(
                text = stringResource(id = R.string.text_score_load_failure, state.errorMessage),
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary
            )
        }
        if (state.isLoading) {
            Spinner(modifier = Modifier.align(Alignment.CenterHorizontally))
        } else if (state.hasMore) {
            TextButton(
                onClick = onLoadMore,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = stringResource(
                        id = if (state.errorMessage != null) R.string.btn_score_retry else R.string.btn_score_more
                    )
                )
            }
        }
    }
}

@Composable
private fun Spinner(modifier: Modifier = Modifier) {
    CircularProgressIndicator(
        modifier = modifier.size(24.dp),
        strokeWidth = 2.dp,
        color = ExtendedTheme.colors.primary
    )
}

@Composable
private fun ScoreItem(
    item: ThreadScoreItem,
    isRating: Boolean,
    enabled: Boolean,
    onRate: (stars: Int) -> Unit,
) {
    val ratedStars = item.myScore / SCORE_PER_STAR
    var stars by remember(item.myScore) { mutableIntStateOf(ratedStars) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.pic.isNotBlank()) {
                NetworkImage(
                    // The server returns http addresses, which Android blocks
                    imageUri = item.pic.replaceFirst("http://", "https://"),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.title, style = MaterialTheme.typography.subtitle2)
                if (item.content.isNotBlank()) {
                    Text(
                        text = item.content,
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (item.totalUserNum > 0) item.avgScore else "-",
                    style = MaterialTheme.typography.h6,
                    color = ExtendedTheme.colors.accent
                )
                Text(
                    text = stringResource(
                        id = R.string.text_score_users,
                        item.totalUserNum.getShortNumString()
                    ),
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.textSecondary
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(modifier = Modifier.selectableGroup()) {
                for (star in 1..MAX_STARS) {
                    Icon(
                        imageVector = if (star <= stars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = stringResource(id = R.string.desc_score_stars, star),
                        tint = if (star <= stars) ExtendedTheme.colors.accent else ExtendedTheme.colors.textSecondary,
                        modifier = Modifier
                            .selectable(
                                selected = star == stars,
                                enabled = enabled,
                                role = Role.RadioButton,
                                onClick = { stars = star }
                            )
                            .padding(6.dp)
                            .size(24.dp)
                    )
                }
            }
            Text(
                text = if (ratedStars > 0) stringResource(id = R.string.text_my_score, item.myScore) else "",
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            if (isRating) {
                Spinner()
            } else if (stars != ratedStars) {
                Button(onClick = { onRate(stars) }, enabled = enabled) {
                    Text(text = stringResource(id = R.string.btn_score))
                }
            }
        }
    }
}
