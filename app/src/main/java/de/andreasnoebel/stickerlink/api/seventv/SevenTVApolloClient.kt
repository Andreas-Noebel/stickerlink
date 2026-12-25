package de.andreasnoebel.stickerlink.api.seventv

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional.Companion.present
import com.apollographql.apollo.exception.ApolloNetworkException
import io.`7tv`.SearchEmotesQuery
import io.`7tv`.type.EmoteSearchCategory
import io.`7tv`.type.EmoteSearchFilter
import kotlinx.coroutines.delay
import java.io.IOException

class SevenTVApolloClient(private val apolloClient: ApolloClient) : SevenTVClient {

    override suspend fun searchEmotes(
        searchTerm: String,
        offset: Int,
        limit: Int,
        retry: Int
    ): SevenTVSearchEmoteResult {

        val response = apolloClient.query(
            SearchEmotesQuery(
                query = searchTerm,
                page = present(offset),
                limit = present(limit),
                filter = present(EmoteSearchFilter(category = present(EmoteSearchCategory.TOP)))
            )
        ).execute()

        val emotes = response.data?.emotes
        if (emotes != null) {
            // Emotes without usable files are left out instead of failing the whole page
            val data = emotes.items.mapNotNull { it.toEmote() }
            return SevenTVSearchEmoteResult(data, emotes.count)
        }
        if (retry > 0) {
            delay(100L)
            return searchEmotes(searchTerm, offset, limit, retry - 1)
        }
        val exception = response.exception
        if (exception is ApolloNetworkException)
            throw IOException("7TV could not be reached", exception)
        throw IllegalStateException("7TV search failed: ${response.errors}", exception)
    }
}

private fun SearchEmotesQuery.Item.toEmote(): SevenTVEmote? {
    val files = host.files.filter { it.format == "WEBP" }
    val largest = files.maxByOrNull { it.height } ?: return null
    val preview = files.firstOrNull { it.name.startsWith("2x") } ?: largest
    val baseUrl = host.url.replace("//", "https://")
    return SevenTVEmote(
        name = name,
        id = id as String,
        link = "$baseUrl/${largest.name}",
        linkPreview = "$baseUrl/${preview.name}"
    )
}
