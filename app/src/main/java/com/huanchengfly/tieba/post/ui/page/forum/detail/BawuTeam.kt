package com.huanchengfly.tieba.post.ui.page.forum.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.BawuRoleInfoPub
import com.huanchengfly.tieba.post.api.models.protos.BawuTeam
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.thread.UserNameText
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.UserHeader
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.Util.getIconColorByLevel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** Everyone with the same task in a forum */
@Immutable
data class BawuGroup(val role: String, val members: ImmutableList<BawuMember>)

@Immutable
data class BawuMember(
    val uid: Long,
    val userName: String,
    val nickname: String,
    val portrait: String,
    val level: Int,
    val levelName: String,
) {
    /** Only the nickname, whatever the setting for names is: there is little room. */
    val displayName: String
        get() = nickname.ifBlank { userName }
}

fun BawuTeam.toGroups(): ImmutableList<BawuGroup> = bawu_team_list
    .filter { it.role_name != ASSISTANT_ROLE }
    .map { role -> BawuGroup(role.role_name, role.role_info.map { it.toMember() }.toImmutableList()) }
    .filter { it.members.isNotEmpty() }
    .toImmutableList()

private fun BawuRoleInfoPub.toMember() = BawuMember(
    uid = user_id,
    userName = user_name,
    nickname = name_show,
    portrait = portrait,
    level = user_level,
    levelName = level_name
)

/** The first group are the owners. They get more room than their helpers. */
@Composable
internal fun BawuTeamList(
    groups: ImmutableList<BawuGroup>,
    onUserClick: (uid: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        groups.forEachIndexed { index, group ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(id = R.string.text_bawu_group, group.role, group.members.size),
                    style = MaterialTheme.typography.subtitle2,
                    color = ExtendedTheme.colors.textSecondary
                )
                if (index == 0) group.members.forEach { OwnerRow(it, onUserClick) }
                else HelperGrid(group.members, onUserClick)
            }
        }
    }
}

/** Without an id there is no page to open. */
private fun Modifier.opensUser(member: BawuMember, onUserClick: (uid: Long) -> Unit) =
    clip(RoundedCornerShape(8.dp))
        .then(if (member.uid > 0) Modifier.clickable { onUserClick(member.uid) } else Modifier)

@Composable
private fun OwnerRow(member: BawuMember, onUserClick: (uid: Long) -> Unit) {
    UserHeader(
        avatar = { MemberAvatar(member) },
        name = {
            UserNameText(
                userName = AnnotatedString(member.displayName),
                userLevel = member.level
            )
        },
        desc = if (member.levelName.isBlank()) null else {
            { Text(text = member.levelName) }
        },
        modifier = Modifier.opensUser(member, onUserClick)
    )
}

@Composable
private fun HelperGrid(members: ImmutableList<BawuMember>, onUserClick: (uid: Long) -> Unit) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val shown = if (isExpanded) members else members.take(COLLAPSED_ROWS * COLUMNS)
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.animateContentSize(tween(250))
    ) {
        shown.chunked(COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { HelperItem(it, onUserClick, Modifier.weight(1f)) }
                // Keeps the columns of an unfinished row in place
                repeat(COLUMNS - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
        if (members.size > COLLAPSED_ROWS * COLUMNS) {
            Text(
                text = if (isExpanded) stringResource(id = R.string.btn_bawu_collapse)
                else stringResource(id = R.string.btn_bawu_expand, members.size),
                color = ExtendedTheme.colors.primary,
                style = MaterialTheme.typography.body2,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { isExpanded = !isExpanded }
                    .padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun HelperItem(member: BawuMember, onUserClick: (uid: Long) -> Unit, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .opensUser(member, onUserClick)
            .padding(vertical = 4.dp)
    ) {
        MemberAvatar(member)
        Text(
            text = member.displayName,
            color = ExtendedTheme.colors.text,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (member.level > 0) {
            Text(
                text = stringResource(id = R.string.text_bawu_level, member.level),
                color = Color(getIconColorByLevel("${member.level}")),
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun MemberAvatar(member: BawuMember) {
    Avatar(
        data = StringUtil.getAvatarUrl(member.portrait),
        size = Sizes.Medium,
        contentDescription = null
    )
}

/** Run by Tieba itself, the same in every forum */
private const val ASSISTANT_ROLE = "吧主助手"
private const val COLUMNS = 4
private const val COLLAPSED_ROWS = 2
