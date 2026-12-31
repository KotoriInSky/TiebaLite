package com.huanchengfly.tieba.post.ui.widgets.compose.picker

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.Icon
import androidx.compose.material.LocalContentAlpha
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.widgets.compose.ProvideContentColor
import com.huanchengfly.tieba.post.ui.widgets.compose.TextWithMinWidth
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf

@Composable
fun <ItemValue> ListSinglePicker(
    itemTitles: ImmutableList<String>,
    itemValues: ImmutableList<ItemValue>,
    selectedPosition: Int,
    onItemSelected: (position: Int, title: String, value: ItemValue, changed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    itemIcons: ImmutableMap<ItemValue, @Composable () -> Unit> = persistentMapOf(),
    selectedIndicator: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = stringResource(id = R.string.desc_checked)
        )
    },
    colors: PickerColors = PickerDefaults.pickerColors(),
    enabled: Boolean = true,
) {
    if (itemTitles.size != itemValues.size) error("titles and values do not match!")
    val itemTitleMaxWidth = itemTitles.maxOf { it.length }
    Column(modifier = modifier) {
        repeat(itemTitles.size) {
            val selected = it == selectedPosition
            Row(
                modifier = Modifier
                    .background(
                        color = colors.selectedItemColor(enabled = enabled).value.copy(
                            alpha = if (selectedPosition == it) 0.1f else 0f
                        )
                    )
                    .clickable(enabled = enabled) {
                        onItemSelected(
                            it,
                            itemTitles[it],
                            itemValues[it],
                            it != selectedPosition
                        )
                    }
                    .padding(vertical = 16.dp, horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemIcons[itemValues[it]]?.invoke()
                ProvideContentColor(
                    color = if (selected) colors.selectedItemColor(enabled).value else colors.itemColor(
                        enabled
                    ).value
                ) {
                    CompositionLocalProvider(LocalContentAlpha provides 1f) {
                        TextWithMinWidth(
                            text = itemTitles[it],
                            modifier = Modifier.weight(1f),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            minLength = itemTitleMaxWidth
                        )
                        if (selectedPosition == it) {
                            Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                                ProvideContentColor(color = colors.selectedItemColor(enabled = enabled).value) {
                                    selectedIndicator()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun <ItemValue> ListMultiPicker(
    itemTitles: ImmutableList<String>,
    itemValues: ImmutableList<ItemValue>,
    selectedValues: Set<ItemValue>,
    onItemToggle: (position: Int, title: String, value: ItemValue, selected: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    itemIcons: ImmutableMap<ItemValue, @Composable () -> Unit> = persistentMapOf(),
    selectedIndicator: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = stringResource(id = R.string.desc_checked)
        )
    },
    colors: PickerColors = PickerDefaults.pickerColors(),
    enabled: Boolean = true,
) {
    if (itemTitles.size != itemValues.size) error("titles and values do not match!")
    val itemTitleMaxWidth = itemTitles.maxOfOrNull { it.length } ?: 0
    val selectedColor = colors.selectedItemColor(enabled = enabled).value
    val normalColor = colors.itemColor(enabled = enabled).value
    Column(modifier = modifier) {
        repeat(itemTitles.size) { index ->
            val value = itemValues[index]
            val selected = value in selectedValues
            val backgroundColor by animateColorAsState(
                targetValue = selectedColor.copy(alpha = if (selected) 0.1f else 0f),
                label = "ListMultiPickerItemBackground"
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) selectedColor else normalColor,
                label = "ListMultiPickerItemContent"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(color = backgroundColor)
                    .toggleable(
                        value = selected,
                        enabled = enabled,
                        role = Role.Checkbox,
                        onValueChange = { nextSelected ->
                            onItemToggle(index, itemTitles[index], value, nextSelected)
                        }
                    )
                    .padding(vertical = 16.dp, horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemIcons[value]?.invoke()
                ProvideContentColor(color = contentColor) {
                    CompositionLocalProvider(LocalContentAlpha provides 1f) {
                        TextWithMinWidth(
                            text = itemTitles[index],
                            modifier = Modifier.weight(1f),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            minLength = itemTitleMaxWidth
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .align(Alignment.CenterVertically),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                ProvideContentColor(color = selectedColor) {
                                    selectedIndicator()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


