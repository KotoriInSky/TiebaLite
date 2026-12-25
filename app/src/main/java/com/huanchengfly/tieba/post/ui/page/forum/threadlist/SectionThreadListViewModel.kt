package com.huanchengfly.tieba.post.ui.page.forum.threadlist

import androidx.compose.runtime.Stable
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.repository.ForumSectionRepository
import com.huanchengfly.tieba.post.repository.ForumSectionThreads
import com.huanchengfly.tieba.post.ui.models.ThreadItemData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

/** The threads of one section; every section has its own instance. */
@Stable
@HiltViewModel
class SectionThreadListViewModel @Inject constructor() : ForumThreadListViewModel() {
    override fun createPartialChangeProducer(): PartialChangeProducer<ForumThreadListUiIntent, ForumThreadListPartialChange, ForumThreadListUiState> =
        SectionThreadListPartialChangeProducer
}

private object SectionThreadListPartialChangeProducer :
    PartialChangeProducer<ForumThreadListUiIntent, ForumThreadListPartialChange, ForumThreadListUiState> {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun toPartialChangeFlow(intentFlow: Flow<ForumThreadListUiIntent>): Flow<ForumThreadListPartialChange> =
        merge(
            intentFlow.filterIsInstance<ForumThreadListUiIntent.Refresh>()
                .flatMapConcat { it.refreshSection() },
            intentFlow.filterIsInstance<ForumThreadListUiIntent.LoadMore>()
                .flatMapConcat { it.loadMoreOfSection() },
            intentFlow.filterIsInstance<ForumThreadListUiIntent.Agree>()
                .flatMapConcat { it.producePartialChange() },
        )

    private fun ForumThreadListUiIntent.Refresh.refreshSection(): Flow<ForumThreadListPartialChange.Refresh> {
        val section = section ?: return emptyFlow()
        return ForumSectionRepository.threadList(section, 1, sortType)
            .map<ForumSectionThreads, ForumThreadListPartialChange.Refresh> {
                ForumThreadListPartialChange.Refresh.Success(
                    threadList = it.threads.toItems(),
                    threadListIds = emptyList(),
                    goodClassifies = emptyList(),
                    hasMore = it.hasMore
                )
            }
            .onStart { emit(ForumThreadListPartialChange.Refresh.Start) }
            .catch { emit(ForumThreadListPartialChange.Refresh.Failure(it)) }
    }

    private fun ForumThreadListUiIntent.LoadMore.loadMoreOfSection(): Flow<ForumThreadListPartialChange.LoadMore> {
        val section = section ?: return emptyFlow()
        return ForumSectionRepository.threadList(section, currentPage + 1, sortType)
            .map<ForumSectionThreads, ForumThreadListPartialChange.LoadMore> {
                ForumThreadListPartialChange.LoadMore.Success(
                    threadList = it.threads.toItems(),
                    threadListIds = emptyList(),
                    currentPage = currentPage + 1,
                    hasMore = it.hasMore
                )
            }
            .onStart { emit(ForumThreadListPartialChange.LoadMore.Start) }
            .catch { emit(ForumThreadListPartialChange.LoadMore.Failure(it)) }
    }

    private fun List<ThreadInfo>.toItems() = map { ThreadItemData(it.wrapImmutable()) }
}
