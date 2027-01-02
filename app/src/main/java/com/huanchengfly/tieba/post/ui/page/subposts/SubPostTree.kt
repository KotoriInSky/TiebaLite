package com.huanchengfly.tieba.post.ui.page.subposts

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.models.protos.PbContent
import com.huanchengfly.tieba.post.api.models.protos.resolvedAuthorId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

internal const val MAX_SUB_POST_VISUAL_DEPTH = 3
internal const val AUTO_COLLAPSE_REPLY_THRESHOLD = 5
internal const val MAX_EMOTICON_ONLY_COUNT = 3

internal data class SubPostReplyTarget(
    val uid: Long?,
    val name: String?,
)

@Immutable
internal data class SubPostTreeNode(
    val item: SubPostItemData,
    val depth: Int,
    val parentId: Long?,
    val parentAuthorName: String? = null,
    val ancestorIds: ImmutableList<Long>,
    val descendantCount: Int,
    val hasChildren: Boolean,
)

@Immutable
internal data class SubPostCluster(
    val root: SubPostTreeNode,
    val replies: ImmutableList<SubPostTreeNode>,
)

private val LEGACY_REPLY_PREFIX_REGEX = Regex("^回复\\s+@?([^:：\\n]{1,40}?)\\s*[:：][ \\t]*")

/**
 * Extracts who a Tieba sub-post is replying to from its leading `PbContent` fragments.
 *
 * Tieba's `pb/floor` protobuf does not carry a `parent_id` / `quote_spid` field; replies to
 * another sub-post instead start with `"回复 "` + `PbContent(type = 4, uid, text)` + `" :..."`
 * (or legacy plain text `"回复 用户名 :..."`).
 */
internal fun extractReplyTarget(content: List<PbContent>): SubPostReplyTarget? {
    if (content.isEmpty()) return null
    val first = content[0]
    if (first.type == 0 && first.text.trim() == "回复" && content.size >= 2) {
        val mention = content[1]
        if (mention.type == 4) {
            val hasColonAfter = content.size == 2 || (
                content[2].type == 0 && content[2].text.trimStart().let {
                    it.startsWith(":") || it.startsWith("：")
                }
            )
            if (hasColonAfter) {
                val uid = mention.uid.takeIf { it > 0L }
                val name = mention.text.trim().takeIf { it.isNotEmpty() }
                if (uid != null || name != null) {
                    return SubPostReplyTarget(uid = uid, name = name)
                }
            }
        }
    }
    if (first.type == 0) {
        val match = LEGACY_REPLY_PREFIX_REGEX.find(first.text.trimStart())
        val name = match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        if (name != null) {
            return SubPostReplyTarget(uid = null, name = name)
        }
    }
    return null
}

/**
 * Strips the leading `"回复 用户名 : "` prefix from a nested reply's protobuf fragments when the
 * reply target is already communicated structurally by indentation / `▸ parentAuthor`.
 *
 * Falls back to the original [content] if stripping would leave no visible fragments.
 */
internal fun stripLeadingReplyPrefix(content: List<PbContent>): List<PbContent> {
    if (content.isEmpty()) return content
    val first = content[0]
    if (first.type == 0 && first.text.trim() == "回复" && content.size >= 2) {
        val mention = content[1]
        if (mention.type == 4) {
            if (content.size == 2) {
                // Nothing after the mention — keep original so the bubble is never empty
                return content
            }
            val third = content[2]
            if (third.type == 0) {
                val trimmedStart = third.text.trimStart()
                if (trimmedStart.startsWith(":") || trimmedStart.startsWith("：")) {
                    val afterColon = trimmedStart.substring(1).trimStart(' ', '\t')
                    val result = ArrayList<PbContent>(content.size - 2)
                    if (afterColon.isNotEmpty()) {
                        result.add(third.copy(text = afterColon))
                    }
                    for (i in 3 until content.size) {
                        result.add(content[i])
                    }
                    return if (hasVisibleContent(result)) result else content
                }
            }
        }
    }
    if (first.type == 0) {
        val trimmedLeading = first.text.trimStart()
        val match = LEGACY_REPLY_PREFIX_REGEX.find(trimmedLeading)
        if (match != null) {
            val remainder = trimmedLeading.substring(match.range.last + 1)
            val result = ArrayList<PbContent>(content.size)
            if (remainder.isNotEmpty()) {
                result.add(first.copy(text = remainder))
            }
            for (i in 1 until content.size) {
                result.add(content[i])
            }
            return if (hasVisibleContent(result)) result else content
        }
    }
    return content
}

