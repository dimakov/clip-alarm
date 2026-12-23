package app.clipalarm;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A YouTube video picked out of a link or of shared text: its 11-character id
 * and an optional start time.
 *
 * <p>Accepts the forms people share: {@code youtube.com/watch?v=}, {@code youtu.be/},
 * {@code /shorts/}, {@code /live/}, {@code /embed/}, {@code /v/}, on {@code www.}, {@code m.}
 * and {@code music.} hosts and {@code youtube-nocookie.com}, with {@code t=90},
 * {@code t=1m30s} or {@code start=90}. Pure Java so it is unit tested on the JVM.
 */
public final class VideoLink {
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    // The first thing in the text that looks like a YouTube address, with or without a scheme.
    private static final Pattern LINK =
            Pattern.compile(
                    "(?<![\\w.-])(?:https?://)?(?:[a-z0-9-]+\\.)*"
                            + "(?:youtube\\.com|youtube-nocookie\\.com|youtu\\.be)"
                            + "(?:/[^\\s\"'<>]*)?",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern DURATION =
            Pattern.compile("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s?)?", Pattern.CASE_INSENSITIVE);
    private static final int MAX_START_SECONDS = 24 * 3600;

    public final String id;
    public final int startSeconds;

    public VideoLink(String id, int startSeconds) {
        if (!isValidId(id)) throw new IllegalArgumentException("not a video id: " + id);
        this.id = id;
        this.startSeconds = Math.max(0, Math.min(startSeconds, MAX_START_SECONDS));
    }

    public static boolean isValidId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    /** The video in {@code text}, or null when it holds no YouTube video link. */
    public static VideoLink parse(String text) {
        if (text == null) return null;
        Matcher m = LINK.matcher(text);
        while (m.find()) {
            // Punctuation after a link in a sentence ("… youtu.be/ID." or "(…watch?v=ID)") is not part of it.
            VideoLink link = parseUrl(m.group().replaceFirst("[.,;:!?)\\]}]+$", ""));
            if (link != null) return link;
        }
        return null;
    }

    private static VideoLink parseUrl(String url) {
        String rest = url.replaceFirst("(?i)^https?://", "");
        int slash = rest.indexOf('/');
        String host = (slash < 0 ? rest : rest.substring(0, slash)).toLowerCase(Locale.ROOT);
        String pathAndQuery = slash < 0 ? "" : rest.substring(slash);
        int hash = pathAndQuery.indexOf('#');
        String fragment = hash < 0 ? "" : pathAndQuery.substring(hash + 1);
        if (hash >= 0) pathAndQuery = pathAndQuery.substring(0, hash);
        int q = pathAndQuery.indexOf('?');
        String path = q < 0 ? pathAndQuery : pathAndQuery.substring(0, q);
        String query = q < 0 ? "" : pathAndQuery.substring(q + 1);

        String id = null;
        if (isHost(host, "youtu.be")) {
            id = firstSegment(path);
        } else if (isHost(host, "youtube.com") || isHost(host, "youtube-nocookie.com")) {
            String[] parts = path.split("/");
            // parts[0] is the empty string before the leading slash.
            if (parts.length >= 2 && parts[1].equals("watch")) {
                id = param(query, "v");
            } else if (parts.length >= 3
                    && (parts[1].equals("shorts")
                            || parts[1].equals("live")
                            || parts[1].equals("embed")
                            || parts[1].equals("v")
                            || parts[1].equals("e"))) {
                id = parts[2];
            }
        }
        if (!isValidId(id)) return null;

        String t = param(query, "t");
        if (t == null) t = param(query, "start");
        if (t == null && fragment.startsWith("t=")) t = fragment.substring(2);
        return new VideoLink(id, parseDuration(t));
    }

    private static boolean isHost(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }

    private static String firstSegment(String path) {
        String[] parts = path.split("/");
        return parts.length > 1 ? parts[1] : null;
    }

    private static String param(String query, String name) {
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) return pair.substring(eq + 1);
        }
        return null;
    }

    /** Seconds in "90", "90s", "1m30s" or "1h2m3s"; 0 when absent or unreadable. */
    static int parseDuration(String value) {
        if (value == null || value.isEmpty()) return 0;
        Matcher m = DURATION.matcher(value);
        if (!m.matches()) return 0;
        try {
            long h = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
            long min = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
            long s = m.group(3) == null ? 0 : Long.parseLong(m.group(3));
            long total = h * 3600 + min * 60 + s;
            return (int) Math.min(total, MAX_START_SECONDS);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** "1:05:09" or "4:07": a start time as people read it. */
    public static String formatTime(int seconds) {
        int h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        return h > 0
                ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
                : String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    /**
     * Seconds in a typed start time: "90", "1:30", "1:02:03", or the link forms
     * "1m30s". -1 when it cannot be read.
     */
    public static int parseTypedTime(String value) {
        if (value == null) return -1;
        String v = value.trim();
        if (v.isEmpty()) return 0;
        if (v.matches("\\d{1,4}(:\\d{1,2}){1,2}")) {
            String[] parts = v.split(":");
            int total = 0;
            for (String p : parts) total = total * 60 + Integer.parseInt(p);
            return Math.min(total, MAX_START_SECONDS);
        }
        if (!DURATION.matcher(v).matches()) return -1;
        return parseDuration(v);
    }

    /** The watch page, from the start time on, as the YouTube app opens it. */
    public static String watchUrl(String id, int startSeconds) {
        return new VideoLink(id, startSeconds).pageOn("https://www.youtube.com/");
    }

    /** This video's page, from its start time on, on the YouTube site with this {@code home}. */
    String pageOn(String home) {
        return home + "watch?v=" + id + (startSeconds > 0 ? "&t=" + startSeconds + "s" : "");
    }
}
