package local.hisense.dualsound;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class DualSoundPrefs {
    static final String PREFS_NAME = "dualsound_prefs";

    static final String KEY_MODE = "mode";
    static final String KEY_AUTO_START = "auto_start";
    static final String KEY_REAPPLY_PLAYBACK = "reapply_on_playback";
    static final String KEY_REAPPLY_WAKE = "reapply_on_wake";
    static final String KEY_REAPPLY_UNMUTE = "reapply_on_unmute";
    static final String KEY_INCLUDE_EARC = "include_earc";
    static final String KEY_SHORTCUT_KEYCODE = "shortcut_keycode";
    static final String KEY_AUTO_SYNC_VOLUME = "auto_sync_volume";
    static final String KEY_SPEAKER_OFFSET = "speaker_volume_offset";
    static final String KEY_LAST_HW_SPEAKER_VOL = "last_hw_speaker_vol";
    static final String KEY_LAST_STATUS = "last_status";

    static final String MODE_DUAL = "dual";
    static final String MODE_SOUNDBAR = "soundbar";
    static final String MODE_PAUSED = "paused";

    private DualSoundPrefs() {}

    static SharedPreferences get(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    static String getMode(Context context) {
        String mode = get(context).getString(KEY_MODE, MODE_DUAL);
        if (MODE_SOUNDBAR.equals(mode) || MODE_PAUSED.equals(mode)) {
            return mode;
        }
        return MODE_DUAL;
    }

    static void setMode(Context context, String mode) {
        String safeMode = MODE_SOUNDBAR.equals(mode) || MODE_PAUSED.equals(mode) ? mode : MODE_DUAL;
        get(context).edit().putString(KEY_MODE, safeMode).apply();
    }

    static boolean isAutoStartEnabled(Context context) {
        return get(context).getBoolean(KEY_AUTO_START, true);
    }

    static void setAutoStartEnabled(Context context, boolean enabled) {
        get(context).edit().putBoolean(KEY_AUTO_START, enabled).apply();
    }

    static boolean isReapplyOnPlaybackEnabled(Context context) {
        return get(context).getBoolean(KEY_REAPPLY_PLAYBACK, true);
    }

    static void setReapplyOnPlaybackEnabled(Context context, boolean enabled) {
        get(context).edit().putBoolean(KEY_REAPPLY_PLAYBACK, enabled).apply();
    }

    static boolean isReapplyOnWakeEnabled(Context context) {
        return get(context).getBoolean(KEY_REAPPLY_WAKE, true);
    }

    static void setReapplyOnWakeEnabled(Context context, boolean enabled) {
        get(context).edit().putBoolean(KEY_REAPPLY_WAKE, enabled).apply();
    }

    static boolean isReapplyOnUnmuteEnabled(Context context) {
        return get(context).getBoolean(KEY_REAPPLY_UNMUTE, true);
    }

    static void setReapplyOnUnmuteEnabled(Context context, boolean enabled) {
        get(context).edit().putBoolean(KEY_REAPPLY_UNMUTE, enabled).apply();
    }

    static boolean isIncludeEarcEnabled(Context context) {
        return get(context).getBoolean(KEY_INCLUDE_EARC, true);
    }

    static void setIncludeEarcEnabled(Context context, boolean enabled) {
        get(context).edit().putBoolean(KEY_INCLUDE_EARC, enabled).apply();
    }

    static int getShortcutKeyCode(Context context) {
        return get(context).getInt(KEY_SHORTCUT_KEYCODE, -1);
    }

    static void setShortcutKeyCode(Context context, int keyCode) {
        get(context).edit().putInt(KEY_SHORTCUT_KEYCODE, keyCode).apply();
    }

    static boolean isAutoSyncVolumeEnabled(Context context) {
        return get(context).getBoolean(KEY_AUTO_SYNC_VOLUME, true);
    }

    static void setAutoSyncVolumeEnabled(Context context, boolean enabled) {
        get(context).edit().putBoolean(KEY_AUTO_SYNC_VOLUME, enabled).apply();
    }

    static int getSpeakerOffset(Context context) {
        return get(context).getInt(KEY_SPEAKER_OFFSET, 0);
    }

    static void setSpeakerOffset(Context context, int offset) {
        get(context).edit().putInt(KEY_SPEAKER_OFFSET, Math.max(-100, Math.min(100, offset))).apply();
    }

    static int getLastHwSpeakerVolume(Context context) {
        return get(context).getInt(KEY_LAST_HW_SPEAKER_VOL, -1);
    }

    static void setLastHwSpeakerVolume(Context context, int volume) {
        get(context).edit().putInt(KEY_LAST_HW_SPEAKER_VOL, volume).apply();
    }

    static boolean shouldServiceRun(Context context) {
        return !MODE_PAUSED.equals(getMode(context));
    }

    static boolean shouldAutoStartOnBoot(Context context) {
        return isAutoStartEnabled(context) && shouldServiceRun(context);
    }

    static String getModeLabel(String mode) {
        if (MODE_SOUNDBAR.equals(mode)) return "Soundbar Only (ARC)";
        if (MODE_PAUSED.equals(mode)) return "Paused";
        return "Dual Sound (TV + Soundbar)";
    }

    static String getLastStatus(Context context) {
        return get(context).getString(KEY_LAST_STATUS, "Waiting for first run");
    }

    static void setLastStatus(Context context, String message) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        get(context).edit().putString(KEY_LAST_STATUS, time + "  •  " + message).apply();
    }
}
