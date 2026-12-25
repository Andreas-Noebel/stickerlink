package de.andreasnoebel.stickerlink.api.seventv

interface SevenTVClient {

    /** Throws an [java.io.IOException] if 7TV could not be reached. */
    @Throws(Exception::class)
    suspend fun searchEmotes(searchTerm: String, offset: Int = 0, limit: Int = 50, retry: Int=3): SevenTVSearchEmoteResult

}

data class SevenTVEmote(
    val name: String,
    val id: String,
    val link: String,
    val linkPreview: String,
)

data class SevenTVSearchEmoteResult(
    val data: List<SevenTVEmote>,
    val amount: Int
)
