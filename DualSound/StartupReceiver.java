package local.hisense.dualsound;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public final class StartupReceiver extends BroadcastReceiver {
    private static final String TAG = "DualSound";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }

        if (!DualSoundPrefs.shouldAutoStartOnBoot(context)) {
            Log.i(TAG, "Skipping startup after " + action + " (auto-start disabled or paused)");
            DualSoundPrefs.setLastStatus(context, "Skipped auto-start after reboot/update");
            return;
        }

        try {
            Log.i(TAG, "Starting after " + action);
            context.startForegroundService(new Intent(context, PlaybackService.class));
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not start service after " + action, error);
            DualSoundPrefs.setLastStatus(context, "Auto-start blocked by TV system");
        }
    }
}
