package app.clipalarm;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * Video thumbnails for the alarm list and the editor: YouTube's public 320×180 image of the
 * video, downloaded once into the cache folder (Android may clear it; it is then fetched again).
 */
final class Thumbnails {
    private Thumbnails() {}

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
        Fetch.inBackground(() -> load(app, videoId), bitmap -> {
            if (bitmap == null) return;
            MEMORY.put(videoId, bitmap);
            if (videoId.equals(view.getTag(R.id.thumbnail_video))) view.setImageBitmap(bitmap);
        });
    }

    private static Bitmap load(Context context, String videoId) {
        File dir = new File(context.getCacheDir(), "thumbnails");
        // The id is checked against [A-Za-z0-9_-]{11}, so it is a safe file name.
        File file = new File(dir, videoId + ".jpg");
        if (!file.isFile() && !download(videoId, dir, file)) return null;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getPath());
        if (bitmap == null) file.delete();
        return bitmap;
    }

    /**
     * Into a file of its own, renamed when complete: two loads of one video never write into the
     * same file, and a cut-off one is never decoded.
     */
    private static boolean download(String videoId, File dir, File target) {
        try {
            byte[] image = Fetch.get("https://i.ytimg.com/vi/" + videoId + "/mqdefault.jpg");
            Files.createDirectories(dir.toPath());
            File part = File.createTempFile(videoId, ".part", dir);
            try {
                Files.write(part.toPath(), image);
                return part.renameTo(target);
            } finally {
                part.delete(); // renamed by now, unless something went wrong
            }
        } catch (IOException e) {
            return false;
        }
    }
}
