package local.hisense.dualsound;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Shared compact right-side control panel used by both the floating overlay
 * (WindowManager) and the translucent fallback Activity.
 */
final class DualSoundPanel {
    private static final String TAG = "DualSound";
    private static final int VOLUME_STEP = 2;

    private static final int COLOR_PANEL_BG = Color.parseColor("#EA0E151E");
    private static final int COLOR_CARD = Color.parseColor("#CC18222F");
    private static final int COLOR_CARD_SELECTED = Color.parseColor("#DD143142");
    private static final int COLOR_CARD_FOCUSED = Color.parseColor("#EE223447");
    private static final int COLOR_BORDER = Color.parseColor("#334458");
    private static final int COLOR_PANEL_BORDER = Color.parseColor("#475F7A");
    private static final int COLOR_ACCENT = Color.parseColor("#38BDF8");
    private static final int COLOR_GREEN = Color.parseColor("#34D399");
    private static final int COLOR_AMBER = Color.parseColor("#FBBF24");
    private static final int COLOR_TEXT = Color.parseColor("#F1F5F9");
    private static final int COLOR_MUTED = Color.parseColor("#9FB0C4");
    private static final int COLOR_PILL_OFF = Color.parseColor("#324256");
    private static final int COLOR_BTN_PRIMARY = Color.parseColor("#0284C7");
    private static final int COLOR_BTN_SECONDARY = Color.parseColor("#263547");

    private final Context context;
    private final AudioManager audio;
    private final Runnable onClose;
    private final Runnable onRequestOverlayPermission;
    private final boolean overlayActive;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable delayedRefresh = this::refreshStatus;
    private final PlaybackService.StatusListener statusListener = this::refreshStatus;

    private final FrameLayout rootView;
    private TextView statusTopText;
    private TextView statusLastText;

    private TextView tvVolumeLabelText;
    private TextView tvVolumeValueText;
    private TextView arcVolumeLabelText;
    private TextView arcVolumeValueText;
    private TextView syncBadgeText;
    private TextView autoSyncBtn;

    private ModeCard dualCard;
    private ModeCard soundbarCard;
    private ModeCard pausedCard;

    private ToggleChip autoStartChip;
    private ToggleChip playbackChip;
    private ToggleChip wakeChip;
    private ToggleChip unmuteChip;
    private ToggleChip earcChip;

    private TextView shortcutLabelText;
    private TextView shortcutSetBtn;
    private TextView shortcutClearBtn;
    private boolean learningHere = false;

    private final RemoteKeyService.LearnListener learnListener = (keyCode, label) -> handler.post(() -> {
        learningHere = false;
        refreshShortcutUi();
        showToast("Remote shortcut saved: " + label);
    });

