package app.clipalarm;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A video's title and channel from YouTube's public oEmbed endpoint (no API key). Its answer
 * also says whether the video can be embedded: 401 means the owner does not allow playing it in
 * other apps, 404 that it is gone or private.
 */
final class VideoInfo {
    /** What to tell about a video that was not found, may not be played, or got no answer: a string. 0: all is well. */
    final int problem;
    final String title;
    final String channel;

    private VideoInfo(int problem, String title, String channel) {
        this.problem = problem;
        this.title = title;
        this.channel = channel;
    }

    /** Looks the video up off the main thread; {@code then} runs on the main thread. */
    static void fetch(String videoId, Consumer<VideoInfo> then) {
        Fetch.inBackground(() -> load(videoId), then);
    }

    private static VideoInfo load(String videoId) {
        try {
            String page = URLEncoder.encode(VideoLink.watchUrl(videoId, 0), StandardCharsets.UTF_8.name());
            byte[] answer = Fetch.get("https://www.youtube.com/oembed?format=json&url=" + page);
            JSONObject video = new JSONObject(new String(answer, StandardCharsets.UTF_8));
            return new VideoInfo(0, video.optString("title"), video.optString("author_name"));
        } catch (Fetch.Refused e) {
            return new VideoInfo(problem(e.code), "", "");
        } catch (IOException | JSONException e) {
            return new VideoInfo(R.string.video_no_answer, "", "");
        }
    }

    private static int problem(int code) {
        switch (code) {
            case 401:
            case 403:
                return R.string.video_not_embeddable;
            case 400:
            case 404:
                return R.string.video_not_found;
            default:
                return R.string.video_no_answer;
        }
    }
}
