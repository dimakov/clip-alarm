package app.clipalarm;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.media.AudioDeviceInfo;
import org.junit.Test;

public class MediaOutputTest {
    @Test
    public void mediaOnTheSpeakerIsHeard() {
        assertTrue(MediaOutput.speakerAmong(new int[] {AudioDeviceInfo.TYPE_BUILTIN_SPEAKER}));
        assertTrue(MediaOutput.speakerAmong(new int[] {AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE}));
        // Nothing said: as with nothing connected.
        assertTrue(MediaOutput.speakerAmong(new int[0]));
    }

    @Test
    public void mediaOnHeadphonesOrBluetoothIsNot() {
        assertFalse(MediaOutput.speakerAmong(new int[] {AudioDeviceInfo.TYPE_WIRED_HEADPHONES}));
        assertFalse(MediaOutput.speakerAmong(new int[] {AudioDeviceInfo.TYPE_BLUETOOTH_A2DP}));
        assertFalse(MediaOutput.speakerAmong(new int[] {AudioDeviceInfo.TYPE_BLE_HEADSET}));
    }

    @Test
    public void doNotDisturbSilencesMediaInTotalSilenceAndInPriorityWithoutMedia() {
        int media = NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA;
        int alarms = NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS;
        assertTrue(MediaOutput.silencesMedia(NotificationManager.INTERRUPTION_FILTER_NONE, 0));
        assertTrue(MediaOutput.silencesMedia(NotificationManager.INTERRUPTION_FILTER_PRIORITY, alarms));
        assertFalse(MediaOutput.silencesMedia(NotificationManager.INTERRUPTION_FILTER_PRIORITY, alarms | media));
        assertFalse(MediaOutput.silencesMedia(NotificationManager.INTERRUPTION_FILTER_ALARMS, 0));
        assertFalse(MediaOutput.silencesMedia(NotificationManager.INTERRUPTION_FILTER_ALL, 0));
        assertFalse(MediaOutput.silencesMedia(NotificationManager.INTERRUPTION_FILTER_UNKNOWN, 0));
    }
}
