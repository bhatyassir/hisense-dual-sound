---
schema: 4.3
project: "Dual Sound for Hisense Google TV"
last_reviewed: "2026-12-23"
---

# PROJECT

## 1. Identity

**Name:** Dual Sound for Hisense Google TV (`local.hisense.dualsound`)

**Purpose:**  
Lets a Hisense Google TV's built-in speakers play simultaneously alongside an HDMI ARC soundbar without root, with a floating right-side overlay, automatic TV-to-soundbar volume sync, and a customizable remote shortcut button.

**Lifecycle:**  
ACTIVE (`v3.0.0` / `versionCode="12"` uncommitted in workspace & installed on TV; last committed tag is `v2.0.1` at `bda1131`).

---

# 2. Current Objective

Keep `Dual Sound v3.0.0` maintainable and accurate while verifying optional items (Dolby Digital AC-3 passthrough playback in VLC/Nova, cold boot, and Git commit/release prep).

The live task pointer is in `ai/STATE.md`.

---

# 3. Technology & Runtime

- Language/runtime: Java (`javac --release 8`), Android TV 11+ (`minSdkVersion="30"`, `targetSdkVersion="30"`)
- Framework: Pure Android SDK (`android-35` `android.jar`), zero third-party dependencies, no Gradle
- UI: Programmatic Android Views (`DualSoundPanel`), `TYPE_APPLICATION_OVERLAY` window with translucent `Activity` fallback
- Database/storage: `SharedPreferences` (`dualsound_prefs`)
- Build/package: `build.ps1` (`aapt` → `javac` → `d8` → `zipalign` → `apksigner`), auto-selects newest installed Build-Tools if `35.0.1` is absent (`36.0.0` used locally)
- Other important technology: `AccessibilityService` (`RemoteKeyService`), Wireless ADB for TV deployment/verification

---

# 4. How To Work With This Project

## Install

On Windows, install JDK 17+ (JDK 21 works), Android SDK Platform 35, and Build-Tools 35+ (plus Platform Tools for `adb`).

## Run

Install signed APK and open **Dual Sound** from the TV Apps menu (or mapped remote button). For full overlay + remote shortcut over ADB:

```powershell
adb connect TV_IP:ADB_PORT
adb -s TV_IP:ADB_PORT install -r build\DualSound.apk
adb -s TV_IP:ADB_PORT shell appops set local.hisense.dualsound SYSTEM_ALERT_WINDOW allow
```

## Test

No automated unit-test suite; verify directly on the TV with ADB logs and `dumpsys`:

```powershell
adb -s TV_IP:ADB_PORT logcat -d -s DualSound:I audio_hw_primary:D AndroidRuntime:E
adb -s TV_IP:ADB_PORT shell dumpsys activity services local.hisense.dualsound
adb -s TV_IP:ADB_PORT shell dumpsys media.audio_flinger
```

## Lint / Type Check

```powershell
python tools/ai_continuity_check.py
```

## Build / Package

Unsigned aligned build (`build/DualSound-aligned.apk`):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

Signed build (`build/DualSound.apk`) using a keystore stored outside the repo:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -Keystore path\to\keystore.p12 -KeyAlias dualsound -KeyPassEnv DUALSOUND_KS_PASS
```

## Other Important Commands

```powershell
python tools/new_task.py "Task title"
git status
git diff --stat
```

---

# 5. Architecture

## High-Level Model

Pure-Java Android TV app with a foreground audio-watcher service, a minimal single-key accessibility service, and a shared compact right-side overlay panel.

```text
Remote button (RemoteKeyService) / Launcher (DualSoundActivity) / Notification
        │
        ├──[overlay allowed]──> OverlayController (TYPE_APPLICATION_OVERLAY)
        └──[fallback]─────────> DualSoundActivity (translucent right-side window)
                                        │
                                        ▼
                                 DualSoundPanel ◄──► DualSoundPrefs (SharedPreferences)
                                        │
                                        ├──► VolumeControl (spk_volume + AudioManager + Settings.System)
                                        └──► PlaybackService (foreground service)
                                                 │
                                                 ├── watches ARC/eARC, screen, playback, mute, volume
                                                 ├── sends speaker_mute=false/true
                                                 └── syncs spk_volume=(arcVol + offset)