    DualSoundPanel(
            Context context,
            boolean overlayActive,
            Runnable onClose,
            Runnable onRequestOverlayPermission
    ) {
        this.context = context;
        this.audio = context.getSystemService(AudioManager.class);
        this.overlayActive = overlayActive;
        this.onClose = onClose;
        this.onRequestOverlayPermission = onRequestOverlayPermission;

        this.rootView = new FrameLayout(context) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                if (learningHere) {
                    int code = event.getKeyCode();
                    if (code == KeyEvent.KEYCODE_BACK) {
                        if (event.getAction() == KeyEvent.ACTION_UP) {
                            cancelLearning();
                            showToast("Shortcut setup canceled");
                        }
                        return true;
                    }
                    if (!RemoteKeyService.isReservedKey(code)) {
                        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                            RemoteKeyService.stopLearning();
                            learningHere = false;
                            DualSoundPrefs.setShortcutKeyCode(context, code);
                            String label = RemoteKeyService.formatKeyLabel(code);
                            refreshShortcutUi();
                            showToast("Remote shortcut saved: " + label);
                        }
                        return true;
                    }
                }
                if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                        && event.getAction() == KeyEvent.ACTION_UP) {
                    if (DualSoundPanel.this.onClose != null) {
                        DualSoundPanel.this.onClose.run();
                    }
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };

        buildUi();
        refreshSelections();
        refreshStatus();
    }

    View getView() {
        return rootView;
    }

    void attach() {
        PlaybackService.setStatusListener(statusListener);
        if (DualSoundPrefs.shouldServiceRun(context) && !PlaybackService.isRunning()) {
            startOrUpdateService(PlaybackService.ACTION_SETTINGS_CHANGED, false);
        }
        refreshSelections();
        refreshStatus();
        focusCurrentModeCard();
    }

    void detach() {
        cancelLearning();
        PlaybackService.setStatusListener(null);
        handler.removeCallbacks(delayedRefresh);
    }

    private void buildUi() {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(9), dp(14), dp(9));
        panel.setBackground(roundRect(COLOR_PANEL_BG, dp(16), dp(1), COLOR_PANEL_BORDER));
        panel.setElevation(dp(10));

        // Header
        panel.addView(buildHeader());

        // Scrollable middle content (sized to fit 1080p TVs without scrolling)
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollParams.topMargin = dp(4);
        panel.addView(scroll, scrollParams);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Compact live status card
        content.addView(buildStatusCard());

        // Separate volume & sync section (sync badge on header line)
        content.addView(volumeSectionHeader());
        content.addView(buildVolumeCard());

        // Sound mode section
        content.addView(sectionLabel("SOUND MODE", 5));
        dualCard = createModeCard(
                DualSoundPrefs.MODE_DUAL,
                "Both (TV + Soundbar)",
                "Unmute TV speakers while ARC plays."
        );
        soundbarCard = createModeCard(
                DualSoundPrefs.MODE_SOUNDBAR,
                "Soundbar Only (ARC)",
                "Mute TV speakers while ARC plays."
        );
        pausedCard = createModeCard(
                DualSoundPrefs.MODE_PAUSED,
                "Paused",
                "Stop service and let TV manage sound."
        );
        content.addView(dualCard.container, topMargin(0));
        content.addView(soundbarCard.container, topMargin(4));
        content.addView(pausedCard.container, topMargin(4));

        // Compact 2-column automatic rules grid
        content.addView(sectionLabel("AUTOMATIC RULES", 5));

        autoStartChip = createToggleChip("Boot start", () -> {
            boolean next = !DualSoundPrefs.isAutoStartEnabled(context);
            DualSoundPrefs.setAutoStartEnabled(context, next);
            refreshSelections();
            showToast(next ? "Auto-start ON" : "Auto-start OFF");
        });
        playbackChip = createToggleChip("Playback", () -> {
            DualSoundPrefs.setReapplyOnPlaybackEnabled(
                    context, !DualSoundPrefs.isReapplyOnPlaybackEnabled(context));
            refreshSelections();
        });
        wakeChip = createToggleChip("Screen wake", () -> {
            DualSoundPrefs.setReapplyOnWakeEnabled(
                    context, !DualSoundPrefs.isReapplyOnWakeEnabled(context));
            refreshSelections();
        });
        unmuteChip = createToggleChip("Unmute", () -> {
            DualSoundPrefs.setReapplyOnUnmuteEnabled(
                    context, !DualSoundPrefs.isReapplyOnUnmuteEnabled(context));
            refreshSelections();
        });
        earcChip = createToggleChip("HDMI eARC", () -> {
            DualSoundPrefs.setIncludeEarcEnabled(
                    context, !DualSoundPrefs.isIncludeEarcEnabled(context));
            refreshSelections();
            refreshStatus();
        });
        TextView refreshChip = createButton("Refresh status", COLOR_BTN_SECONDARY, Color.WHITE, () -> {
            refreshStatus();
            showToast("Status refreshed");
        });
        refreshChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        refreshChip.setPadding(dp(8), dp(5), dp(8), dp(5));

        content.addView(twoColRow(autoStartChip.container, playbackChip.container), topMargin(0));
        content.addView(twoColRow(wakeChip.container, unmuteChip.container), topMargin(3));
        content.addView(twoColRow(earcChip.container, refreshChip), topMargin(3));

        // Remote shortcut row (single compact row)
        content.addView(buildShortcutRow(), topMargin(4));

        // Optional overlay permission prompt when running in fallback Activity mode
        if (!overlayActive && onRequestOverlayPermission != null) {
            TextView allowOverlayBtn = createButton(
                    "Enable overlay over video",
                    COLOR_CARD_SELECTED,
                    COLOR_ACCENT,
                    onRequestOverlayPermission
            );
            allowOverlayBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            LinearLayout.LayoutParams allowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(30));
            allowParams.topMargin = dp(6);
            content.addView(allowOverlayBtn, allowParams);
        }

        // Fixed bottom action buttons
        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(5);
        panel.addView(actions, actionsParams);

        TextView applyBtn = createButton("Apply now", COLOR_BTN_PRIMARY, Color.WHITE, this::onApplyNowClicked);
        LinearLayout.LayoutParams applyParams = new LinearLayout.LayoutParams(0, dp(32), 1.15f);
        applyParams.rightMargin = dp(8);
        actions.addView(applyBtn, applyParams);

        TextView closeBtn = createButton("Close", COLOR_BTN_SECONDARY, Color.WHITE, () -> {
            if (onClose != null) onClose.run();
        });
        actions.addView(closeBtn, new LinearLayout.LayoutParams(0, dp(32), 0.85f));

        rootView.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.icon);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(28), dp(28));
        iconParams.rightMargin = dp(9);
        header.addView(icon, iconParams);

        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(context);
        title.setText("Dual Sound");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText(overlayActive ? "Overlay  •  Press Back to close" : "Side Panel  •  Press Back to close");
        subtitle.setTextColor(COLOR_MUTED);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        titles.addView(subtitle);

        TextView version = new TextView(context);
        version.setText("v" + getVersionName());
        version.setTextColor(COLOR_ACCENT);
        version.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        version.setTypeface(Typeface.DEFAULT_BOLD);
        version.setPadding(dp(8), dp(2), dp(8), dp(2));
        version.setBackground(roundRect(COLOR_CARD_SELECTED, dp(10), dp(1), COLOR_ACCENT));
        header.addView(version);

        return header;
    }

    private View buildStatusCard() {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(11), dp(5), dp(11), dp(5));
        card.setBackground(roundRect(COLOR_CARD, dp(10), dp(1), COLOR_BORDER));

        statusTopText = new TextView(context);
        statusTopText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        statusTopText.setTypeface(Typeface.DEFAULT_BOLD);

        statusLastText = new TextView(context);
        statusLastText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        statusLastText.setTextColor(COLOR_MUTED);

        card.addView(statusTopText);
        card.addView(statusLastText, topMargin(2));
        return card;
    }

    private View volumeSectionHeader() {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), dp(5), dp(2), dp(2));

        TextView label = new TextView(context);
        label.setText("VOLUME & SYNC");
        label.setTextColor(COLOR_ACCENT);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setLetterSpacing(0.08f);
        header.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        syncBadgeText = new TextView(context);
        syncBadgeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        syncBadgeText.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(syncBadgeText);

        return header;
    }

    private View buildVolumeCard() {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(11), dp(5), dp(11), dp(5));
        card.setBackground(roundRect(COLOR_CARD, dp(10), dp(1), COLOR_BORDER));

        // TV Speaker volume row
        tvVolumeLabelText = new TextView(context);
        tvVolumeValueText = new TextView(context);
        LinearLayout tvRow = createVolumeRow(
                tvVolumeLabelText,
                tvVolumeValueText,
                () -> adjustDeviceVolume(VolumeControl.DEVICE_OUT_SPEAKER, -VOLUME_STEP),
                () -> adjustDeviceVolume(VolumeControl.DEVICE_OUT_SPEAKER, VOLUME_STEP)
        );
        card.addView(tvRow);

        // HDMI ARC Soundbar volume row
        arcVolumeLabelText = new TextView(context);
        arcVolumeValueText = new TextView(context);
        LinearLayout arcRow = createVolumeRow(
                arcVolumeLabelText,
                arcVolumeValueText,
                () -> adjustDeviceVolume(VolumeControl.DEVICE_OUT_HDMI_ARC, -VOLUME_STEP),
                () -> adjustDeviceVolume(VolumeControl.DEVICE_OUT_HDMI_ARC, VOLUME_STEP)
        );
        card.addView(arcRow, topMargin(5));

        // Action row: Auto-sync toggle + Match TV → ARC + TV Sound shortcut
        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        autoSyncBtn = createButton("Auto-sync: ON", COLOR_GREEN, Color.WHITE, this::toggleAutoSync);
        autoSyncBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        LinearLayout.LayoutParams syncParams = new LinearLayout.LayoutParams(0, dp(25), 1.05f);
        syncParams.rightMargin = dp(5);
        btnRow.addView(autoSyncBtn, syncParams);

        TextView matchBtn = createButton("Match TV=ARC", COLOR_BTN_SECONDARY, Color.WHITE, this::matchTvToArc);
        matchBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        LinearLayout.LayoutParams matchParams = new LinearLayout.LayoutParams(0, dp(25), 1.05f);
        matchParams.rightMargin = dp(5);
        btnRow.addView(matchBtn, matchParams);

        TextView soundSettingsBtn = createButton("Sound", COLOR_CARD_SELECTED, COLOR_ACCENT, this::openTvSoundSettings);
        soundSettingsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        btnRow.addView(soundSettingsBtn, new LinearLayout.LayoutParams(0, dp(25), 0.72f));

        card.addView(btnRow, topMargin(5));
        return card;
    }

    private LinearLayout createVolumeRow(TextView nameView, TextView valueView, Runnable onMinus, Runnable onPlus) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        nameView.setTextColor(COLOR_TEXT);
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        nameView.setSingleLine(true);
        row.addView(nameView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView minusBtn = createStepButton("−", onMinus);
        row.addView(minusBtn, new LinearLayout.LayoutParams(dp(30), dp(25)));

        valueView.setTextColor(COLOR_TEXT);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        valueView.setTypeface(Typeface.DEFAULT_BOLD);
        valueView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams valParams = new LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT);
        valParams.leftMargin = dp(4);
        valParams.rightMargin = dp(4);
        row.addView(valueView, valParams);

        TextView plusBtn = createStepButton("+", onPlus);
        row.addView(plusBtn, new LinearLayout.LayoutParams(dp(30), dp(25)));

        return row;
    }

    private TextView createStepButton(String symbol, Runnable onClick) {
        TextView btn = new TextView(context);
        btn.setText(symbol);
        btn.setTextColor(COLOR_TEXT);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setFocusable(true);
        btn.setClickable(true);
        btn.setBackground(focusableBackground(
                COLOR_BTN_SECONDARY, COLOR_CARD_FOCUSED, COLOR_BORDER, Color.WHITE, dp(7)));
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private void adjustDeviceVolume(int device, int delta) {
        boolean isArc = (device == VolumeControl.DEVICE_OUT_HDMI_ARC);
        int current = isArc
                ? VolumeControl.getArcVolume(context, audio)
                : VolumeControl.getSpeakerVolume(context, audio);
        if (current < 0) {
            showToast("Cannot read volume for this output.");
            return;
        }
        int target = current + delta;
        VolumeControl.SetResult result = isArc
                ? VolumeControl.setArcVolume(context, audio, target)
                : VolumeControl.setSpeakerVolume(context, audio, target);

        if (result.success && !isArc && DualSoundPrefs.isAutoSyncVolumeEnabled(context)) {
            int arcVol = VolumeControl.getArcVolume(context, audio);
            if (arcVol >= 0) {
                DualSoundPrefs.setSpeakerOffset(context, result.actualVolume - arcVol);
            }
        }
        DualSoundPrefs.setLastStatus(context, result.message);
        if (!result.success) {
            showToast(result.message);
        }
        refreshStatus();
    }

    private void toggleAutoSync() {
        boolean next = !DualSoundPrefs.isAutoSyncVolumeEnabled(context);
        DualSoundPrefs.setAutoSyncVolumeEnabled(context, next);
        refreshSelections();
        if (next) {
            int arcVol = VolumeControl.getArcVolume(context, audio);
            if (arcVol >= 0) {
                int target = VolumeControl.computeSyncedSpeakerVolume(context, audio, arcVol);
                VolumeControl.SetResult result = VolumeControl.setSpeakerVolume(context, audio, target);
                DualSoundPrefs.setLastStatus(context, result.success
                        ? "Auto-sync ON • TV set to " + result.actualVolume
                        : result.message);
            }
            showToast("Auto-sync ON — TV follows soundbar");
        } else {
            showToast("Auto-sync OFF");
        }
        refreshStatus();
    }

    private void matchTvToArc() {
        int arcVol = VolumeControl.getArcVolume(context, audio);
        if (arcVol < 0) {
            showToast("Cannot read Soundbar (ARC) volume.");
            return;
        }
        DualSoundPrefs.setSpeakerOffset(context, 0);
        VolumeControl.SetResult result = VolumeControl.setSpeakerVolume(context, audio, arcVol);
        String msg = result.success
                ? "TV speakers matched to ARC (" + result.actualVolume + ")"
                : result.message;
        DualSoundPrefs.setLastStatus(context, msg);
        showToast(msg);
        refreshStatus();
    }

    private View buildShortcutRow() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(3), dp(8), dp(3));
        row.setBackground(roundRect(COLOR_CARD, dp(9), dp(1), COLOR_BORDER));

        shortcutLabelText = new TextView(context);
        shortcutLabelText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        shortcutLabelText.setSingleLine(true);
        row.addView(shortcutLabelText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        shortcutSetBtn = createButton("Set key", COLOR_CARD_SELECTED, COLOR_ACCENT, this::onShortcutSetClicked);
        shortcutSetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        shortcutSetBtn.setPadding(dp(10), dp(2), dp(10), dp(2));
        LinearLayout.LayoutParams setParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(24));
        setParams.leftMargin = dp(6);
        row.addView(shortcutSetBtn, setParams);

        shortcutClearBtn = createButton("Clear", COLOR_BTN_SECONDARY, Color.WHITE, this::onShortcutClearClicked);
        shortcutClearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        shortcutClearBtn.setPadding(dp(9), dp(2), dp(9), dp(2));
        LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(24));
        clearParams.leftMargin = dp(5);
        row.addView(shortcutClearBtn, clearParams);

        return row;
    }

    private void onShortcutSetClicked() {
        if (learningHere) {
            cancelLearning();
            return;
        }
        if (!RemoteKeyService.isEnabledInSettings(context) && !RemoteKeyService.isConnected()) {
            try {
                Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                showToast("Enable 'Dual Sound Remote Button' in Accessibility.");
                if (onClose != null) onClose.run();
            } catch (RuntimeException error) {
                showToast("Enable 'Dual Sound Remote Button' in TV Accessibility settings.");
            }
            return;
        }
        learningHere = true;
        RemoteKeyService.startLearning(learnListener);
        refreshShortcutUi();
        showToast("Press the spare remote button you want to use (Back cancels).");
    }

    private void onShortcutClearClicked() {
        cancelLearning();
        DualSoundPrefs.setShortcutKeyCode(context, -1);
        refreshShortcutUi();
        showToast("Remote shortcut cleared");
    }

    private void cancelLearning() {
        if (learningHere) {
            learningHere = false;
            RemoteKeyService.stopLearning();
            refreshShortcutUi();
        }
    }

    private void refreshShortcutUi() {
        if (shortcutLabelText == null) return;
        if (learningHere) {
            shortcutLabelText.setText("Press a remote button...");
            shortcutLabelText.setTextColor(COLOR_AMBER);
            shortcutSetBtn.setText("Cancel");
            shortcutClearBtn.setVisibility(View.GONE);
            return;
        }
        int code = DualSoundPrefs.getShortcutKeyCode(context);
        boolean active = RemoteKeyService.isConnected() || RemoteKeyService.isEnabledInSettings(context);
        if (!active) {
            shortcutLabelText.setText("Remote key: Service OFF");
            shortcutLabelText.setTextColor(COLOR_AMBER);
            shortcutSetBtn.setText("Enable");
            shortcutClearBtn.setVisibility(View.GONE);
        } else if (code > 0) {
            shortcutLabelText.setText("Remote key: " + RemoteKeyService.formatKeyLabel(code));
            shortcutLabelText.setTextColor(COLOR_GREEN);
            shortcutSetBtn.setText("Change");
            shortcutClearBtn.setVisibility(View.VISIBLE);
        } else {
            shortcutLabelText.setText("Remote key: Not set");
            shortcutLabelText.setTextColor(COLOR_MUTED);
            shortcutSetBtn.setText("Set key");
            shortcutClearBtn.setVisibility(View.GONE);
        }
    }

    private void openTvSoundSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_SOUND_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            if (onClose != null) onClose.run();
        } catch (RuntimeException primaryError) {
            try {
                Intent fallback = new Intent(Settings.ACTION_SETTINGS);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
                if (onClose != null) onClose.run();
            } catch (RuntimeException fallbackError) {
                Log.e(TAG, "Could not open TV Sound Settings", fallbackError);
                showToast("Open TV Settings → Display & Sound.");
            }
        }
    }

    private LinearLayout twoColRow(View left, View right) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(4);
        row.addView(left, lp);
        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private TextView sectionLabel(String text, int topDp) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextColor(COLOR_ACCENT);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setLetterSpacing(0.08f);
        label.setPadding(dp(2), dp(topDp), 0, dp(3));
        return label;
    }

    private ModeCard createModeCard(String mode, String titleText, String descText) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(4), dp(10), dp(4));
        card.setFocusable(true);
        card.setClickable(true);

        TextView badge = new TextView(context);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(18), dp(18));
        badgeParams.rightMargin = dp(8);
        card.addView(badge, badgeParams);

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        card.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(context);
        title.setText(titleText);
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(title);

        TextView desc = new TextView(context);
        desc.setText(descText);
        desc.setTextColor(COLOR_MUTED);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        texts.addView(desc);

        card.setOnClickListener(v -> onModeSelected(mode));
        return new ModeCard(mode, card, badge);
    }

    private ToggleChip createToggleChip(String labelText, Runnable onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(4), dp(7), dp(4));
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(focusableBackground(COLOR_CARD, COLOR_CARD_FOCUSED, COLOR_BORDER, Color.WHITE, dp(8)));

        TextView title = new TextView(context);
        title.setText(labelText);
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        title.setSingleLine(true);
        row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = new TextView(context);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(6), dp(2), dp(6), dp(2));
        LinearLayout.LayoutParams pillParams = new LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT);
        pillParams.leftMargin = dp(4);
        row.addView(pill, pillParams);

        row.setOnClickListener(v -> onClick.run());
        return new ToggleChip(row, pill);
    }

    private TextView createButton(String label, int baseColor, int focusBorder, Runnable onClick) {
        TextView btn = new TextView(context);
        btn.setText(label);
        btn.setTextColor(COLOR_TEXT);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setFocusable(true);
        btn.setClickable(true);
        btn.setBackground(focusableBackground(baseColor, brighten(baseColor), COLOR_BORDER, focusBorder, dp(9)));
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private void onModeSelected(String mode) {
        DualSoundPrefs.setMode(context, mode);
        refreshSelections();

        if (DualSoundPrefs.MODE_PAUSED.equals(mode)) {
            context.stopService(new Intent(context, PlaybackService.class));
            DualSoundPrefs.setLastStatus(context, "Paused — service stopped");
            showToast("Dual Sound paused");
            refreshStatus();
            handler.removeCallbacks(delayedRefresh);
            handler.postDelayed(delayedRefresh, 300);
        } else {
            startOrUpdateService(PlaybackService.ACTION_APPLY_NOW, true);
        }
    }

    private void onApplyNowClicked() {
        String mode = DualSoundPrefs.getMode(context);
        if (DualSoundPrefs.MODE_PAUSED.equals(mode)) {
            context.stopService(new Intent(context, PlaybackService.class));
            DualSoundPrefs.setLastStatus(context, "Paused — no override");
            showToast("Dual Sound is paused.");
            refreshStatus();
            return;
        }
        startOrUpdateService(PlaybackService.ACTION_APPLY_NOW, true);
    }

    private void startOrUpdateService(String action, boolean showFeedback) {
        try {
            Intent intent = new Intent(context, PlaybackService.class);
            intent.setAction(action);
            context.startForegroundService(intent);
            if (showFeedback) {
                showToast("Applied: " + DualSoundPrefs.getModeLabel(DualSoundPrefs.getMode(context)));
            }
            handler.removeCallbacks(delayedRefresh);
            handler.postDelayed(delayedRefresh, 350);
            handler.postDelayed(delayedRefresh, 1200);
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not start PlaybackService", error);
            DualSoundPrefs.setLastStatus(context, "Failed to start service");
            showToast("Could not start Dual Sound service.");
        }
        refreshStatus();
    }

    private void focusCurrentModeCard() {
        String mode = DualSoundPrefs.getMode(context);
        View target = dualCard.container;
        if (DualSoundPrefs.MODE_SOUNDBAR.equals(mode)) {
            target = soundbarCard.container;
        } else if (DualSoundPrefs.MODE_PAUSED.equals(mode)) {
            target = pausedCard.container;
        }
        final View focusTarget = target;
        rootView.post(focusTarget::requestFocus);
    }

    void refreshSelections() {
        String mode = DualSoundPrefs.getMode(context);
        styleModeCard(dualCard, DualSoundPrefs.MODE_DUAL.equals(mode));
        styleModeCard(soundbarCard, DualSoundPrefs.MODE_SOUNDBAR.equals(mode));
        styleModeCard(pausedCard, DualSoundPrefs.MODE_PAUSED.equals(mode));

        styleTogglePill(autoStartChip.pill, DualSoundPrefs.isAutoStartEnabled(context));
        styleTogglePill(playbackChip.pill, DualSoundPrefs.isReapplyOnPlaybackEnabled(context));
        styleTogglePill(wakeChip.pill, DualSoundPrefs.isReapplyOnWakeEnabled(context));
        styleTogglePill(unmuteChip.pill, DualSoundPrefs.isReapplyOnUnmuteEnabled(context));
        styleTogglePill(earcChip.pill, DualSoundPrefs.isIncludeEarcEnabled(context));
        styleAutoSyncButton();
        refreshShortcutUi();
    }

    private void styleAutoSyncButton() {
        if (autoSyncBtn == null) return;
        boolean enabled = DualSoundPrefs.isAutoSyncVolumeEnabled(context);
        if (enabled) {
            autoSyncBtn.setText("Auto-sync: ON");
            autoSyncBtn.setTextColor(Color.parseColor("#0D131A"));
            autoSyncBtn.setBackground(focusableBackground(
                    COLOR_GREEN, brighten(COLOR_GREEN), COLOR_GREEN, Color.WHITE, dp(9)));
        } else {
            autoSyncBtn.setText("Auto-sync: OFF");
            autoSyncBtn.setTextColor(COLOR_TEXT);
            autoSyncBtn.setBackground(focusableBackground(
                    COLOR_PILL_OFF, COLOR_CARD_FOCUSED, COLOR_BORDER, Color.WHITE, dp(9)));
        }
    }

    private void styleModeCard(ModeCard card, boolean selected) {
        int normalBg = selected ? COLOR_CARD_SELECTED : COLOR_CARD;
        int normalBorder = selected ? COLOR_ACCENT : COLOR_BORDER;
        card.container.setBackground(focusableBackground(
                normalBg, COLOR_CARD_FOCUSED, normalBorder, Color.WHITE, dp(9)));

        if (selected) {
            card.badge.setText("✓");
            card.badge.setTextColor(Color.parseColor("#0D131A"));
            card.badge.setBackground(roundRect(COLOR_ACCENT, dp(9), 0, Color.TRANSPARENT));
        } else {
            card.badge.setText("");
            card.badge.setBackground(roundRect(Color.TRANSPARENT, dp(9), dp(1), COLOR_MUTED));
        }
    }

    private void styleTogglePill(TextView pill, boolean enabled) {
        if (enabled) {
            pill.setText("ON");
            pill.setTextColor(Color.parseColor("#0D131A"));
            pill.setBackground(roundRect(COLOR_GREEN, dp(8), 0, Color.TRANSPARENT));
        } else {
            pill.setText("OFF");
            pill.setTextColor(COLOR_TEXT);
            pill.setBackground(roundRect(COLOR_PILL_OFF, dp(8), 0, Color.TRANSPARENT));
        }
    }

    void refreshStatus() {
        boolean running = PlaybackService.isRunning();
        boolean includeEarc = DualSoundPrefs.isIncludeEarcEnabled(context);
        boolean arcConnected = PlaybackService.hasArcOutput(audio, includeEarc);
        boolean arcSelected = arcConnected && PlaybackService.isArcSelectedForMusic(audio);
        boolean muted = audio != null && audio.isStreamMute(AudioManager.STREAM_MUSIC);

        String svcLabel = running ? "Running" : "Stopped";
        String arcLabel = arcSelected ? "ARC Active" : (arcConnected ? "ARC Not Selected" : "No ARC");
        String muteLabel = muted ? "Muted" : "Unmuted";
        statusTopText.setText(svcLabel + "  •  " + arcLabel + "  •  " + muteLabel);
        statusTopText.setTextColor((running && arcSelected && !muted) ? COLOR_GREEN : COLOR_AMBER);
        statusLastText.setText("Last: " + DualSoundPrefs.getLastStatus(context));

        tvVolumeLabelText.setText(arcSelected ? "TV Speakers" : "TV Speakers  • Active");
        tvVolumeLabelText.setTextColor(arcSelected ? COLOR_MUTED : COLOR_GREEN);
        arcVolumeLabelText.setText(arcSelected ? "Soundbar (ARC)  • Active" : "Soundbar (ARC)");
        arcVolumeLabelText.setTextColor(arcSelected ? COLOR_GREEN : COLOR_MUTED);

        int max = VolumeControl.getMaxMusicVolume(audio);
        int tvVol = VolumeControl.getSpeakerVolume(context, audio);
        int arcVol = VolumeControl.getArcVolume(context, audio);
        tvVolumeValueText.setText(tvVol >= 0 ? (tvVol + "/" + max) : "N/A");
        arcVolumeValueText.setText(arcVol >= 0 ? (arcVol + "/" + max) : "N/A");

        if (tvVol >= 0 && arcVol >= 0) {
            int offset = DualSoundPrefs.getSpeakerOffset(context);
            if (tvVol == arcVol) {
                syncBadgeText.setText("✓ Synced (" + tvVol + ")");
                syncBadgeText.setTextColor(COLOR_GREEN);
            } else if (DualSoundPrefs.isAutoSyncVolumeEnabled(context) && tvVol == VolumeControl.computeSyncedSpeakerVolume(context, audio, arcVol)) {
                syncBadgeText.setText("✓ Synced (off " + (offset > 0 ? "+" : "") + offset + ")");
                syncBadgeText.setTextColor(COLOR_GREEN);
            } else {
                syncBadgeText.setText("Out of sync (diff " + Math.abs(arcVol - tvVol) + ")");
                syncBadgeText.setTextColor(COLOR_AMBER);
            }
        } else {
            syncBadgeText.setText("Unavailable");
            syncBadgeText.setTextColor(COLOR_MUTED);
        }
    }

    private String getVersionName() {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName != null ? info.versionName : "";
        } catch (PackageManager.NameNotFoundException ignored) {
            return "";
        }
    }

    private void showToast(String message) {
        Toast.makeText(context.getApplicationContext(), message, Toast.LENGTH_SHORT).show();
    }

    private LinearLayout.LayoutParams topMargin(int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(topDp);
        return params;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    private GradientDrawable roundRect(int fill, int radius, int strokeWidth, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(radius);
        if (strokeWidth > 0) {
            drawable.setStroke(strokeWidth, strokeColor);
        }
        return drawable;
    }

    private StateListDrawable focusableBackground(
            int normalBg, int focusedBg, int normalBorder, int focusedBorder, int radius) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},
                roundRect(focusedBg, radius, dp(2), focusedBorder));
        states.addState(new int[]{android.R.attr.state_pressed},
                roundRect(focusedBg, radius, dp(2), focusedBorder));
        states.addState(new int[]{},
                roundRect(normalBg, radius, dp(1), normalBorder));
        return states;
    }

    private int brighten(int color) {
        int r = Math.min(255, Color.red(color) + 22);
        int g = Math.min(255, Color.green(color) + 22);
        int b = Math.min(255, Color.blue(color) + 22);
        return Color.rgb(r, g, b);
    }

    private static final class ModeCard {
        final String mode;
        final LinearLayout container;
        final TextView badge;

        ModeCard(String mode, LinearLayout container, TextView badge) {
            this.mode = mode;
            this.container = container;
            this.badge = badge;
        }
    }

    private static final class ToggleChip {
        final LinearLayout container;
        final TextView pill;

        ToggleChip(LinearLayout container, TextView pill) {
            this.container = container;
            this.pill = pill;
        }
    }
}
