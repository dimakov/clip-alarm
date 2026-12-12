package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class VideoLinkTest {
    private static void assertLink(String text, String id, int start) {
        VideoLink link = VideoLink.parse(text);
        if (link == null) throw new AssertionError("no link in " + text);
        assertEquals(text, id, link.id);
        assertEquals(text, start, link.startSeconds);
    }

    @Test
    public void readsTheCommonForms() {
        assertLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "dQw4w9WgXcQ", 0);
        assertLink("https://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ", "dQw4w9WgXcQ", 0);
        assertLink("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD123", "dQw4w9WgXcQ", 0);
        assertLink("https://youtu.be/dQw4w9WgXcQ?si=AbCdEfGh12", "dQw4w9WgXcQ", 0);
        assertLink("https://www.youtube.com/shorts/aBcDeFgHiJ0", "aBcDeFgHiJ0", 0);
        assertLink("https://www.youtube.com/live/aBcDeFgHiJ0?feature=shared", "aBcDeFgHiJ0", 0);
        assertLink("https://www.youtube-nocookie.com/embed/aBcDeFgHiJ0?start=42", "aBcDeFgHiJ0", 42);
        assertLink("youtube.com/watch?v=a-b_c-d_e-f", "a-b_c-d_e-f", 0);
        assertLink("http://YOUTU.BE/dQw4w9WgXcQ", "dQw4w9WgXcQ", 0);
    }

    @Test
    public void readsStartTimes() {
        assertLink("https://youtu.be/dQw4w9WgXcQ?t=90", "dQw4w9WgXcQ", 90);
        assertLink("https://youtu.be/dQw4w9WgXcQ?t=90s", "dQw4w9WgXcQ", 90);
        assertLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m30s", "dQw4w9WgXcQ", 90);
        assertLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1h2m3s", "dQw4w9WgXcQ", 3723);
        assertLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ#t=30", "dQw4w9WgXcQ", 30);
        assertLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=junk", "dQw4w9WgXcQ", 0);
    }

    @Test
    public void findsTheLinkInSharedText() {
        assertLink("Morning song! https://youtu.be/dQw4w9WgXcQ?si=x shared from YouTube", "dQw4w9WgXcQ", 0);
        assertLink("https://example.com then https://youtu.be/dQw4w9WgXcQ", "dQw4w9WgXcQ", 0);
    }

    @Test
    public void leavesOutPunctuationAfterTheLink() {
        assertLink("wake up to this https://youtu.be/dQw4w9WgXcQ.", "dQw4w9WgXcQ", 0);
        assertLink("(https://www.youtube.com/watch?v=dQw4w9WgXcQ)", "dQw4w9WgXcQ", 0);
        assertLink("this one: https://youtu.be/dQw4w9WgXcQ?t=90, then coffee", "dQw4w9WgXcQ", 90);
        assertLink("really? https://www.youtube.com/shorts/aBcDeFgHiJ0!!", "aBcDeFgHiJ0", 0);
    }

    @Test
    public void refusesWhatIsNotAVideo() {
        assertNull(VideoLink.parse(null));
        assertNull(VideoLink.parse(""));
        assertNull(VideoLink.parse("good morning"));
        assertNull(VideoLink.parse("https://www.youtube.com/"));
        assertNull(VideoLink.parse("https://www.youtube.com/@somechannel"));
        assertNull(VideoLink.parse("https://www.youtube.com/watch?v=short"));
        assertNull(VideoLink.parse("https://www.youtube.com/playlist?list=PL1234567890"));
        assertNull(VideoLink.parse("https://notyoutube.com/watch?v=dQw4w9WgXcQ"));
        assertNull(VideoLink.parse("https://evil-youtube.com/watch?v=dQw4w9WgXcQ"));
        assertNull(VideoLink.parse("https://youtube.com.evil.example/watch?v=dQw4w9WgXcQ"));
    }

    @Test
    public void typedStartTimes() {
        assertEquals(0, VideoLink.parseTypedTime(""));
        assertEquals(90, VideoLink.parseTypedTime("90"));
        assertEquals(90, VideoLink.parseTypedTime("1:30"));
        assertEquals(3723, VideoLink.parseTypedTime("1:02:03"));
        assertEquals(7200, VideoLink.parseTypedTime("120:00"));
        assertEquals(90, VideoLink.parseTypedTime("1m30s"));
        assertEquals(-1, VideoLink.parseTypedTime("soon"));
        assertEquals("1:30", VideoLink.formatTime(90));
        assertEquals("1:02:03", VideoLink.formatTime(3723));
        assertEquals("0:00", VideoLink.formatTime(0));
    }

    @Test
    public void watchUrl() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", VideoLink.watchUrl("dQw4w9WgXcQ", 0));
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=75s", VideoLink.watchUrl("dQw4w9WgXcQ", 75));
    }
}
