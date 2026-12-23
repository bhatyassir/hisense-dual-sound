package local.hisense.dualsound;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

/**
 * Minimal AccessibilityService that only filters the single TV remote button
 * chosen by the user to toggle the Dual Sound overlay over any running app.
 * It does not read screen content or observe app events.
 */
public final class RemoteKeyService extends AccessibilityService {
    private static final String TAG = "DualSound";

    interface LearnListener {
        void onKeyLearned(int keyCode, String label);
    }

    private static volatile boolean connected = false;
    private static volatile LearnListener learnListener = null;

    static boolean isConnected() {
        return connected;
    }

    static boolean isEnabledInSettings(Context context) {
        String enabled = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        );
        if (TextUtils.isEmpty(enabled)) return false;
        String target = new ComponentName(context, RemoteKeyService.class).flattenToString();
        String shortTarget = new ComponentName(context, RemoteKeyService.class).flattenToShortString();
        return enabled.contains(target) || enabled.contains(shortTarget);
    }

    static void startLearning(LearnListener listener) {
        learnListener = listener;
    }

    static void stopLearning() {
        learnListener = null;
    }

    static boolean isLearning() {
        return learnListener != null;
    }

    static boolean isReservedKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_HOME:
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
            case KeyEvent.KEYCODE_POWER:
                return true;
            default:
                return false;
        }
    }

    static String formatKeyLabel(int keyCode) {
        if (keyCode <= 0) return "None";
        String raw = KeyEvent.keyCodeToString(keyCode);
        if (raw.startsWith("KEYCODE_")) {
            raw = raw.substring("KEYCODE_".length());
        }
        return raw.replace('_', ' ');
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = true;
        Log.i(TAG, "RemoteKeyService connected");
    }

    @Override
    public boolean onUnbind(Intent intent) {
        connected = false;
        learnListener = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Intentionally unused: this service only watches the user's shortcut button.
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt.
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event == null) return false;
        int keyCode = event.getKeyCode();
        int action = event.getAction();

        LearnListener listener = learnListener;
        if (listener != null) {
            if (isReservedKey(keyCode)) {
                return false;
            }
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                learnListener = null;
                DualSoundPrefs.setShortcutKeyCode(this, keyCode);
                String label = formatKeyLabel(keyCode);
                Log.i(TAG, "Learned remote shortcut key: " + keyCode + " (" + label + ")");
                listener.onKeyLearned(keyCode, label);
                return true;
            }
            return action == KeyEvent.ACTION_UP;
        }

        int savedKey = DualSoundPrefs.getShortcutKeyCode(this);
        if (savedKey > 0 && keyCode == savedKey) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                toggleOverlay();
            }
            // Consume both DOWN and UP so the TV doesn't also launch the button's old action.
            return true;
        }

        return false;
    }

    private void toggleOverlay() {
        try {
            if (Settings.canDrawOverlays(this)) {
                if (OverlayController.isShowing()) {
                    OverlayController.hide();
                } else {
                    OverlayController.show(getApplicationContext());
                }
            } else {
                Intent open = new Intent(this, DualSoundActivity.class);
                open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(open);
            }
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not toggle overlay from remote button", error);
            Toast.makeText(getApplicationContext(), "Could not open Dual Sound overlay.", Toast.LENGTH_SHORT).show();
        }
    }
}
