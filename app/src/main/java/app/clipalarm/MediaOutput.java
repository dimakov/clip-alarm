package app.clipalarm;

import android.annotation.SuppressLint;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import java.util.Arrays;
import java.util.List;

/**
 * Whether the phone's media sound, which the video plays on, can be heard from the phone itself.
 * With headphones or a Bluetooth device connected, media goes there, where a sleeper may not
 * hear it; Do Not Disturb can silence media altogether. The backup tone rings on the alarm
 * stream instead, which Android plays from the phone's speaker as well, whatever is connected.
 *
 * <p>An instance is one look at where media plays ({@link #now}).
 */
final class MediaOutput {
    enum Hearing {
        /** From the phone's speaker: the video can carry the alarm. */
        SPEAKER,
        /** On headphones or another device. */
        ELSEWHERE,
        /** Silenced by Do Not Disturb. */
        SILENCED
    }

    /** Outputs that take media from the speaker when connected (before Android 13, which says where media goes). */
    @SuppressLint("InlinedApi") // plain numbers, the same on every version
    private static final List<Integer> PERSONAL = Arrays.asList(
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST);

    /** Whether media can be heard from the phone. */
    final Hearing hearing;
    private final String description;

    private MediaOutput(Hearing hearing, String description) {
        this.hearing = hearing;
        this.description = description;
    }

    /** Where the phone's media plays now: one look, so the hearing and its description agree. */
    static MediaOutput now(Context context) {
        if (silencedByDnd(context.getSystemService(NotificationManager.class))) {
            return new MediaOutput(Hearing.SILENCED, "Do Not Disturb silences media");
        }
        AudioDeviceInfo device = route(context.getSystemService(AudioManager.class));
        return device == null
                ? new MediaOutput(Hearing.SPEAKER, "media on the speaker")
                : new MediaOutput(Hearing.ELSEWHERE, "media on " + name(device));
    }

    /** For the log and Settings' report of the last alarm. */
    @Override
    public String toString() {
        return description;
    }

    /**
     * Where media plays, as a number that changes when the output does: the media volume is
     * one per output, and is put back only on the output it was set on.
     */
    static int routeId(AudioManager audio) {
        AudioDeviceInfo device = route(audio);
        return device == null ? 0 : device.getId();
    }

    /** The output media plays on, or null for the phone's speaker. */
    private static AudioDeviceInfo route(AudioManager audio) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            List<AudioDeviceInfo> devices = audio.getAudioDevicesForAttributes(
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());
            int[] types = new int[devices.size()];
            for (int i = 0; i < types.length; i++) types[i] = devices.get(i).getType();
            return speakerAmong(types) ? null : devices.get(0);
        }
        for (AudioDeviceInfo device : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (PERSONAL.contains(device.getType())) return device;
        }
        return null;
    }

    /** Whether media plays from the phone's speaker, given the types of the outputs it plays on. */
    static boolean speakerAmong(int[] types) {
        if (types.length == 0) return true; // Android does not say: as without anything connected
        for (int type : types) {
            if (type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE) {
                return true;
            }
        }
        return false;
    }

    private static boolean silencedByDnd(NotificationManager notifications) {
        int filter = notifications.getCurrentInterruptionFilter();
        if (filter != NotificationManager.INTERRUPTION_FILTER_PRIORITY) return silencesMedia(filter, 0);
        // Android 15 and later: the policy of every Do Not Disturb mode that is on, together.
        NotificationManager.Policy policy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
                ? notifications.getConsolidatedNotificationPolicy()
                : notifications.getNotificationPolicy();
        return policy != null && silencesMedia(filter, policy.priorityCategories);
    }

    /**
     * Whether Do Not Disturb silences media: in total silence, and in priority only unless media is
     * among what it lets through. "Alarms only" lets media through.
     */
    static boolean silencesMedia(int filter, int priorityCategories) {
        if (filter == NotificationManager.INTERRUPTION_FILTER_NONE) return true;
        return filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
                && (priorityCategories & NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA) == 0;
    }

    private static String name(AudioDeviceInfo device) {
        CharSequence product = device.getProductName();
        String kind;
        switch (device.getType()) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:
            case AudioDeviceInfo.TYPE_BLE_BROADCAST:
                kind = "Bluetooth";
                break;
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                kind = "wired headphones";
                break;
            case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_USB_DEVICE:
                kind = "USB";
                break;
            default:
                kind = "output type " + device.getType();
        }
        return product == null || product.length() == 0 ? kind : product + " (" + kind + ")";
    }
}
