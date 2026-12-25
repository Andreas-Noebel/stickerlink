package de.andreasnoebel.stickerlink.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageLinksTest {

    @Test
    fun linkIsFoundInText() {
        mapOf(
            "https://a.de/x.gif" to "https://a.de/x.gif",
            "Look at this: https://a.de/x.gif?a=1&b=2. Nice!" to "https://a.de/x.gif?a=1&b=2",
            "Title\nHTTPS://a.de/x" to "HTTPS://a.de/x",
            "(https://a.de/x)" to "https://a.de/x",
            "https://a.de/x_(y)" to "https://a.de/x_(y)",
            "no link" to null,
            "file:///data/data/secret content://a/b" to null,
            "" to null
        ).forEach { (text, link) -> assertEquals(text, link, ImageLinks.findIn(text)) }
    }

    @Test
    fun pageOf7TvLeadsToTheEmote() {
        val image = "https://cdn.7tv.app/emote/60af912352a13d1adb2612ec/4x.webp"
        listOf(
            "https://7tv.app/emotes/60af912352a13d1adb2612ec",
            "https://www.7tv.app/emotes/60af912352a13d1adb2612ec?set=1",
            "http://old.7tv.app/emotes/60af912352a13d1adb2612ec/"
        ).forEach { assertEquals(image, ImageLinks.directLink(it)) }
        assertEquals(image, ImageLinks.directLink(image))
        assertEquals("https://7tv.app/emotes", ImageLinks.directLink("https://7tv.app/emotes"))
    }

    @Test
    fun connectionsAreEncrypted() =
        assertEquals("https://a.de/http://b", ImageLinks.directLink("http://a.de/http://b"))

    @Test
    fun previewImageOfAPageIsFound() {
        fun find(tag: String) = ImageLinks.findPreviewImage("<head><title>x</title>$tag</head>")
        assertEquals("https://a/b?c&d", find("""<meta property="og:image" content="https://a/b?c&amp;d">"""))
        assertEquals("/b.gif", find("""<META content='/b.gif' data-x name='twitter:image'/>"""))
        assertEquals("b", find("""<meta property=og:image content="b"/>"""))
        assertEquals("c", find("""<meta property="og:image" content=""><meta property="og:image:url" content="c">"""))
        assertNull(find("""<meta property="og:image:width" content="100"><meta name="og:title" content="t">"""))
    }
}
