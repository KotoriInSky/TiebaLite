package com.huanchengfly.tieba.post.ui.page.newthread

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.ForumSection
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import kotlinx.collections.immutable.ImmutableList

/** One row with the sections of the forum; the chosen one is highlighted. */
@Composable
fun SectionChooser(
    sections: ImmutableList<ForumSection>,
    selected: ForumSection?,
    onSelect: (ForumSection?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // Starts at the chosen section, which can be far to the right; item 0 means none
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = sections.indexOf(selected) + 1
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(id = R.string.text_new_thread_section),
            style = MaterialTheme.typography.caption,
            color = ExtendedTheme.colors.textSecondary,
            modifier = Modifier.padding(start = 16.dp)
        )
        LazyRow(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items = listOf(null) + sections, key = { it?.id ?: 0 }) { section ->
                Chip(
                    text = section?.name
                        ?: stringResource(id = R.string.text_new_thread_no_section),
                    invertColor = section == selected,
                    onClick = if (enabled) {
                        { onSelect(section) }
                    } else null,
                    modifier = Modifier.semantics { this.selected = section == selected }
                )
            }
        }
    }
}
