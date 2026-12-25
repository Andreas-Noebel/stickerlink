package de.andreasnoebel.stickerlink.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataKindTest {

    private fun assertInvalid(kind: MetadataKind, vararg values: String) = values.forEach {
        assertEquals(it, "", kind.clean(it))
        assertTrue(it, kind.isInvalid(it))
    }

    @Test
    fun thereIsAlwaysAPublisher() {
        val kind = MetadataKind.PUBLISHER
        assertEquals("StickerLink", kind.clean(" "))
        assertEquals("Author", kind.clean(" Author "))
        assertEquals(128, kind.clean("a".repeat(200)).length)
        assertFalse(kind.isInvalid(""))
    }

    @Test
    fun linksGetAScheme() {
        val kind = MetadataKind.LINK
        assertEquals("https://example.com", kind.clean(" example.com "))
        assertEquals("http://example.com/a?b=c#d", kind.clean("http://example.com/a?b=c#d"))
        assertEquals("HTTPS://Example.com:8080/", kind.clean("HTTPS://Example.com:8080/"))
        assertEquals("https://müller.de", kind.clean("müller.de"))
        assertInvalid(
            kind, "example", "ftp://example.com", "https://", "https://a b.de", "a b", "me@mail.com"
        )
    }

    @Test
    fun emptyValuesAreAllowed() {
        for (kind in MetadataKind.entries - MetadataKind.PUBLISHER) {
            assertEquals("", kind.clean(" "))
            assertFalse(kind.isInvalid(" "))
        }
    }

    @Test
    fun onlyEmailAddressesAreAccepted() {
        val kind = MetadataKind.EMAIL
        assertEquals("first.last+a@mail.example.com", kind.clean("first.last+a@mail.example.com "))
        assertInvalid(kind, "mail", "mail@", "mail@example", "a b@example.com", "@example.com")
    }

    @Test
    fun storeLinksLeadToTheirStore() {
        val playStore = "https://play.google.com/store/apps/details?id=app"
        assertEquals(playStore, MetadataKind.PLAY_STORE.clean(playStore))
        assertInvalid(
            MetadataKind.PLAY_STORE, "https://example.com", "https://play.google.com.example.com"
        )
        for (host in listOf("itunes.apple.com", "apps.apple.com")) assertEquals(
            "https://itunes.apple.com/app/id1", MetadataKind.APP_STORE.clean("$host/app/id1")
        )
        assertInvalid(MetadataKind.APP_STORE, playStore)
    }
}
