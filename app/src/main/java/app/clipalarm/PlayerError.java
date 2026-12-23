package app.clipalarm;

import android.content.Context;

/**
 * Why YouTube's player does not play a video, by the code it gives: in words for the ring report
 * and the alarm screen, and whether loading it again may help.
 */
final class PlayerError {
    private final int code;
    /** For the report, or "" for a code not known here. */
    private final String meaning;
    /** For the alarm screen: a string, or 0, which leaves it with the code. */
    private final int text;
    /** It may pass: the player loads again. A removed video, or one other apps may not play, stays so. */
    final boolean passing;

    private PlayerError(int code, String meaning, int text, boolean passing) {
        this.code = code;
        this.meaning = meaning;
        this.text = text;
        this.passing = passing;
    }

    static PlayerError of(int code) {
        switch (code) {
            case -2: // not YouTube's: assets/player.html could not load the player
                return new PlayerError(code, "no connection", R.string.error_offline, true);
            case 2:
                return new PlayerError(code, "not a valid video", R.string.error_bad_id, false);
            case 5:
                return new PlayerError(code, "YouTube's player failed", 0, true);
            case 100:
                return new PlayerError(code, "video removed or private", R.string.error_removed, false);
            case 101:
            case 150:
                return new PlayerError(code, "not allowed in other apps", R.string.error_no_embed, false);
            case 153:
                return new PlayerError(code, "no Referer", 0, false);
            default:
                return new PlayerError(code, "", 0, false);
        }
    }

    /** For the log and Settings' report of the last alarm: "player error -2 (no connection)". */
    @Override
    public String toString() {
        return "player error " + code + (meaning.isEmpty() ? "" : " (" + meaning + ")");
    }

    /** The alarm screen's status line. */
    String status(Context context) {
        String why = text == 0 ? context.getString(R.string.error_code, code) : context.getString(text);
        return context.getString(passing ? R.string.status_player_retry : R.string.status_player_error, why);
    }
}
