package app.clipalarm;

import android.content.Context;
import android.os.UserManager;

/** Why the video does not carry a ring: the backup tone does, and the alarm screen says why. */
enum NoVideo {
    NO_VIDEO("no video", R.string.status_no_video),
    LOCKED_SINCE_BOOT("phone not unlocked since reboot", R.string.status_locked_since_boot),
    MEDIA_SILENCED("Do Not Disturb silences media", R.string.status_media_silenced),
    MEDIA_ELSEWHERE("media not on the phone's speaker", R.string.status_media_elsewhere),
    PLAYER_DIED("the video player stopped working", R.string.status_player_died);

    /** For the log and Settings' report of the last alarm. */
    final String reason;
    /** The alarm screen's status line. */
    final int status;

    NoVideo(String reason, int status) {
        this.reason = reason;
        this.status = status;
    }

    /**
     * Why the video cannot carry a ring of {@code alarm} that starts now, or null when it can: there
     * is one, WebView can run (not before the first unlock), and media can be heard from the phone.
     */
    static NoVideo at(Context context, Alarm alarm, MediaOutput media) {
        if (!alarm.hasVideo()) return NO_VIDEO;
        if (!context.getSystemService(UserManager.class).isUserUnlocked()) return LOCKED_SINCE_BOOT;
        return unheard(media);
    }

    /** Why a video could not be heard, going by where media plays, or null when it can. */
    static NoVideo unheard(MediaOutput media) {
        switch (media.hearing) {
            case SILENCED:
                return MEDIA_SILENCED;
            case ELSEWHERE:
                return MEDIA_ELSEWHERE;
            default:
                return null;
        }
    }
}
