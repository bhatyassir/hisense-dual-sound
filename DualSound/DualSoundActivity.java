package local.hisense.dualsound;

import android.app.Activity;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

public final class DualSoundActivity extends Activity {
    private static final String TAG = "DualSound";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String message;
        try {
            AudioManager audio = getSystemService(AudioManager.class);
            startForegroundService(new Intent(this, PlaybackService.class));
            message = PlaybackService.hasArcOutput(audio)
                    ? "Dual Sound • TV speakers + HDMI ARC"
                    : "Dual Sound will turn on when HDMI ARC connects.";
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not request the A6H speaker unmute", error);
            message = "Dual Sound could not turn on the TV speakers.";
        }
        Log.i(TAG, message);
        Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show();
        finish();
    }

}
