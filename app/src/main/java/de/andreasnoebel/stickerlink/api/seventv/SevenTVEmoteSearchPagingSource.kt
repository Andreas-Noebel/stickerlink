package de.andreasnoebel.stickerlink.api.seventv

import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.CancellationException

class SevenTVEmoteSearchPagingSource(
    private val searchTerm: String,
    private val api: SevenTVClient
) : PagingSource<Int, SevenTVEmote>() {
    companion object {
        const val PAGE_SIZE = 48

        // Limits given by the 7TV API, which answers with an error beyond them
        const val MAX_PAGE = 100
        const val MAX_QUERY_LENGTH = 100
    }

    override fun getRefreshKey(state: PagingState<Int, SevenTVEmote>): Int? {
        return state.anchorPosition?.let { anchorPosition ->
            val page = state.closestPageToPosition(anchorPosition)
            page?.prevKey?.plus(1) ?: page?.nextKey?.minus(1)
        }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, SevenTVEmote> {
        return try {
            val pageNumber = params.key ?: 1
            val result =
                api.searchEmotes(searchTerm, offset = pageNumber, limit = PAGE_SIZE, retry = 1)
            val prevKey = if (pageNumber > 1) pageNumber - 1 else null
            val hasMore = PAGE_SIZE * pageNumber < result.amount && pageNumber < MAX_PAGE
            val nextKey = if (hasMore) pageNumber + 1 else null
            LoadResult.Page(
                data = result.data,
                prevKey = prevKey,
                nextKey = nextKey
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }

    }
}