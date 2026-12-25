package com.huanchengfly.tieba.post.ui.page.newthread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.emitGlobalEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.PickedImage
import com.huanchengfly.tieba.post.utils.PickMediasRequest
import java.util.UUID
import kotlin.math.min

private const val MAX_PICKED_IMAGES = 9
private const val NO_INDEX = -1

/** Edits [score] in place: closing the dialog keeps what was entered. */
@Composable
fun ScoreEditorDialog(
    dialogState: DialogState,
    score: NewScore,
    onScoreChange: (NewScore?) -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentScore by rememberUpdatedState(score)
    val currentOnScoreChange by rememberUpdatedState(onScoreChange)
    val requestId = rememberSaveable { UUID.randomUUID().toString() }
    // The item that gets the next picked image, or NO_INDEX to add items
    var pickingFor by rememberSaveable { mutableIntStateOf(NO_INDEX) }

    fun changeItem(index: Int, change: (NewScoreItem) -> NewScoreItem) {
        currentOnScoreChange(
            currentScore.copy(
                items = currentScore.items.mapIndexed { i, item -> if (i == index) change(item) else item }
            )
        )
    }

    fun pickImages(index: Int, maxCount: Int) {
        pickingFor = index
        coroutineScope.emitGlobalEvent(
            GlobalEvent.StartSelectImages(requestId, maxCount, PickMediasRequest.ImageOnly)
        )
    }

    onGlobalEvent<GlobalEvent.SelectedImages>(
        coroutineScope,
        filter = { it.id == requestId }
    ) { event ->
        val uris = event.images.map { it.toString() }
        if (uris.isNotEmpty()) {
            if (pickingFor == NO_INDEX) {
                currentOnScoreChange(
                    currentScore.copy(
                        items = (currentScore.items + uris.map { NewScoreItem(imageUri = it) })
                            .take(NewScore.MAX_ITEMS)
                    )
                )
            } else {
                changeItem(pickingFor) { it.copy(imageUri = uris.first()) }
            }
        }
    }

    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_edit_score)) },
        buttons = {
            Button(
                onClick = {
                    val problem = score.findProblem()
                    if (problem == null) dismiss() else context.toastShort(problem.messageId)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(id = R.string.btn_finish_score))
            }
            if (!score.isEmpty) {
                DialogNegativeButton(
                    text = stringResource(id = R.string.btn_remove_score),
                    onClick = { onScoreChange(null) }
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 400.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            score.items.forEachIndexed { index, item ->
                ScoreItemEditor(
                    number = index + 1,
                    item = item,
                    onChange = { changed -> changeItem(index) { changed } },
                    onPickImage = { pickImages(index, 1) },
                    onRemove = {
                        onScoreChange(
                            score.copy(items = score.items.filterIndexed { i, _ -> i != index })
                        )
                    }
                )
            }
            if (score.items.size < NewScore.MAX_ITEMS) {
                Text(
                    text = stringResource(
                        id = R.string.btn_add_score_items,
                        score.items.size,
                        NewScore.MAX_ITEMS
                    ),
                    color = ExtendedTheme.colors.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            pickImages(
                                NO_INDEX,
                                min(MAX_PICKED_IMAGES, NewScore.MAX_ITEMS - score.items.size)
                            )
                        }
                        .padding(vertical = 12.dp)
                )
            }
            if (!score.isEmpty) {
                LevelLimitRow(
                    levelLimit = score.levelLimit,
                    onChange = { onScoreChange(score.copy(levelLimit = it)) }
                )
            }
        }
    }
}

@Composable
private fun ScoreItemEditor(
    number: Int,
    item: NewScoreItem,
    onChange: (NewScoreItem) -> Unit,
    onPickImage: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ExtendedTheme.colors.chip)
                .clickable(
                    onClickLabel = stringResource(id = R.string.desc_score_image, number),
                    onClick = onPickImage
                ),
            contentAlignment = Alignment.Center
        ) {
            if (item.imageUri != null) {
                PickedImage(
                    imageUri = item.imageUri,
                    contentDescription = stringResource(id = R.string.desc_score_image, number),
                    modifier = Modifier.fillMaxSize(),
                    // A tap picks another picture
                    canRetry = false
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(id = R.string.desc_score_image, number)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EditorTextField(
                value = item.name,
                onValueChange = { onChange(item.copy(name = NewScore.cleanName(it))) },
                placeholder = stringResource(id = R.string.hint_score_name)
            )
            EditorTextField(
                value = item.description,
                onValueChange = {
                    onChange(
                        item.copy(
                            description = NewScore.limitLength(it, NewScore.MAX_DESCRIPTION_LENGTH)
                        )
                    )
                },
                placeholder = stringResource(id = R.string.hint_score_description)
            )
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(id = R.string.desc_remove_score_item, number)
            )
        }
    }
}

@Composable
private fun LevelLimitRow(
    levelLimit: Int,
    onChange: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = scoreLevelText(levelLimit), modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange(levelLimit - 1) }, enabled = levelLimit > 0) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = stringResource(id = R.string.desc_lower_score_level)
            )
        }
        IconButton(
            onClick = { onChange(levelLimit + 1) },
            enabled = levelLimit < NewScore.MAX_LEVEL_LIMIT
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(id = R.string.desc_raise_score_level)
            )
        }
    }
}

@Composable
internal fun scoreLevelText(levelLimit: Int): String =
    if (levelLimit == 0) {
        stringResource(id = R.string.text_score_no_level_limit)
    } else {
        stringResource(id = R.string.text_score_level_limit, levelLimit)
    }

internal val NewScore.Problem.messageId: Int
    get() = when (this) {
        NewScore.Problem.TITLE_LENGTH -> R.string.toast_score_title_length
        NewScore.Problem.TEXT_TOO_LONG -> R.string.toast_score_text_length
        NewScore.Problem.TOO_FEW_ITEMS -> R.string.toast_score_too_few_items
        NewScore.Problem.NO_NAME -> R.string.toast_score_no_name
        NewScore.Problem.DUPLICATE_NAME -> R.string.toast_score_duplicate_name
        NewScore.Problem.NO_IMAGE -> R.string.toast_score_no_image
    }
