package local.hisense.dualsound;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.WindowManager;

/**
 * Displays DualSoundPanel as a floating right-side overlay using SYSTEM_ALERT_WINDOW,
 * so YouTube or other TV apps stay visible and keep playing behind it.
 */
final class OverlayController {
    private static final String TAG = "DualSound";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static WindowManager windowManager;
    private static DualSoundPanel currentPanel;

    private OverlayController() {}

    static boolean isShowing() {
        return currentPanel != null;
    }

    static boolean show(Context context) {
        Context app = context.getApplicationContext();
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> show(app));
            return true;
        }

        if (currentPanel != null) {
            currentPanel.refreshSelections();
            currentPanel.refreshStatus();
            return true;
        }

        try {
            Context themed = new ContextThemeWrapper(app, android.R.style.Theme_Material_NoActionBar);
            WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return false;

            DisplayMetrics dm = app.getResources().getDisplayMetrics();
            int width = Math.min(dp(dm, 390), Math.round(dm.widthPixels * 0.44f));
            int height = Math.min(dp(dm, 526), dm.heightPixels - dp(dm, 12));

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    width,
                    height,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT
            );
            params.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            params.x = dp(dm, 18);
            params.y = 0;
            params.setTitle("DualSoundOverlay");

            DualSoundPanel panel = new DualSoundPanel(
                    themed,
                    true,
                    OverlayController::hide,
                    null
            );

            wm.addView(panel.getView(), params);
            windowManager = wm;
            currentPanel = panel;
            panel.attach();
            Log.i(TAG, "Overlay panel opened");
            return true;
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not show overlay panel", error);
            hide();
            return false;
        }
    }

    static void hide() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(OverlayController::hide);
            return;
        }

        DualSoundPanel panel = currentPanel;
        WindowManager wm = windowManager;
        currentPanel = null;
        windowManager = null;

        if (panel != null) {
            panel.detach();
            if (wm != null) {
                try {
                    wm.removeViewImmediate(panel.getView());
                } catch (RuntimeException ignored) {
                }
            }
            Log.i(TAG, "Overlay panel closed");
        }
    }

    private static int dp(DisplayMetrics dm, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, dm));
    }
}
