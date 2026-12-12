package app.clipalarm;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

/**
 * Where Browse YouTube's search box goes: a pasted video link opens that video, at its start
 * time; anything else is searched for on YouTube. Pure Java so it is unit tested on the JVM.
 */
final class YouTubeSearch {
    static final String HOME = "https://m.youtube.com/";

    private YouTubeSearch() {}

    /** The address for {@code text}, or null when there is nothing to look for. */
    static String address(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        VideoLink link = VideoLink.parse(text);
        if (link != null) {
            return HOME + "watch?v=" + link.id + (link.startSeconds > 0 ? "&t=" + link.startSeconds + "s" : "");
        }
        try {
            return HOME + "results?search_query=" + URLEncoder.encode(text.trim(), "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e); // every Java has UTF-8
        }
    }
}
