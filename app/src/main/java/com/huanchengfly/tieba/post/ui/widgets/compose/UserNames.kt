package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.utils.StringUtil

/**
 * The [nickname], followed by the [username] if the user wants to see both. Every page has to show
 * names this way, so the setting works everywhere.
 */
@Composable
fun userNameString(username: String?, nickname: String?): AnnotatedString =
    StringUtil.getUsernameAnnotatedString(LocalContext.current, username.orEmpty(), nickname)

@Composable
fun Account.displayName(): String = userNameString(name, nameShow).text
