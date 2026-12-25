package de.andreasnoebel.stickerlink.api

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.http.DefaultHttpEngine
import de.andreasnoebel.stickerlink.api.seventv.SevenTVApolloClient
import de.andreasnoebel.stickerlink.api.seventv.SevenTVClient

interface APIManager {
        fun getSevenTvClient(): SevenTVClient
}

class StickerLinkApiManager : APIManager {

    private val sevenTVClient: SevenTVClient = SevenTVApolloClient(
        ApolloClient.Builder()
            .serverUrl("https://7tv.io/v3/gql")
            // The default of 60 seconds is far too long for someone waiting for search results
            .httpEngine(DefaultHttpEngine(timeoutMillis = 10_000))
            .build()
    )

    override fun getSevenTvClient(): SevenTVClient = sevenTVClient

}