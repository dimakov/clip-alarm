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
    static final int OK = 0;
    static final int NOT_EMBEDDABLE = 1;
    static final int NOT_FOUND = 2;
    static final int NO_ANSWER = 3;

    final int status;
    final String title;
    final String channel;

    private VideoInfo(int status, String title, String channel) {
        this.status = status;
        this.title = title;
        this.channel = channel;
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
            if (code == 401 || code == 403) return new VideoInfo(NOT_EMBEDDABLE, "", "");
            if (code == 404 || code == 400) return new VideoInfo(NOT_FOUND, "", "");
            if (code != 200) return new VideoInfo(NO_ANSWER, "", "");
            JSONObject o = new JSONObject(read(c.getInputStream()));
            return new VideoInfo(OK, o.optString("title", ""), o.optString("author_name", ""));
        } catch (IOException | JSONException e) {
            return new VideoInfo(NO_ANSWER, "", "");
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
