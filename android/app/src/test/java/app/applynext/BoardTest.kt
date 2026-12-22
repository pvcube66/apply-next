package app.applynext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoardTest {
    @Test fun boardLinks() {
        val feed = "https://www.pinterest.com/someone/nice-places.rss"
        assertEquals(feed, Board.feed("https://in.pinterest.com/someone/nice-places/"))
        assertEquals(feed, Board.feed("pinterest.com/someone/nice-places?invite=abc"))
        assertEquals(feed, Board.feed(feed))
        assertEquals("https://www.pinterest.com/someone/feed.rss", Board.feed("https://www.pinterest.com/someone/"))
        for (other in listOf("https://in.pinterest.com/", "https://www.pinterest.com/pin/12345/", "https://example.com/a/b", ""))
            assertNull(other, Board.feed(other))
    }

    @Test fun feedPictures() {
        val xml = "<item>&lt;img src=\"https://i.pinimg.com/236x/aa/bb/one.jpg\"&gt;</item>" +
            "<item><img src=\"https://i.pinimg.com/236x/aa/bb/one.jpg\"><img src=\"https://i.pinimg.com/236x/cc/two.png\"></item>"
        assertEquals(listOf("https://i.pinimg.com/736x/aa/bb/one.jpg", "https://i.pinimg.com/736x/cc/two.png"), Board.picturesIn(xml))
    }
}
