package com.huanchengfly.tieba.post.ui.page.forum

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.repository.ForumSection
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.TabClickMenu
import com.huanchengfly.tieba.post.ui.widgets.compose.picker.ListSinglePicker
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch

private fun sectionSortKey(forumName: String, section: ForumSection) =
    "${forumName}_section_${section.id}"

/** Every section remembers its own sorting; the default is that of the forums. */
fun getSectionSortType(context: Context, forumName: String, section: ForumSection): Int {
    val sortType = getSortType(context, sectionSortKey(forumName, section))
    return if (section.sorts.any { it.id == sortType }) sortType
    else section.sorts.firstOrNull()?.id ?: 0
}

@Composable
fun ForumSectionTab(
    section: ForumSection,
    forumName: String,
    selected: Boolean,
    onClick: () -> Unit,
    onSortChanged: (Int) -> Unit,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val selectedColor = ExtendedTheme.colors.primary
    val unselectedColor = ExtendedTheme.colors.textSecondary

    if (section.sorts.size < 2) {
        Tab(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            selectedContentColor = selectedColor,
            unselectedContentColor = unselectedColor
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(48.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Text(text = section.name, style = textStyle, maxLines = 1)
            }
        }
        return
    }

    var sortType by remember(section) {
        mutableIntStateOf(getSectionSortType(context, forumName, section))
    }
    TabClickMenu(
        selected = selected,
        onClick = onClick,
        text = { Text(text = section.name, style = textStyle, maxLines = 1) },
        menuContent = {
            ListSinglePicker(
                itemTitles = section.sorts.map { it.name }.toImmutableList(),
                itemValues = section.sorts.map { it.id }.toImmutableList(),
                selectedPosition = section.sorts.indexOfFirst { it.id == sortType },
                onItemSelected = { _, _, value, changed ->
                    if (changed) {
                        sortType = value
                        coroutineScope.launch {
                            setSortType(context, sectionSortKey(forumName, section), value)
                            onSortChanged(value)
                        }
                    }
                    dismiss()
                }
            )
        },
        modifier = modifier,
        selectedContentColor = selectedColor,
        unselectedContentColor = unselectedColor
    )
}
