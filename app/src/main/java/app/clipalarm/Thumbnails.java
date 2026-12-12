package app.clipalarm;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Video thumbnails for the alarm list and the editor: YouTube's public 320×180 image of the
 * video, downloaded once into the cache folder (Android may clear it; it is then fetched again).
 */
final class Thumbnails {
    private Thumbnails() {}

    private static final int MAX_BYTES = 512 * 1024;
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> MEMORY = new LruCache<String, Bitmap>(4 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    /**
     * Shows the video's thumbnail in {@code view}, now if it is at hand, else once it is loaded.
     * A view given another video meanwhile keeps that one.
     */
    static void show(ImageView view, String videoId) {
        view.setTag(R.id.thumbnail_video, videoId);
        Bitmap cached = MEMORY.get(videoId);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageDrawable(null);
        if (!VideoLink.isValidId(videoId)) return;
        Context app = view.getContext().getApplicationContext();
        EXECUTOR.execute(() -> {
            Bitmap bitmap = load(app, videoId);
            if (bitmap == null) return;
            MAIN.post(() -> {
                MEMORY.put(videoId, bitmap);
                if (videoId.equals(view.getTag(R.id.thumbnail_video))) view.setImageBitmap(bitmap);
            });
        });
    }

    private static Bitmap load(Context context, String videoId) {
        File dir = new File(context.getCacheDir(), "thumbnails");
        // The id is checked against [A-Za-z0-9_-]{11}, so it is a safe file name.
        File file = new File(dir, videoId + ".jpg");
        if (!file.isFile() && !(dir.isDirectory() || dir.mkdirs())) return null;
        if (!file.isFile() && !download(videoId, dir, file)) return null;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getPath());
        if (bitmap == null) file.delete();
        return bitmap;
    }

    private static boolean download(String videoId, File dir, File target) {
        HttpURLConnection c = null;
        File part = null;
        try {
            c = (HttpURLConnection) new URL("https://i.ytimg.com/vi/" + videoId + "/mqdefault.jpg").openConnection();
            c.setConnectTimeout(10_000);
            c.setReadTimeout(10_000);
            if (c.getResponseCode() != 200) return false;
            // Its own file per download, renamed when complete: two loads of one video never
            // write into the same file, and a cut-off download is never decoded.
            part = File.createTempFile(videoId, ".part", dir);
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[8192];
                int total = 0;
                for (int n; (n = in.read(buffer)) > 0; ) {
                    total += n;
                    if (total > MAX_BYTES) return false;
                    out.write(buffer, 0, n);
                }
            }
            return part.renameTo(target);
        } catch (IOException e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
            if (part != null && part.exists()) part.delete();
        }
    }
}
