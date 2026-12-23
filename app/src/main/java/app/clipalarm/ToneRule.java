package app.clipalarm;

/**
 * When the backup tone sounds in a ring: whenever no video is heard, once what the ring waits for
 * has had its time. From then on it sounds until a video plays. Times are in milliseconds into the
 * ring. Pure Java: {@link Ring} says what happens, and plays the tone.
 */
final class ToneRule {
    /** For the alarm screen to show. It does not while the phone is in use: a heads-up does. */
    static final long SCREEN_MILLIS = 4_000;
    /** For the video to start: the page, the player, maybe an ad. */
    static final long START_MILLIS = 40_000;
    /** For a video that stopped (buffering, network lost, paused) to go on. */
    static final long STALL_MILLIS = 20_000;

    /** No time to start at, while a video is heard. */
    private static final long NEVER = Long.MAX_VALUE;

    private long from = SCREEN_MILLIS;
    private String why = "alarm screen not shown";
    private boolean played;

    /** Whether the tone sounds {@code now}. */
    boolean sounds(long now) {
        return now >= from;
    }

    /** Why it sounds, for the log and the report. */
    String why() {
        return why;
    }

    /** Whether the video has been heard: on the alarm screen or, once it moved, in the YouTube app. */
    boolean played() {
        return played;
    }

    /** The alarm screen shows, and loads the video. */
    void screenShown(long now) {
        if (!played && !sounds(now)) await(now, START_MILLIS, "video did not start");
    }

    /** The video moved to the YouTube app, which has to load it. */
    void handedOff(long now) {
        played = false;
        await(now, START_MILLIS, "nothing playing after the handoff");
    }

    /** Whether the video is heard. May be told over and over. */
    void video(long now, boolean heard) {
        if (heard) {
            played = true;
            from = NEVER;
        } else if (from == NEVER) {
            await(now, STALL_MILLIS, "video stopped playing");
        }
    }

    /** There is no video to wait for: the tone, at once. */
    void fail(long now, String why) {
        if (!sounds(now)) await(now, 0, why);
    }

    private void await(long now, long millis, String why) {
        from = now + millis;
        this.why = why;
    }
}
