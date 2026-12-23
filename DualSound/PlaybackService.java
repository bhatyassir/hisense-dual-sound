package local.hisense.dualsound;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.List;

public final class PlaybackService extends Service {
    static final String ACTION_APPLY_NOW = "local.hisense.dualsound.action.APPLY_NOW";
    static final String ACTION_SETTINGS_CHANGED = "local.hisense.dualsound.action.SETTINGS_CHANGED";

    private static final String TAG = "DualSound";
    private static final String CHANNEL = "playback";
    private static final int NOTIFICATION_ID = 1;
    private static final String ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";
    private static final String ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private static final String EXTRA_STREAM_VOLUME_MUTED = "android.media.EXTRA_STREAM_VOLUME_MUTED";
    private static final int TYPE_HDMI_EARC = 29; // AudioDeviceInfo.TYPE_HDMI_EARC (API 31+)
    private static final int HDMI_ARC_MASK = 0x40000; // Matches ARC (0x40000) and eARC (0x40001)

    private static final Method GET_DEVICES_FOR_STREAM;
    private static final Method SET_PARAMETERS;

    static {
        Method getDevices = null;
        Method setParams = null;
        try {
            getDevices = AudioManager.class.getMethod("getDevicesForStream", int.class);
        } catch (NoSuchMethodException error) {
            Log.e(TAG, "AudioManager.getDevicesForStream is unavailable", error);
        }
        try {
            setParams = AudioManager.class.getMethod("setParameters", String.class);
        } catch (NoSuchMethodException error) {
            Log.e(TAG, "AudioManager.setParameters is unavailable", error);
        }
        GET_DEVICES_FOR_STREAM = getDevices;
        SET_PARAMETERS = setParams;
    }

    interface StatusListener {
        void onStatusChanged();
    }

    private static volatile boolean running = false;
    private static volatile StatusListener statusListener = null;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable restore = this::applyConfiguredMode;
    private final Runnable afterPlayback = this::applyConfiguredMode;
    private final Runnable syncVolumeTask = this::syncSpeakerToArcIfEnabled;
    private int lastSyncedSpeakerVol = -1;

    private AudioManager audio;
    private PowerManager power;
    private boolean receiversRegistered = false;

    static boolean isRunning() {
        return running;
    }

    static void setStatusListener(StatusListener listener) {
        statusListener = listener;
    }

    private void notifyUi() {
        StatusListener listener = statusListener;
        if (listener != null) {
            handler.post(listener::onStatusChanged);
        }
    }

