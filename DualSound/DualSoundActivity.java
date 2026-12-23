package local.hisense.dualsound;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.Toast;

/**
 * Entry point when opening Dual Sound from the TV menu or notification.
 * When "Display over other apps" is allowed, it opens the floating side overlay
 * and closes immediately so YouTube or other apps keep playing behind it.
 * Otherwise, it renders the same compact side panel inside a translucent Activity.
 */
public final class DualSoundActivity extends Activity {
    private DualSoundPanel fallbackPanel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Settings.canDrawOverlays(this)) {
            if (OverlayController.isShowing()) {
                OverlayController.hide();
                finish();
                overridePendingTransition(0, 0);
                return;
            }
            if (OverlayController.show(getApplicationContext())) {
                finish();
                overridePendingTransition(0, 0);
                return;
            }
            // If WindowManager rejected the overlay, fall through to the translucent Activity panel.
        }

        // Fallback: same sleek right-side panel inside a translucent window.
        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setBackgroundColor(Color.parseColor("#33000000"));
        wrapper.setOnClickListener(v -> finish());

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int width = Math.min(dp(dm, 390), Math.round(dm.widthPixels * 0.44f));
        int height = Math.min(dp(dm, 526), dm.heightPixels - dp(dm, 12));

        fallbackPanel = new DualSoundPanel(
                this,
                false,
                this::finish,
                this::requestOverlayPermission
        );

        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(width, height);
        panelParams.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        panelParams.rightMargin = dp(dm, 18);
        wrapper.addView(fallbackPanel.getView(), panelParams);
        setContentView(wrapper);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (fallbackPanel != null) {
            // If the user just returned from granting overlay permission, switch to true overlay mode!
            if (Settings.canDrawOverlays(this)) {
                fallbackPanel.detach();
                fallbackPanel = null;
                if (OverlayController.show(getApplicationContext())) {
                    finish();
                    overridePendingTransition(0, 0);
                    return;
                }
            }
            fallbackPanel.attach();
        }
    }

    @Override
    protected void onPause() {
        if (fallbackPanel != null) {
            fallbackPanel.detach();
        }
        super.onPause();
    }

    private void requestOverlayPermission() {
        try {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivity(intent);
        } catch (RuntimeException error) {
            Toast.makeText(
                    getApplicationContext(),
                    "Allow 'Display over other apps' for Dual Sound in TV Settings.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private int dp(DisplayMetrics dm, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, dm));
    }
}