private fun hasVisibleContent(content: List<PbContent>): Boolean =
    content.any { fragment ->
        fragment.type != 0 || fragment.text.isNotBlank()
    }

/**
 * Returns `true` when [content] consists solely of 1..[MAX_EMOTICON_ONLY_COUNT] Tieba emoticons
 * (`type == 2`), optionally separated only by whitespace fragments (`type == 0` with blank text).
 */
internal fun isEmoticonOnlyContent(content: List<PbContent>): Boolean {
    if (content.isEmpty()) return false
    var emoticonCount = 0
    for (fragment in content) {
        when (fragment.type) {
            2 -> {
                emoticonCount++
                if (emoticonCount > MAX_EMOTICON_ONLY_COUNT) return false
            }

            0 -> {
                if (fragment.text.isNotBlank()) return false
            }

            else -> return false
        }
    }
    return emoticonCount in 1..MAX_EMOTICON_ONLY_COUNT
}

/**
 * Returns the root IDs of [clusters] whose nested reply count strictly exceeds [threshold],
 * so very long discussion branches can start collapsed without hiding short exchanges.
 */
internal fun defaultCollapsedClusterIds(
    clusters: List<SubPostCluster>,
    threshold: Int = AUTO_COLLAPSE_REPLY_THRESHOLD,
): Set<Long> {
    if (clusters.isEmpty()) return emptySet()
    val result = HashSet<Long>()
    for (cluster in clusters) {
        if (cluster.replies.size > threshold) {
            result.add(cluster.root.item.id)
        }
    }
    return result
}

/**
 * Reconstructs a best-effort Reddit-style nested tree from flat chronological Tieba sub-posts.
 *
 * - Processes items in chronological `(time, id)` order so parent edges are strictly acyclic.
 * - When the target user has multiple earlier sub-posts, prefers the most recent one that was
 *   replying to the current author (active back-and-forth branch), otherwise attaches to that
 *   user's latest earlier sub-post.
 * - Unmatched / cross-page replies fall back to root (`depth = 0`).
 */
internal fun buildSubPostTree(items: List<SubPostItemData>): ImmutableList<SubPostTreeNode> {
    if (items.isEmpty()) return persistentListOf()

    val chronological = items.sortedWith(
        compareBy<SubPostItemData>({ it.subPost.get { time } }, { it.id })
    )
    val roots = mutableListOf<SubPostItemData>()
    val childrenByParentId = LinkedHashMap<Long, MutableList<SubPostItemData>>()
    val targetById = HashMap<Long, SubPostReplyTarget>(chronological.size)
    val seen = ArrayList<SubPostItemData>(chronological.size)

    for (current in chronological) {
        val currentSubPost = current.subPost.get()
        val target = extractReplyTarget(currentSubPost.content)
        if (target != null) {
            targetById[current.id] = target
        }

        val parent = if (target != null) {
            findBestParent(
                currentAuthorId = currentSubPost.resolvedAuthorId,
                currentAuthorNames = authorNamesOf(current),
                target = target,
                candidates = seen,
                targetById = targetById,
            )
        } else {
            null
        }

        if (parent != null) {
            childrenByParentId.getOrPut(parent.id) { mutableListOf() }.add(current)
        } else {
            roots.add(current)
        }
        seen.add(current)
    }

    val descendantCountById = HashMap<Long, Int>(chronological.size)
    fun countDescendants(id: Long): Int {
        descendantCountById[id]?.let { return it }
        val children = childrenByParentId[id].orEmpty()
        var total = 0
        for (child in children) {
            total += 1 + countDescendants(child.id)
        }
        descendantCountById[id] = total
        return total
    }
    for (root in roots) {
        countDescendants(root.id)
    }

    val flattened = ArrayList<SubPostTreeNode>(chronological.size)
    fun emit(
        item: SubPostItemData,
        depth: Int,
        parentId: Long?,
        parentAuthorName: String?,
        ancestors: List<Long>,
    ) {
        val children = childrenByParentId[item.id].orEmpty()
        val descendants = descendantCountById[item.id] ?: 0
        flattened.add(
            SubPostTreeNode(
                item = item,
                depth = depth,
                parentId = parentId,
                parentAuthorName = parentAuthorName,
                ancestorIds = ancestors.toImmutableList(),
                descendantCount = descendants,
                hasChildren = children.isNotEmpty(),
            )
        )
        if (children.isNotEmpty()) {
            val childAncestors = ancestors + item.id
            val selfDisplayName = primaryAuthorNameOf(item)
            for (child in children) {
                val resolvedParentName = selfDisplayName ?: targetById[child.id]?.name
                emit(child, depth + 1, item.id, resolvedParentName, childAncestors)
            }
        }
    }

    for (root in roots) {
        emit(root, depth = 0, parentId = null, parentAuthorName = null, ancestors = emptyList())
    }
    return flattened.toImmutableList()
}

