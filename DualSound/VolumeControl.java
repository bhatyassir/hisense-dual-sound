package local.hisense.dualsound;

import android.content.ContentResolver;
import android.content.Context;
import android.media.AudioManager;
import android.provider.Settings;
import android.util.Log;

/**
 * Reads and controls both the TV built-in speakers and HDMI ARC soundbar volumes.
 *
 * On Hisense Android TV 11 (MediaTek audio HAL), AudioManager.setParameters("spk_volume=N")
 * updates the TV built-in speaker hardware volume index even while HDMI ARC is active.
 */
final class VolumeControl {
    static final int DEVICE_OUT_SPEAKER = 0x2;
    static final int DEVICE_OUT_HDMI_ARC = 0x40000;

    private static final String TAG = "DualSound";
    private static final String KEY_SPEAKER = "volume_music_speaker";
    // Note: Hisense Android 11 TV firmware spells "hdmi" as "hmdi" in Settings.System.
    private static final String KEY_ARC_HISENSE = "volume_music_hmdi_arc";
    private static final String KEY_ARC_STANDARD = "volume_music_hdmi_arc";

    private VolumeControl() {}

    static int getMaxMusicVolume(AudioManager audio) {
        return audio != null ? audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) : 100;
    }

    private static int readSystemInt(ContentResolver resolver, String key) {
        try {
            int value = Settings.System.getInt(resolver, key);
            return value >= 0 ? value : -1;
        } catch (Settings.SettingNotFoundException | RuntimeException ignored) {
            return -1;
        }
    }

    static int getSpeakerVolume(Context context, AudioManager audio) {
        if (audio != null && !PlaybackService.isArcSelectedForMusic(audio)) {
            return audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        }
        int lastHw = DualSoundPrefs.getLastHwSpeakerVolume(context);
        if (lastHw >= 0) return lastHw;
        return readSystemInt(context.getContentResolver(), KEY_SPEAKER);
    }

    static int getArcVolume(Context context, AudioManager audio) {
        if (audio != null && PlaybackService.isArcSelectedForMusic(audio)) {
            return audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        }
        ContentResolver resolver = context.getContentResolver();
        int saved = readSystemInt(resolver, KEY_ARC_HISENSE);
        if (saved >= 0) return saved;
        return readSystemInt(resolver, KEY_ARC_STANDARD);
    }

    static final class SetResult {
        final boolean success;
        final int actualVolume;
        final String message;

        SetResult(boolean success, int actualVolume, String message) {
            this.success = success;
            this.actualVolume = actualVolume;
            this.message = message;
        }
    }

    /**
     * Sets the TV built-in speaker hardware volume index.
     * Uses AudioManager.setStreamVolume when TV Speaker is active,
     * and AudioManager.setParameters("spk_volume=N") while HDMI ARC is active.
     */
    static SetResult setSpeakerVolume(Context context, AudioManager audio, int targetVolume) {
        if (audio == null) return new SetResult(false, -1, "Audio service unavailable");
        int max = getMaxMusicVolume(audio);
        int clamped = Math.max(0, Math.min(max, targetVolume));
        boolean arcSelected = PlaybackService.isArcSelectedForMusic(audio);

        if (!arcSelected) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0);
                int now = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                DualSoundPrefs.setLastHwSpeakerVolume(context, now);
                Log.i(TAG, "TV speaker volume set to " + now + "/" + max + " (active)");
                return new SetResult(true, now, "TV speaker set to " + now + "/" + max);
            } catch (RuntimeException error) {
                Log.e(TAG, "Could not set active TV speaker volume", error);
                return new SetResult(false, getSpeakerVolume(context, audio),
                        "Could not change TV speaker volume");
            }
        }

        try {
            audio.setParameters("spk_volume=" + clamped);
            DualSoundPrefs.setLastHwSpeakerVolume(context, clamped);
            Log.i(TAG, "Requested spk_volume=" + clamped);
            return new SetResult(true, clamped, "TV speaker set to " + clamped + "/" + max);
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not apply spk_volume=" + clamped, error);
            return new SetResult(false, getSpeakerVolume(context, audio),
                    "Could not change TV speaker volume");
        }
    }

    /**
     * Adjusts HDMI ARC soundbar volume when ARC is selected.
     */
    static SetResult setArcVolume(Context context, AudioManager audio, int targetVolume) {
        if (audio == null) return new SetResult(false, -1, "Audio service unavailable");
        if (!PlaybackService.isArcSelectedForMusic(audio)) {
            return new SetResult(false, getArcVolume(context, audio),
                    "Tap Sound → ARC to change soundbar volume.");
        }
        int max = getMaxMusicVolume(audio);
        int clamped = Math.max(0, Math.min(max, targetVolume));
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0);
            int now = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            Log.i(TAG, "Soundbar (ARC) volume set to " + now + "/" + max);
            return new SetResult(true, now, "Soundbar (ARC) set to " + now + "/" + max);
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not set ARC volume", error);
            return new SetResult(false, getArcVolume(context, audio),
                    "Could not change soundbar volume");
        }
    }

    /**
     * Computes target TV speaker volume for a given ARC volume + saved balance offset.
     */
    static int computeSyncedSpeakerVolume(Context context, AudioManager audio, int arcVolume) {
        int max = getMaxMusicVolume(audio);
        int offset = DualSoundPrefs.getSpeakerOffset(context);
        return Math.max(0, Math.min(max, arcVolume + offset));
    }
}
