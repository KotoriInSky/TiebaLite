package com.huanchengfly.tieba.post.ui.common.prefs.widgets

import android.util.Log
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.prefs.LocalPrefsDataStore
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import kotlinx.coroutines.launch

/**
 * Preference that shows a list of entries in a Dialog where multiple entries can be selected at one time.
 * Selected entries are highlighted, and a change takes effect immediately.
 *
 * @param key Key used to identify this Pref in the DataStore
 * @param title Main text which describes the Pref. Shown above the summary and in the Dialog.
 * @param defaultValue Selected keys if this Pref hasn't been saved already
 * @param emptySummary Summary shown when nothing is selected; otherwise the selected entries are listed
 * @param entries Map of keys to values for entries that should be shown in the Dialog.
 */
@ExperimentalMaterialApi
@Composable
fun MultiSelectListPref(
    key: String,
    title: String,
    modifier: Modifier = Modifier,
    defaultValue: Set<String> = emptySet(),
    emptySummary: String? = null,
    textColor: Color = MaterialTheme.colors.onBackground,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    entries: Map<String, String> = emptyMap(),
) {
    val dialogState = rememberDialogState()
    val selectionKey = stringSetPreferencesKey(key)
    val scope = rememberCoroutineScope()

    val datastore = LocalPrefsDataStore.current
    val prefs by remember { datastore.data }.collectAsState(initial = null)
    val selected = prefs?.get(selectionKey) ?: defaultValue

    fun toggle(entry: String) {
        scope.launch {
            try {
                // Based on the stored value, so that quick taps in a row are all kept
                datastore.edit { preferences ->
                    val current = preferences[selectionKey] ?: defaultValue
                    preferences[selectionKey] =
                        if (entry in current) current - entry else current + entry
                }
            } catch (e: Exception) {
                Log.e("MultiSelectListPref", "Could not write pref $key to database.", e)
            }
        }
    }

    TextPref(
        title = title,
        summary = entries.filterKeys { it in selected }.values
            .joinToString("、")
            .ifEmpty { emptySummary },
        leadingIcon = leadingIcon,
        modifier = modifier,
        textColor = textColor,
        enabled = true,
        onClick = { if (enabled) dialogState.show() },
    )

    Dialog(
        dialogState = dialogState,
        title = { Text(text = title) },
        buttons = {
            DialogPositiveButton(text = stringResource(id = R.string.button_finish))
        }
    ) {
        Column(modifier = Modifier.padding(bottom = 16.dp)) {
            entries.forEach { (entry, name) ->
                MultiSelectItem(
                    text = name,
                    selected = entry in selected,
                    onToggle = { toggle(entry) }
                )
            }
        }
    }
}

@Composable
private fun MultiSelectItem(
    text: String,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val primary = ExtendedTheme.colors.primary
    val background by animateColorAsState(
        targetValue = primary.copy(alpha = if (selected) 0.12f else 0f),
        label = "MultiSelectItemBackground"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) primary else ExtendedTheme.colors.text,
        label = "MultiSelectItemText"
    )
    Text(
        text = text,
        color = textColor,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(vertical = 16.dp, horizontal = 24.dp)
    )
}