    private void recordStatus(String message) {
        Log.i(TAG, message);
        DualSoundPrefs.setLastStatus(this, message);
        notifyUi();
    }

    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
            boolean includeEarc = DualSoundPrefs.isIncludeEarcEnabled(PlaybackService.this);
            if (includesArc(added, includeEarc)) {
                recordStatus("HDMI ARC connected");
                onRouteChange();
            }
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
            boolean includeEarc = DualSoundPrefs.isIncludeEarcEnabled(PlaybackService.this);
            if (includesArc(removed, includeEarc)) {
                cancelPendingChecks();
                recordStatus("HDMI ARC disconnected");
            } else if (hasArcOutput(audio, includeEarc)) {
                onRouteChange();
            }
        }
    };

    private final BroadcastReceiver systemEvents = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(action)) {
                if (DualSoundPrefs.isReapplyOnWakeEnabled(context)) {
                    onRouteChange();
                } else {
                    notifyUi();
                }
            } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                cancelPendingChecks();
            } else if (ACTION_STREAM_MUTE_CHANGED.equals(action)) {
                int stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1);
                boolean muted = intent.getBooleanExtra(EXTRA_STREAM_VOLUME_MUTED, false);
                if (stream == AudioManager.STREAM_MUSIC) {
                    if (!muted && DualSoundPrefs.isReapplyOnUnmuteEnabled(context)) {
                        onRouteChange();
                    } else {
                        notifyUi();
                    }
                }
            } else if (ACTION_VOLUME_CHANGED.equals(action)) {
                int stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1);
                if (stream == AudioManager.STREAM_MUSIC) {
                    if (DualSoundPrefs.isAutoSyncVolumeEnabled(context)) {
                        handler.removeCallbacks(syncVolumeTask);
                        handler.postDelayed(syncVolumeTask, 80);
                    }
                    notifyUi();
                }
            }
        }
    };

    // Starting a video can replace the audio patch and reset speaker mute.
    private final AudioManager.AudioPlaybackCallback playback = new AudioManager.AudioPlaybackCallback() {
        @Override
        public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> active) {
            if (!active.isEmpty() && DualSoundPrefs.isReapplyOnPlaybackEnabled(PlaybackService.this)) {
                handler.removeCallbacks(afterPlayback);
                handler.postDelayed(afterPlayback, 800);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        audio = getSystemService(AudioManager.class);
        power = getSystemService(PowerManager.class);

        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Automatic dual sound", NotificationManager.IMPORTANCE_LOW));
        startForeground(NOTIFICATION_ID, buildNotification(DualSoundPrefs.getMode(this)));

        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(ACTION_STREAM_MUTE_CHANGED);
        filter.addAction(ACTION_VOLUME_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(systemEvents, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            // Protected system broadcasts on Android 11 and 12.
            registerReceiver(systemEvents, filter);
        }
        audio.registerAudioDeviceCallback(devices, handler);
        audio.registerAudioPlaybackCallback(playback, handler);
        receiversRegistered = true;
        running = true;
        notifyUi();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String mode = DualSoundPrefs.getMode(this);
        updateNotification(mode);

        if (DualSoundPrefs.MODE_PAUSED.equals(mode)) {
            cancelPendingChecks();
            recordStatus("Paused — no automatic override");
            stopSelf();
            return START_NOT_STICKY;
        }

        String action = intent != null ? intent.getAction() : null;
        if (ACTION_APPLY_NOW.equals(action)) {
            cancelPendingChecks();
            applyConfiguredMode();
            handler.postDelayed(restore, 1500);
        } else {
            onRouteChange();
        }
        return START_STICKY;
    }

    private Notification buildNotification(String mode) {
        Intent openIntent = new Intent(this, DualSoundActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String subtitle = DualSoundPrefs.MODE_SOUNDBAR.equals(mode)
                ? "Soundbar Only • TV speakers muted with HDMI ARC"
                : "Dual Sound • TV speakers + HDMI ARC active";

        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle("Dual Sound")
                .setContentText(subtitle)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String mode) {
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.notify(NOTIFICATION_ID, buildNotification(mode));
    }

    private void cancelPendingChecks() {
        handler.removeCallbacks(restore);
        handler.removeCallbacks(afterPlayback);
        handler.removeCallbacks(syncVolumeTask);
    }

    private void syncSpeakerToArcIfEnabled() {
        syncSpeakerToArcIfEnabled(false);
    }

    private void syncSpeakerToArcIfEnabled(boolean force) {
        if (!DualSoundPrefs.isAutoSyncVolumeEnabled(this)
                || !DualSoundPrefs.MODE_DUAL.equals(DualSoundPrefs.getMode(this))) {
            return;
        }
        if (!power.isInteractive()) return;
        boolean includeEarc = DualSoundPrefs.isIncludeEarcEnabled(this);
        if (!hasArcOutput(audio, includeEarc) || !isArcSelectedForMusic(audio)) {
            return;
        }
        int arcVol = VolumeControl.getArcVolume(this, audio);
        if (arcVol < 0) return;
        int targetTvVol = VolumeControl.computeSyncedSpeakerVolume(this, audio, arcVol);
        if (!force && targetTvVol == lastSyncedSpeakerVol
                && targetTvVol == DualSoundPrefs.getLastHwSpeakerVolume(this)) {
            return;
        }
        VolumeControl.SetResult result = VolumeControl.setSpeakerVolume(this, audio, targetTvVol);
        if (result.success) {
            lastSyncedSpeakerVol = result.actualVolume;
            int offset = DualSoundPrefs.getSpeakerOffset(this);
            String offsetText = offset == 0 ? "" : (" (offset " + (offset > 0 ? "+" : "") + offset + ")");
            recordStatus("Synced TV vol to " + result.actualVolume + offsetText);
        }
    }

    private void onRouteChange() {
        // Hisense can rebuild the route several seconds after the ARC handshake.
        cancelPendingChecks();
        handler.post(restore);
        handler.postDelayed(restore, 1500);
        handler.postDelayed(restore, 5000);
    }

    static boolean includesArc(AudioDeviceInfo[] outputs, boolean includeEarc) {
        if (outputs == null) return false;
        for (AudioDeviceInfo device : outputs) {
            int type = device.getType();
            if (type == AudioDeviceInfo.TYPE_HDMI_ARC) return true;
            if (includeEarc && Build.VERSION.SDK_INT >= 31 && type == TYPE_HDMI_EARC) return true;
        }
        return false;
    }

    static boolean hasArcOutput(AudioManager audio, boolean includeEarc) {
        if (audio == null) return false;
        return includesArc(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS), includeEarc);
    }

    static boolean isArcSelectedForMusic(AudioManager audio) {
        if (audio == null || GET_DEVICES_FOR_STREAM == null) return false;
        try {
            Object result = GET_DEVICES_FOR_STREAM.invoke(audio, AudioManager.STREAM_MUSIC);
            return result instanceof Integer && ((((Integer) result) & HDMI_ARC_MASK) != 0);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.e(TAG, "Could not inspect STREAM_MUSIC output route", error);
            return false;
        }
    }

    static boolean canControlSpeakerMute() {
        return GET_DEVICES_FOR_STREAM != null && SET_PARAMETERS != null;
    }

    private void applyConfiguredMode() {
        String mode = DualSoundPrefs.getMode(this);
        if (DualSoundPrefs.MODE_PAUSED.equals(mode)) {
            cancelPendingChecks();
            recordStatus("Paused — no automatic override");
            stopSelf();
            return;
        }

        if (!canControlSpeakerMute()) {
            recordStatus("Unavailable: TV blocked audio control methods");
            return;
        }

        boolean includeEarc = DualSoundPrefs.isIncludeEarcEnabled(this);
        if (!power.isInteractive()) {
            recordStatus("Skipped: TV screen is off");
            return;
        }
        if (!hasArcOutput(audio, includeEarc)) {
            recordStatus("Waiting: HDMI ARC is not connected");
            return;
        }
        if (!isArcSelectedForMusic(audio)) {
            recordStatus("Waiting: HDMI ARC is not the selected output");
            return;
        }

        boolean muteTvSpeaker = DualSoundPrefs.MODE_SOUNDBAR.equals(mode);
        if (!muteTvSpeaker && audio.isStreamMute(AudioManager.STREAM_MUSIC)) {
            recordStatus("Skipped: TV media audio is muted");
            return;
        }

        try {
            String param = muteTvSpeaker ? "speaker_mute=true" : "speaker_mute=false";
            SET_PARAMETERS.invoke(audio, param);
            recordStatus(muteTvSpeaker
                    ? "TV speakers muted (Soundbar Only)"
                    : "TV speakers unmuted (TV + Soundbar)");
            if (!muteTvSpeaker && DualSoundPrefs.isAutoSyncVolumeEnabled(this)) {
                syncSpeakerToArcIfEnabled(true);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.e(TAG, "Could not apply speaker mute setting", error);
            recordStatus("Failed to change TV speaker state");
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        cancelPendingChecks();
        handler.removeCallbacksAndMessages(null);
        if (receiversRegistered) {
            try {
                unregisterReceiver(systemEvents);
            } catch (IllegalArgumentException ignored) {
            }
            audio.unregisterAudioDeviceCallback(devices);
            audio.unregisterAudioPlaybackCallback(playback);
            receiversRegistered = false;
        }
        notifyUi();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
