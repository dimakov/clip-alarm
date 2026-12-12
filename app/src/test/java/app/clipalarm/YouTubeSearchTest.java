package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class YouTubeSearchTest {
    @Test
    public void wordsAreSearchedFor() {
        assertEquals("https://m.youtube.com/results?search_query=lofi+morning",
                YouTubeSearch.address("  lofi morning "));
        assertEquals("https://m.youtube.com/results?search_query=rain+%26+thunder",
                YouTubeSearch.address("rain & thunder"));
        // Eleven letters, like a video id, but not a link.
        assertEquals("https://m.youtube.com/results?search_query=meditations",
                YouTubeSearch.address("meditations"));
        assertEquals("https://m.youtube.com/results?search_query=%D7%A9%D7%99%D7%A8",
                YouTubeSearch.address("שיר"));
    }

    @Test
    public void aLinkOpensItsVideo() {
        assertEquals("https://m.youtube.com/watch?v=dQw4w9WgXcQ",
                YouTubeSearch.address("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertEquals("https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=42s",
                YouTubeSearch.address("Wake up to this https://youtu.be/dQw4w9WgXcQ?t=42"));
    }

    @Test
    public void nothingToLookFor() {
        assertNull(YouTubeSearch.address(null));
        assertNull(YouTubeSearch.address("   "));
    }
}
