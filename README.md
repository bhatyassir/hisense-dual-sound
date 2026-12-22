# Dual Sound for Hisense Google TV

Dual Sound enables a Hisense TV's built-in speakers alongside a soundbar connected by HDMI ARC. It runs entirely on the TV and works without root.

[Download the latest signed APK and SHA-256 checksum](https://github.com/bhatyassir/hisense-dual-sound/releases/latest)

## Compatibility

The workaround was tested on the Hisense 43A6H running Android TV 11, firmware `01.00.05.04`, with a ZEB-JUKE soundbar over HDMI ARC. The TV's firmware must support the same audio controls. Other Hisense models, firmware versions, and eARC-only configurations are unverified. The app requires Android TV 11 or newer.

## Limitations and unverified behavior

* **Cold boot and standby wake:** A full TV reboot and standby sleep/wake cycle were not tested on hardware. Automatic startup after a cold boot or wake from standby is currently unverified.
* **Public release APK on hardware:** Hardware testing was completed on the locally signed v2.0 build. The public v2.0.1 release APK has been build-, checksum-, and signature-verified, but has not yet been tested directly on the TV.
* **Limited hardware verification:** Confirmed only on a Hisense 43A6H (Android TV 11, firmware `01.00.05.04`) with a ZEB-JUKE soundbar over HDMI ARC. Other Hisense models, firmware versions, other TV brands, and eARC-only setups are unverified.
* **Firmware-dependent workaround:** The app relies on a vendor-specific audio parameter (`speaker_mute=false`). TVs or firmware updates that ignore or restrict this call will continue outputting to the soundbar only.
* **Volume and audio sync:** Depending on your TV and soundbar, HDMI-CEC may only control the soundbar's volume while leaving the TV's internal speaker volume fixed, and playing both outputs together can introduce slight echo or lip-sync delay (especially with non-PCM/passthrough audio).
* **Force stop:** Force-stopping the app in TV settings stops the foreground service and prevents automatic startup until you open the app again.

## Install and use

1. Download `DualSound.apk` from Releases. Verify it against `SHA256SUMS.txt` using `Get-FileHash -Algorithm SHA256 .\DualSound.apk` on Windows or `shasum -a 256 DualSound.apk` on macOS or Linux.
2. In the TV's sound settings, select **ARC** and confirm the soundbar plays. Enable HDMI-CEC if your TV or soundbar requires it for ARC.
3. Install the APK using a file manager on the TV or Android [Platform Tools](https://developer.android.com/tools/releases/platform-tools). For ADB, enable debugging in the TV's developer options, authorize your computer on the TV, then run the commands below. Replace the example endpoint with the address and port shown by your TV. TVs that offer Wireless debugging may require `adb pair` first.

   ```sh
   adb connect TV_IP:ADB_PORT
   adb -s TV_IP:ADB_PORT install -r DualSound.apk
   ```

4. Open **Dual Sound** once from the Apps menu. Its ongoing notification indicates the service is running. You can disable ADB after installing.
5. The app starts after Android boots, checks again when the TV wakes, and reapplies the speaker setting when ARC connects or playback changes. ARC reconnection and playback reapplication were tested on the 43A6H. A full reboot was not tested.

If Android reports a signature mismatch, an earlier build used a different signing certificate. Uninstall that earlier build from the TV's Apps settings, then install and open the release. To stop automatic dual sound, uninstall Dual Sound and reselect ARC in Sound settings to let the TV rebuild the standard route.

## Troubleshooting

- **Soundbar only** — Confirm **ARC** is the active output and the TV is unmuted. Open Dual Sound and resume playback. Firmware that blocks its audio calls may still play through the soundbar alone.
- **No automatic start after a force stop** — Open the app once to restart its foreground service and allow Android to deliver future startup broadcasts.
- **Logs** — With your TV connected over ADB, run `adb -s TV_IP:ADB_PORT logcat -d -s DualSound`. Review and redact logs before sharing them.

## Build from source

On Windows, install JDK 17, Android SDK Platform 35, and Android SDK Build-Tools 35.0.1. Put the JDK on PATH, then run from the repository root:

```powershell
pwsh -File ./build.ps1
```

The script uses the SDK under `ANDROID_HOME` or the default Android Studio location. Pass `-Sdk` for another location. The default output is `build/DualSound-aligned.apk`, which must be signed before installation. To build an installable APK, create your own signing key outside the checkout and use it with the build script. The tools prompt for passwords.

```powershell
keytool -genkeypair -keystore path/to/dualsound.p12 -alias dualsound -keyalg RSA -keysize 2048 -validity 10000
pwsh -File ./build.ps1 -Keystore path/to/dualsound.p12 -KeyAlias dualsound
```

The signed build is `build/DualSound.apk`. Android app updates require the same signing key. Keep your signing material private and backed up.

## Privacy and security

The app has no internet permission, analytics, accounts, or third-party libraries. It uses Android's audio settings permission to apply the speaker command, the boot permission to start the service, and the foreground service permission to keep Android's playback and connection callbacks available. The launcher is exported for the TV's Apps menu. The service and startup receiver are private. The app relies on firmware-specific Android audio controls and logs status locally.

See [SECURITY.md](SECURITY.md) for private reporting and release verification.
