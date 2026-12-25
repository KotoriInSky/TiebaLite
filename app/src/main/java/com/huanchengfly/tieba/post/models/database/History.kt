package com.huanchengfly.tieba.post.models.database

import androidx.compose.runtime.Immutable
import org.litepal.crud.LitePalSupport

@Immutable
data class History(
    val title: String = "",
    val data: String = "",
    val type: Int = 0,
    val timestamp: Long = 0,
    val count: Int = 0,
    val extras: String? = null,
    val avatar: String? = null,
    /** The nickname */
    val username: String? = null,
    /** The user name of the Baidu account. Missing in what older versions saved. */
    val accountName: String? = null,
) : LitePalSupport() {
    val id: Long = 0L
}