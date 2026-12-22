package local.hisense.dualsound;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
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

import java.util.List;

public final class PlaybackService extends Service {
    private static final String TAG = "DualSound";
    private static final String CHANNEL = "playback";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final int HDMI_ARC_MASK = 0x40000; // Hisense Android 11 media device bit
    private final Runnable restore = this::restoreSpeakers;
    private AudioManager audio;
    private PowerManager power;

    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
            if (includesArc(added)) {
                Log.i(TAG, "ARC connected");
                onRouteChange();
            }
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
            if (includesArc(removed)) {
                Log.i(TAG, "ARC disconnected");
                handler.removeCallbacks(restore);
            } else if (hasArcOutput(audio)) {
                onRouteChange();
            }
        }
    };

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                onRouteChange();
            } else {
                handler.removeCallbacks(restore);
            }
        }
    };

    // Starting a video can replace the audio patch and mute the speakers again.
    private final AudioManager.AudioPlaybackCallback playback = new AudioManager.AudioPlaybackCallback() {
        @Override
        public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> active) {
            if (!active.isEmpty()) {
                handler.removeCallbacks(afterPlayback);
                handler.postDelayed(afterPlayback, 800);
            }
        }
    };
    private final Runnable afterPlayback = this::restoreSpeakers;

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Automatic dual sound", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle("Dual Sound")
                .setContentText("Automatically enables TV speakers with HDMI ARC")
                .setOngoing(true)
                .build());
        audio = getSystemService(AudioManager.class);
        power = getSystemService(PowerManager.class);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            // Both actions are protected system broadcasts on Android 11 and 12.
            registerReceiver(screen, filter);
        }
        audio.registerAudioDeviceCallback(devices, handler);
        audio.registerAudioPlaybackCallback(playback, handler);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        onRouteChange();
        return START_STICKY;
    }

    private void onRouteChange() {
        // Hisense can rebuild the route several seconds after the ARC handshake.
        handler.removeCallbacks(restore);
        handler.post(restore);
        handler.postDelayed(restore, 1500);
        handler.postDelayed(restore, 5000);
    }

    private static boolean includesArc(AudioDeviceInfo[] outputs) {
        for (AudioDeviceInfo device : outputs) {
            if (device.getType() == AudioDeviceInfo.TYPE_HDMI_ARC) return true;
        }
        return false;
    }

    static boolean hasArcOutput(AudioManager audio) {
        return includesArc(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS));
    }

    private void restoreSpeakers() {
        try {
            if (!power.isInteractive() || !hasArcOutput(audio)
                    || audio.isStreamMute(AudioManager.STREAM_MUSIC)) return;

            int route = (int) AudioManager.class.getMethod("getDevicesForStream", int.class)
                    .invoke(audio, AudioManager.STREAM_MUSIC);
            if ((route & HDMI_ARC_MASK) == 0) return;

            AudioManager.class.getMethod("setParameters", String.class)
                    .invoke(audio, "speaker_mute=false");
            Log.i(TAG, "Requested speaker unmute with ARC active");
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.e(TAG, "Could not restore speakers", error);
        }
    }

    @Override
    public void onDestroy() {
        unregisterReceiver(screen);
        audio.unregisterAudioDeviceCallback(devices);
        audio.unregisterAudioPlaybackCallback(playback);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
