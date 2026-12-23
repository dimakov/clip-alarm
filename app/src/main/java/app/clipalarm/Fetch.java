package app.clipalarm;

import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The small things the screens get from YouTube: a video's title, its thumbnail. */
final class Fetch {
    private static final int TIMEOUT_MILLIS = 10_000;
    /** Far more than a title or a thumbnail takes. */
    private static final int MAX_BYTES = 512 * 1024;
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Fetch() {}

    /** An answer other than 200 OK. */
    static final class Refused extends IOException {
        final int code;

        Refused(int code) {
            super("HTTP " + code);
            this.code = code;
        }
    }

    /** Runs {@code work} off the main thread, then {@code then} with what it gave, on the main thread. */
    static <T> void inBackground(Supplier<T> work, Consumer<T> then) {
        EXECUTOR.execute(() -> {
            T result = work.get();
            MAIN.post(() -> then.accept(result));
        });
    }

    /** What is at {@code address}. Not on the main thread. */
    static byte[] get(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(TIMEOUT_MILLIS);
        c.setReadTimeout(TIMEOUT_MILLIS);
        try {
            if (c.getResponseCode() != 200) throw new Refused(c.getResponseCode());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) > 0; ) {
                    out.write(buffer, 0, n);
                    if (out.size() > MAX_BYTES) throw new IOException("too long: " + address);
                }
            }
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }
}