/**
 * Groups flattened DFS [SubPostTreeNode]s into root clusters (`depth == 0` + all its nested
 * replies in DFS order) so each thread cluster can animate collapse/expand cleanly as a unit.
 */
internal fun groupSubPostClusters(nodes: List<SubPostTreeNode>): ImmutableList<SubPostCluster> {
    if (nodes.isEmpty()) return persistentListOf()
    val clusters = ArrayList<SubPostCluster>()
    var currentRoot: SubPostTreeNode? = null
    var currentReplies = ArrayList<SubPostTreeNode>()

    fun flush() {
        val root = currentRoot ?: return
        clusters.add(SubPostCluster(root = root, replies = currentReplies.toImmutableList()))
        currentRoot = null
        currentReplies = ArrayList()
    }

    for (node in nodes) {
        if (node.depth == 0) {
            flush()
            currentRoot = node
        } else if (currentRoot != null) {
            currentReplies.add(node)
        } else {
            // Defensive fallback if input wasn't rooted at depth 0
            clusters.add(SubPostCluster(root = node, replies = persistentListOf()))
        }
    }
    flush()
    return clusters.toImmutableList()
}

private fun findBestParent(
    currentAuthorId: Long,
    currentAuthorNames: Set<String>,
    target: SubPostReplyTarget,
    candidates: List<SubPostItemData>,
    targetById: Map<Long, SubPostReplyTarget>,
): SubPostItemData? {
    val matching = candidates.filter { matchesTarget(it, target) }
    if (matching.isEmpty()) return null

    // Prefer an active ping-pong branch where the target user recently replied to currentAuthor
    for (i in matching.lastIndex downTo 0) {
        val candidate = matching[i]
        val candidateTarget = targetById[candidate.id] ?: continue
        if (isTargetingAuthor(candidateTarget, currentAuthorId, currentAuthorNames)) {
            return candidate
        }
    }
    return matching.last()
}

private fun matchesTarget(candidate: SubPostItemData, target: SubPostReplyTarget): Boolean {
    val subPost = candidate.subPost.get()
    val candidateUid = subPost.resolvedAuthorId
    if (target.uid != null && target.uid > 0L && candidateUid > 0L) {
        return candidateUid == target.uid
    }
    val targetName = target.name?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    return targetName in authorNamesOf(candidate)
}

private fun isTargetingAuthor(
    target: SubPostReplyTarget,
    authorId: Long,
    authorNames: Set<String>,
): Boolean {
    if (target.uid != null && target.uid > 0L && authorId > 0L) {
        return target.uid == authorId
    }
    val targetName = target.name?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    return targetName in authorNames
}

private fun primaryAuthorNameOf(item: SubPostItemData): String? {
    val author = item.subPost.get().author ?: return null
    return author.nameShow.trim().takeIf { it.isNotEmpty() }
        ?: author.name.trim().takeIf { it.isNotEmpty() }
}

private fun authorNamesOf(item: SubPostItemData): Set<String> {
    val author = item.subPost.get().author ?: return emptySet()
    val names = HashSet<String>(2)
    author.nameShow.trim().takeIf { it.isNotEmpty() }?.let { names.add(it) }
    author.name.trim().takeIf { it.isNotEmpty() }?.let { names.add(it) }
    return names
}

internal fun flattenVisibleTree(
    nodes: List<SubPostTreeNode>,
    collapsedIds: Set<Long>,
): ImmutableList<SubPostTreeNode> {
    if (nodes.isEmpty() || collapsedIds.isEmpty()) return nodes.toImmutableList()
    return nodes.filter { node ->
        node.ancestorIds.none { it in collapsedIds }
    }.toImmutableList()
}

internal fun expandAncestorsFor(
    nodes: List<SubPostTreeNode>,
    targetId: Long,
    collapsedIds: Set<Long>,
): Set<Long> {
    if (collapsedIds.isEmpty()) return collapsedIds
    val target = nodes.firstOrNull { it.item.id == targetId } ?: return collapsedIds
    if (target.ancestorIds.none { it in collapsedIds }) return collapsedIds
    return collapsedIds - target.ancestorIds.toSet()
}
