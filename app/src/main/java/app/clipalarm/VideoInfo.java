package app.clipalarm;

import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

    private VideoInfo(String title, String channel) {
        problem = 0;
        this.title = title;
        this.channel = channel;
    }

    private VideoInfo(int problem) {
        this.problem = problem;
        title = "";
        channel = "";
    }

    interface Callback {
        void onInfo(String videoId, VideoInfo info);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Looks the video up off the main thread; {@code callback} runs on the main thread. */
    static void fetch(String videoId, Callback callback) {
        EXECUTOR.execute(() -> {
            VideoInfo info = load(videoId);
            MAIN.post(() -> callback.onInfo(videoId, info));
        });
    }

    private static VideoInfo load(String videoId) {
        HttpURLConnection c = null;
        try {
            String watch = VideoLink.watchUrl(videoId, 0);
            URL url = new URL("https://www.youtube.com/oembed?format=json&url="
                    + URLEncoder.encode(watch, StandardCharsets.UTF_8.name()));
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(10_000);
            c.setReadTimeout(10_000);
            int code = c.getResponseCode();
            if (code == 401 || code == 403) return new VideoInfo(R.string.video_not_embeddable);
            if (code == 404 || code == 400) return new VideoInfo(R.string.video_not_found);
            if (code != 200) return new VideoInfo(R.string.video_no_answer);
            JSONObject o = new JSONObject(read(c.getInputStream()));
            return new VideoInfo(o.optString("title", ""), o.optString("author_name", ""));
        } catch (IOException | JSONException e) {
            return new VideoInfo(R.string.video_no_answer);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream input = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            for (int n; (n = input.read(buffer)) > 0; ) {
                total += n;
                if (total > 256 * 1024) throw new IOException("answer too long");
                out.write(buffer, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