```

## Important Boundaries

- `DualSoundActivity` -> launcher/notification entry point; opens floating overlay and finishes immediately when `SYSTEM_ALERT_WINDOW` is granted, else renders translucent fallback panel.
- `OverlayController` -> manages `WindowManager` `TYPE_APPLICATION_OVERLAY` lifecycle independently of `PlaybackService` (so overlay stays open when Paused).
- `DualSoundPanel` -> shared `390×526dp` D-pad-friendly UI (live status, TV/ARC volume + sync + `Sound` shortcut, 3 modes, 5 rules + refresh, remote key setup).
- `PlaybackService` -> foreground service watching audio devices, screen wake/off, playback config, stream mute, and stream volume; caches reflected `getDevicesForStream` / `setParameters`.
- `VolumeControl` -> reads `volume_music_speaker` / `volume_music_hmdi_arc` (and active `STREAM_MUSIC`), writes active ARC via `AudioManager.setStreamVolume` and TV speaker via `AudioManager.setParameters("spk_volume=N")`.
- `RemoteKeyService` -> minimal `AccessibilityService` (`canRetrieveWindowContent="false"`) that learns/consumes one user-chosen non-reserved remote key to toggle the overlay.
- `StartupReceiver` -> starts `PlaybackService` on `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` if `auto_start` is on and mode is not `paused`.
- `DualSoundPrefs` -> `SharedPreferences` persistence for mode, rules, remote keycode, auto-sync, speaker offset, last hardware speaker volume, and last status.
- `build.ps1` -> cleans `build/classes`, `build/dex`, `build/gen`, generates `R.java`, compiles, dexes, aligns, and optionally signs/verifies.

---

# 6. Architectural Invariants

1. Zero `INTERNET` permission, analytics, accounts, or third-party libraries.
2. `PlaybackService` and `StartupReceiver` stay `android:exported="false"`.
3. `RemoteKeyService` keeps `android:canRetrieveWindowContent="false"` and filters only the single user-mapped non-reserved key.
4. `build.ps1` always clears `build/classes`, `build/dex`, and `build/gen` before compiling.
5. Signing keys and encrypted passwords stay outside the repository (`%LOCALAPPDATA%\DualSoundSigning\`).
6. Preserve existing TV accessibility services when updating `enabled_accessibility_services` over ADB.

For a structural change, create an ADR under `ai/decisions/`.

---

# 7. Durable Project Knowledge

### `speaker_mute` and `spk_volume` HAL commands work while HDMI ARC is active

**Source:** `T-20261223-23263F17`, `D-20261223-AA1A464A`

**Verified:** `2026-12-23`

**Commit:** NONE

**Paths:** `DualSound/PlaybackService.java, DualSound/VolumeControl.java`

On the tested Hisense 43A6H (`SmartTV_4K_FFM`, `songshan`, Android TV 11, firmware `01.00.05.04`), `AudioManager.setParameters("speaker_mute=false")` / `"true"` controls TV speaker hardware mute (`mi_device_set: device speaker, un-mute/mute, ret 0`), and `AudioManager.setParameters("spk_volume=N")` (0 to 100) controls TV speaker hardware volume index (`mi_device_set: device speaker, volume index N.`) even while HDMI ARC is the active output.

### Hisense Android 11 `Settings.System` ARC volume key typo

**Source:** `T-20261223-23263F17`

**Verified:** `2026-12-23`

**Commit:** NONE

**Paths:** `DualSound/VolumeControl.java`

The TV stores the HDMI ARC music volume under `volume_music_hmdi_arc` (spelled `hmdi`), while TV speaker music volume is under `volume_music_speaker`. `VolumeControl` checks `volume_music_hmdi_arc` with fallback to `volume_music_hdmi_arc`.

### TV / Soundbar ARC capabilities and stereo dual-output limit

**Source:** `T-20261223-23263F17`

**Verified:** `2026-12-23`

**Commit:** NONE

**Paths:** NONE

`dumpsys media.audio_flinger` on the tested setup (Hisense 43A6H + ZEB-JUKE ARC) reports `Channel mask: 0x00000003 (front-left, front-right)` and `Supported ARC capability: dd:1, ddp:0(atmos:0), dts:0, aac:0, mat-truhd:0(Byte3:0), dtshd:0`. Dual Sound plays 2-channel stereo simultaneously on TV + soundbar (not discrete 3.1/5.1). The soundbar itself supports Dolby Digital (AC-3) only over ARC.

### TV Sound Settings intent target

**Source:** `T-20261223-23263F17`

**Verified:** `2026-12-23`

**Commit:** NONE

**Paths:** `DualSound/DualSoundPanel.java`

`android.settings.SOUND_SETTINGS` resolves directly to `com.android.tv.settings.vendor.SoundActivity` (`exported=true`).

### Local signing key vs public release key

**Source:** `T-20261223-23263F17`, `D-20261223-AA1A464A`

**Verified:** `2026-12-23`

**Commit:** NONE

**Paths:** `build.ps1`

Public `v2.0.1` (`bda1131`) used signer SHA-256 `10a16b2d584fc13c635513d3c96c68c95cbeb9a6291b742764bd23adee3ef56a` (not present on this Windows profile). Local/v3.0.0 builds use a dedicated signing key stored outside the repo (signer SHA-256 `7668afb73633e44d4cff16afa3659ac8fb891877f3b9ff548c070d09311deba4`). Switching between the two keys requires uninstalling first.

---

# 8. Important Failed Approaches / Traps

### `AudioSystem.getStreamVolumeIndex` / `setStreamVolumeIndex`

**Source:** `T-20261223-23263F17`

**Failed Approach:** Calling `android.media.AudioSystem.getStreamVolumeIndex(int, int)` and `setStreamVolumeIndex(int, int, int)` via reflection.

**Why It Failed:** Android 11 blocked/hid the methods (`NoSuchMethodException`).

**Preferred Direction:** Read stored volumes via `Settings.System` and set TV speaker hardware volume via `AudioManager.setParameters("spk_volume=N")`.

### Speaker delay HAL keys (echo mitigation)

**Source:** `T-20261223-23263F17`

**Failed Approach:** Probing `speaker_delay`, `spk_delay`, `audio_delay`, `av_delay`, `lipsync`, `speaker_av_delay`, and `spdif_delay` via `AudioManager.getParameters`/`setParameters`.

**Why It Failed:** `GET` returned empty strings and `SET` produced no `mi_device_set` action in `audio_hw_primary`.

**Preferred Direction:** Switch TV Digital Audio Out from `Auto` to `PCM` to lower ARC latency, turn off extra soundbar DSP modes, or use a negative TV speaker offset in Dual Sound.

### `dumpsys media.audio_flinger` `speaker port mute:1`

**Source:** `T-20261223-23263F17`

**Failed Approach:** Checking `speaker port mute` in `dumpsys` to confirm unmute.

**Why It Failed:** `speaker_mute=false` changes hardware state without updating that cached dump field.

**Preferred Direction:** Verify `audio_hw_primary: mi_device_set: set volume: device speaker, un-mute ... ret 0`, confirm ARC stays active, and listen by ear.

### VLC software decoding of 5.1 AC-3

**Source:** `T-20261223-23263F17`

**Failed Approach:** Playing `.ac3` files in VLC with default settings to test Dolby Digital.

**Why It Failed:** VLC detected 6-channel A/52 AC-3 but decoded it with `avcodec` to stereo PCM.

**Preferred Direction:** Enable AudioTrack + Digital Audio Output (passthrough) in VLC, or use Nova Video Player passthrough (Mode 1 IEC) with TV `hdmi arc mode` on `auto`.

### PowerShell 5.1 UTF-8 BOM breaks `javac`

**Source:** `T-20261223-23263F17`

**Failed Approach:** Writing `.java` files with `Set-Content -Encoding UTF8`.

**Why It Failed:** Adds `\ufeff` BOM, failing `javac`.

**Preferred Direction:** Use `[IO.File]::WriteAllText(..., New-Object Text.UTF8Encoding($false))`.

### `README ne.md` untracked file

**Source:** `T-20261223-23263F17`

**Failed Approach:** N/A (unexplained file copied with the continuity package).

**Why It Failed:** Duplicates the continuity kit README alongside repo `README.md`.

**Preferred Direction:** Preserve untouched until user confirms removal.

---

# 9. Glossary

| Term | Meaning |
|---|---|
| HDMI ARC | Audio Return Channel; sends TV audio over HDMI to a soundbar. |
| AC-3 / Dolby Digital (`dd:1`) | Compressed 5.1 audio format supported by the tested soundbar over ARC. |
| `speaker_mute` | Hisense/MediaTek audio HAL parameter (`true`/`false`) to mute/unmute built-in TV speakers while ARC is active. |
| `spk_volume` | Hisense/MediaTek audio HAL parameter (`0..100`) to set built-in TV speaker hardware volume while ARC is active. |
| Balance offset | Saved difference (`tvVol - arcVol`) preserved during `Auto-sync: ON`. |
| Overlay mode | `TYPE_APPLICATION_OVERLAY` right-side panel so video stays visible/playing behind settings. |

---

# 10. Security / Privacy Constraints

- No `INTERNET` permission, analytics, telemetry, accounts, or third-party libraries.
- `allowBackup="false"`, `usesCleartextTraffic="false"`.
- `PlaybackService` and `StartupReceiver` are non-exported.
- `RemoteKeyService` sets `canRetrieveWindowContent="false"` and monitors no accessibility events.
- Never commit signing keys, passwords, local network addresses in public releases, or unredacted device logs.

Never store secrets.

---

# 11. Cross-Task Knowledge

### TV environment notes (Hisense 43A6H)

**Source:** `T-20261223-23263F17`

**Verified:** `2026-12-23`

**Commit:** NONE

**Paths:** NONE

- Display: `1920x1080` at `320dpi` (`960×540dp` logical).
- Preserve any existing accessibility service already enabled on the TV when modifying `enabled_accessibility_services` over ADB.
- 6 free/open-source 5.1 test files live at `/sdcard/Movies/5.1_Audio_Tests/` (134 MB; `798M` free on `/sdcard` after push).
- User's remote shortcut is mapped to key `AD`.

---

# 12. Active Decisions

| ID | Title | Status |
|---|---|---|
| `D-20261223-AA1A464A` | Floating overlay, minimal remote-key service, and HAL speaker sync | `ACCEPTED` |

Decision details live in `ai/decisions/`.

---

# 13. Update Rule

Update this file only when durable project truth changes.

Do not use it as a task backlog or session diary.
