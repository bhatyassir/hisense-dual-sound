# Dual Sound for Hisense Google TV

Dual Sound lets a Hisense TV's built-in speakers play alongside a soundbar connected by HDMI ARC. It runs entirely on the TV, works without root, and includes a floating overlay, automatic TV-to-soundbar volume sync, and a customizable remote shortcut button.

[Download the latest signed APK and SHA-256 checksum](https://github.com/bhatyassir/hisense-dual-sound/releases/latest)

## Features (v3.0.0)

- **Floating side overlay** — Opens as a compact dark panel on the right edge so YouTube and other apps keep playing behind it. Falls back to a transparent side panel if overlay permission is off.
- **Sound modes** — Switch live between **Both (TV + Soundbar)**, **Soundbar Only (ARC)**, and **Paused** without uninstalling.
- **Live volume & automatic sync** — Shows separate TV speaker and HDMI ARC volumes, syncs the TV built-in speakers (`spk_volume`) automatically whenever you adjust the soundbar volume, supports a custom balance offset (adjust TV `−`/`+` while **Auto-sync: ON**), and includes **Match TV=ARC** and a **Sound** shortcut to TV Sound Settings.
- **Remote button shortcut** — Built-in learning row lets you map any spare non-navigation button on your TV remote to toggle the overlay from inside any app.
- **Automatic rules** — Toggles for boot startup, playback start, screen wake, unmute re-apply, and HDMI eARC detection.

## Compatibility

Tested on the Hisense 43A6H running Android TV 11, firmware `01.00.05.04`, with a ZEB-JUKE soundbar over HDMI ARC. Other Hisense models, firmware versions, and eARC-only setups are unverified. Requires Android TV 11 or newer.

> **Note on surround sound:** Dual Sound sends the same 2-channel stereo signal to both the TV speakers and the soundbar simultaneously. It does not turn the TV speakers into discrete 3.1/5.1 channels. Over HDMI ARC, a soundbar with Dolby Digital (`AC-3`) support can still play 5.1 when the video player enables audio passthrough.

## Limitations and unverified behavior

* **Cold boot and standby wake:** A full TV reboot and standby sleep/wake cycle were not tested on hardware for `v3.0.0`. Automatic startup after a cold boot or wake from standby is currently unverified.
* **Limited hardware verification:** `v3.0.0` was built, signed, and verified directly on a Hisense 43A6H (Android TV 11, firmware `01.00.05.04`) with a ZEB-JUKE soundbar over HDMI ARC. Other Hisense models, firmware versions, other TV brands, and eARC-only setups are unverified.
* **Firmware-dependent workaround:** The app relies on vendor-specific audio parameters (`speaker_mute` and `spk_volume`). TVs or firmware updates that ignore or restrict these calls may play through the soundbar only or fail to sync TV speaker volume.
* **Audio echo / lip-sync delay:** Because HDMI ARC soundbars add extra processing delay compared to built-in TV speakers, playing both together can cause slight echo/overlap (this TV firmware did not accept speaker-delay parameters during testing). Switching **Digital Audio Out** to **PCM**, turning off soundbar DSP modes, or lowering the TV speaker offset can help.
* **Force stop:** Force-stopping the app in TV settings stops the foreground service and prevents automatic startup until you open the app again.

## Install and use

1. Download `DualSound.apk` from Releases. Verify it against `SHA256SUMS.txt` using `Get-FileHash -Algorithm SHA256 .\DualSound.apk` on Windows or `shasum -a 256 DualSound.apk` on macOS or Linux.
2. In the TV's sound settings, select **ARC** and confirm the soundbar plays. Enable HDMI-CEC if required by your TV or soundbar.
3. Install the APK using a file manager on the TV or Android [Platform Tools](https://developer.android.com/tools/releases/platform-tools):

   ```sh
   adb connect TV_IP:ADB_PORT
   adb -s TV_IP:ADB_PORT install -r DualSound.apk
   ```

4. *(Optional, for floating overlay over video)* Allow **Display over other apps** in TV Settings → Apps → Special app access, or via ADB:

   ```sh
   adb -s TV_IP:ADB_PORT shell appops set local.hisense.dualsound SYSTEM_ALERT_WINDOW allow
   ```

5. *(Optional, for remote shortcut button)* Enable **Dual Sound Remote Button** in TV Settings → Accessibility, then open Dual Sound and click **Set key** → press your spare remote button.
6. Open **Dual Sound** once from the Apps menu. You can disable ADB after installing.

If Android reports a signature mismatch (for example, when updating from **v2.0.1** to **v3.0.0**, which uses a new signing certificate), uninstall the earlier build from the TV's Apps settings first, then install and open the new release. To stop automatic dual sound without uninstalling, switch the mode to **Paused**.

## Troubleshooting

- **Soundbar only** — Confirm **ARC** is selected and the TV is unmuted. Open Dual Sound, select **Both (TV + Soundbar)**, and click **Apply now**.
- **Echo / overlapping sound** — Try switching the TV's **Digital Audio Out** from **Auto** to **PCM** to reduce HDMI ARC latency, disable extra soundbar DSP modes (Movie/Surround/3D), or lower the TV speaker offset slightly (`TV Speakers −`) while **Auto-sync: ON**.
- **No automatic start after a force stop** — Open the app once to restart its foreground service.
- **Logs** — With ADB connected, run `adb -s TV_IP:ADB_PORT logcat -d -s DualSound:I audio_hw_primary:D`. Review and redact logs before sharing.

## Build from source

On Windows, install JDK 17+, Android SDK Platform 35, and Android SDK Build-Tools 35+ (the script picks `35.0.1` if present, or the newest installed version). Run from the repository root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

The script clears previous `build/classes`, `build/dex`, and `build/gen` directories before compiling. The default output is `build/DualSound-aligned.apk`, which must be signed before installation. To build an installable APK, create a signing key outside the checkout and pass it to the script:

```powershell
keytool -genkeypair -keystore path\to\dualsound.p12 -alias dualsound -keyalg RSA -keysize 2048 -validity 10000
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -Keystore path\to\dualsound.p12 -KeyAlias dualsound
```

For non-interactive signing, pass `-KeyPassEnv <ENV_VAR_NAME>` instead of placing a password on the command line. Keep your signing key private and backed up.

## Privacy and security

The app has **no internet permission**, no analytics, no accounts, and no third-party libraries (`allowBackup="false"`, `usesCleartextTraffic="false"`). It requests only:

- `MODIFY_AUDIO_SETTINGS` — to apply the TV speaker mute/volume commands and adjust active media volume.
- `FOREGROUND_SERVICE` — to keep playback, wake, mute, and volume-sync listeners active.
- `RECEIVE_BOOT_COMPLETED` — to restart automatically after a TV reboot (when enabled).
- `SYSTEM_ALERT_WINDOW` — optional; lets the compact settings panel float over playing video.

The optional **Dual Sound Remote Button** accessibility service sets `android:canRetrieveWindowContent="false"`, monitors no accessibility events, and filters only the single non-navigation button you choose. `PlaybackService` and `StartupReceiver` are non-exported.

See [SECURITY.md](SECURITY.md) for private vulnerability reporting and release verification.
