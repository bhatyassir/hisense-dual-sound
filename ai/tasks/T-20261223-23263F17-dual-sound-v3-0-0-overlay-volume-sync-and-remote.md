---
schema: 4.3
id: T-20261223-23263F17
title: "Dual Sound v3.0.0 overlay volume sync and remote key"
slug: "dual-sound-v3-0-0-overlay-volume-sync-and-remote"
kind: "feature"
status: DONE
verification: VERIFIED
latest_verification: "2026-12-23 19:46 +05:30 — Live v3.0.0 auto-sync hardware test"
created: "2026-12-23"
updated: "2026-12-23"
---

# TASK: Dual Sound v3.0.0 overlay volume sync and remote key

## 1. User Requirement

> - Analyse the Dual Sound repo and fix its code/build issues.
> - Rebuild the app so opening it shows sound configuration options, and install it on the TV via Wireless ADB.
> - Make the UI work as an overlay so YouTube or other apps keep running in the background while changing settings.
> - Explain whether the setup can run as 3.1/5.1, show separate TV and soundbar volumes, add a TV Sound Settings shortcut, and make changing soundbar volume automatically sync with TV speakers (with no menu-diving).
> - Map the app to a spare button on the TV remote.
> - Test whether the TV supports a speaker delay command to fix dual-output echo.
> - Download and push free open-source 5.1 audio test files (movies, dialogue, music) to the TV, and investigate why Dolby Digital did not trigger in VLC.
> - Adopt and update the AI Continuity system (`ai/`) to match the current project.

---

## 2. AI Understanding

Upgrade `local.hisense.dualsound` from `v2.0.1` (`bda1131`) to `v3.0.0` (`versionCode="12"`), fix all identified lifecycle/build issues, verify each capability directly on the Hisense 43A6H TV over Wireless ADB, keep changes dependency-free and privacy-preserving, and record durable truth in `ai/`.

### Acceptance Criteria

- [x] Fix stale `afterPlayback` cancellation, cached reflection lookups, `StartupReceiver` safety, eARC check, unmute re-apply, and `build.ps1` clean-build + Build-Tools discovery.
- [x] Compact right-side floating overlay (`DualSoundPanel` + `OverlayController`) keeps YouTube visible/playing behind it, with translucent Activity fallback.
- [x] Separate TV speaker and HDMI ARC volume readouts, live `TV Speakers − / +`, `Auto-sync: ON` with balance offset, `Match TV=ARC`, and `Sound` shortcut to TV Sound Settings.
- [x] Automatic TV-speaker hardware volume sync via `spk_volume=<N>` verified live in `audio_hw_primary` and `dumpsys media.audio_flinger`.
- [x] Minimal `RemoteKeyService` lets user map any non-reserved remote button (user mapped `AD`) to toggle the overlay globally.
- [x] Safe speaker-delay probe run and uninstalled cleanly (`local.hisense.delayprobe`).
- [x] 6 free/open-source 5.1 test files verified and pushed to `/sdcard/Movies/5.1_Audio_Tests/`, and VLC AC-3 passthrough root cause identified.
- [x] Continuity records (`ai/PROJECT.md`, task, decision, `ai/STATE.md`) populated and passing `tools/ai_continuity_check.py`.

---

## 3. Investigation

**Current Behavior (at session start, commit `bda1131` / `v2.0.1`):**  
Opening `DualSoundActivity` started `PlaybackService` and closed immediately with a toast that could report ARC active even when muted or not selected. `PlaybackService` did not cancel `afterPlayback` on disconnect/screen-off, looked up reflected methods on every run, did not handle unmute/eARC, and had no volume sync or remote shortcut. `build.ps1` hardcoded Build-Tools `35.0.1` and did not clean `build/classes` or `build/dex`.

**Finding / Root Cause (key discoveries):**
1. **Separate volumes:** `Settings.System` stores `volume_music_speaker` and `volume_music_hmdi_arc` (firmware typo: `hmdi`, not `hdmi`).
2. **Hardware TV speaker volume command:** TV's own logs (`19:40:55.787`) revealed `adev_set_parameters: spk_volume=<N>` → `mi_device_set: set volume: device speaker, volume index <N>.`, usable directly from `DualSound` while HDMI ARC is active.
3. **5.1 / 3.1 capability:** `dumpsys media.audio_flinger` reports `Channel mask: 0x00000003 (front-left, front-right)` for dual output and `Supported ARC capability: dd:1, ddp:0(atmos:0), dts:0, aac:0, mat-truhd:0(Byte3:0), dtshd:0`. Dual Sound is dual stereo, not discrete 3.1/5.1; the soundbar itself supports Dolby Digital (AC-3) only.
4. **Speaker delay:** Probing 7 candidate HAL delay keys showed no `mi_device_set` acceptance in `audio_hw_primary`.
5. **Dolby Digital not triggering:** VLC opened `04_Movie_Dialogue_TearsOfSteel_5.1_AC3.ac3` as real 6-channel A/52 (`channels:6 samplerate:48000 bitrate:448000`), then decoded it in software via `avcodec` instead of passthrough.

**Relevant Areas:**
- `DualSound/AndroidManifest.xml`, `DualSound/*.java`, `DualSound/res/xml/remote_key_service.xml`, `DualSound/res/values/strings.xml`, `build.ps1`

---

## 4. Implementation Plan

**Objective:**  
Deliver `v3.0.0` installed and verified on the TV with overlay UI, remote shortcut, auto volume sync, and clean continuity docs.

**Approach:**  
Iterative build → Wireless ADB install → logcat + `dumpsys` + screenshot visual inspection for each milestone (`v2.1.0` → `v2.2.0` → `v2.3.1` → `v2.4.0` → `v2.5.0` → `v3.0.0`).

**Affected Areas:**
- `DualSound/AndroidManifest.xml` (v3.0.0, `versionCode="12"`, `SYSTEM_ALERT_WINDOW`, `RemoteKeyService`)
- `DualSound/DualSoundActivity.java` (overlay launcher + translucent fallback)
- `DualSound/DualSoundPanel.java` (shared compact `390×526dp` UI)
- `DualSound/OverlayController.java` (`TYPE_APPLICATION_OVERLAY` manager)
- `DualSound/DualSoundPrefs.java` (mode, rules, remote key, auto-sync, offset, last status)
- `DualSound/PlaybackService.java` (fixes + unmute/volume listeners + auto-sync)
- `DualSound/VolumeControl.java` (`spk_volume=<N>` + ARC control + `Settings.System` readout)
- `DualSound/RemoteKeyService.java` (minimal single-key `AccessibilityService`)
- `DualSound/StartupReceiver.java` (null-intent check, respects `auto_start`/paused, catches runtime errors)
- `build.ps1` (cleans output dirs, generates `R.java`, auto-selects Build-Tools, supports `-KeyPassEnv`)

**Risks:**
- Relying on vendor HAL parameters (`speaker_mute`, `spk_volume`) means other Hisense models/firmware remain unverified.
- Workspace changes are currently uncommitted (on top of `bda1131`).
- New local signing key differs from public `v2.0.1` release key.

### Steps

- [x] Fix code/build issues and build settings UI (`v2.1.0`)
- [x] Convert UI to floating right-side overlay (`v2.2.0`)
- [x] Add separate TV/ARC volume readout, `TV Sound Settings` shortcut (`v2.3.1` / `v2.4.0`)
- [x] Add `RemoteKeyService` + shortcut learning UI (`v2.5.0`)
- [x] Discover `spk_volume=<N>` and add `Auto-sync: ON` with balance offset (`v3.0.0`)
- [x] Probe speaker-delay HAL keys and remove temporary probe app
- [x] Push 6 free/open-source 5.1 test files to `/sdcard/Movies/5.1_Audio_Tests/` and diagnose VLC AC-3 decoding
- [x] Populate AI Continuity records and pass `tools/ai_continuity_check.py`

---

## 5. Durable Dead Ends

### `AudioSystem.getStreamVolumeIndex(int, int)` / `setStreamVolumeIndex`

**Result:** FAILED

**Why:** Threw `NoSuchMethodException: android.media.AudioSystem.getStreamVolumeIndex [int, int]` on Android 11 (non-SDK interface restriction).

**Preferred Direction:** Read stored volumes via `Settings.System` (`volume_music_speaker`, `volume_music_hmdi_arc`) and set TV speaker hardware volume via `AudioManager.setParameters("spk_volume=<N>")`.

### Vendor speaker-delay HAL parameters

**Result:** FAILED

**Why:** `speaker_delay`, `spk_delay`, `audio_delay`, `av_delay`, `lipsync`, `speaker_av_delay`, and `spdif_delay` were logged by `adev_set_parameters` (and `GET` returned empty strings) with no `mi_device_set` action.

**Preferred Direction:** Switch TV Digital Audio Out from `Auto` to `PCM` for lower ARC latency, disable extra soundbar DSP modes, or apply a negative TV speaker balance offset via `DualSound`.

### PowerShell 5.1 `Set-Content -Encoding UTF8` for Java files

**Result:** FAILED

**Why:** Writes a UTF-8 BOM (`\ufeff`), causing `javac` error `illegal character: '\ufeff'`.

**Preferred Direction:** Write source files with `[IO.File]::WriteAllText(..., New-Object Text.UTF8Encoding($false))`.

---

## 6. History

### `2026-12-23 19:05–19:34 +05:30 — Gemini Helium / local-windows-pc`

**User Input / Correction:**  
Requested analysis, in-app configuration screen, bug fixes, floating overlay over YouTube, separate TV/ARC volume status + `TV Sound Settings` shortcut, and mapping a spare remote button.

**Understanding / Finding:**  
Build-Tools `35.0.1` and original `DualSoundSigning` key were absent locally; `36.0.0` was available. `1920x1080` TV uses `320dpi` (`960×540dp`). `android.settings.SOUND_SETTINGS` resolves to `com.android.tv.settings.vendor.SoundActivity`. `Settings.System` uses `volume_music_hmdi_arc` (typo). TV had an existing accessibility service that had to be preserved when updating `enabled_accessibility_services`.

**Plan Change:**  
Created new local DPAPI-protected keystore outside the repo (signer SHA-256 `7668afb73633e44d4cff16afa3659ac8fb891877f3b9ff548c070d09311deba4`). Iterated `v2.1.0` → `v2.2.0` → `v2.3.1` → `v2.4.0` → `v2.5.0`, tightening spacing after visual screenshot checks eliminated bottom-row clipping.

**Action:**  
Implemented `DualSoundPrefs`, `DualSoundPanel`, `OverlayController`, `VolumeControl`, `RemoteKeyService`, updated `PlaybackService`, `StartupReceiver`, `DualSoundActivity`, `AndroidManifest.xml`, and `build.ps1`. Installed over Wireless ADB, granted `SYSTEM_ALERT_WINDOW`, enabled `RemoteKeyService` alongside the existing accessibility service (cleaned duplicate `::` to `:`), and visually verified via screenshots.

**Files / Areas:**  
`DualSound/AndroidManifest.xml`, `DualSound/DualSoundActivity.java`, `DualSound/DualSoundPanel.java`, `DualSound/DualSoundPrefs.java`, `DualSound/OverlayController.java`, `DualSound/PlaybackService.java`, `DualSound/RemoteKeyService.java`, `DualSound/StartupReceiver.java`, `DualSound/VolumeControl.java`, `DualSound/res/xml/remote_key_service.xml`, `DualSound/res/values/strings.xml`, `build.ps1`.

**Result:**  
All milestones built, signed, installed, and verified on TV with zero crashes. User mapped remote key `AD` and synced TV/ARC volume to `25/100`.

**Evidence**

- **Type:** `MANUAL_TEST`
- **Command / Procedure:** `build.ps1` + `adb install -r build\DualSound.apk` + `appops set ... SYSTEM_ALERT_WINDOW allow` + `am start` + `logcat` + `screencap`
- **Exit Code:** `0`
- **Result / Metric:** `v2.5.0` installed (`Success`), `RemoteKeyService connected`, `Overlay panel opened`, `MY_PACKAGE_REPLACED` auto-restart, `mi_device_set: device speaker, un-mute ... ret 0`, user synced both outputs to `25/100`.
- **Relevant Output:** `12-23 19:34:36.000 I DualSound: RemoteKeyService connected` / `19:34:36.379 I DualSound: Overlay panel opened`
- **Evidence Artifact:** `NONE`
- **Verification:** `VERIFIED`

**Unresolved:**  
Volume still desynced when changing soundbar volume (solved in next entry).

**Next Action:**  
Investigate TV speaker hardware volume control while ARC is active.

**Task Status After Entry:**  
`IN_PROGRESS`

---

### `2026-12-23 19:46 +05:30 — Live v3.0.0 auto-sync hardware test`

**User Input / Correction:**  
Requested automatic syncing of TV speaker volume whenever soundbar volume changes, without entering TV menus.

**Understanding / Finding:**  
TV's own log at `19:40:55.787` showed `adev_set_parameters: spk_volume=15` → `mi_device_set: set volume: device speaker, volume index 15.` while HDMI ARC was active.

**Plan Change:**  
Upgraded `VolumeControl`, `DualSoundPrefs`, `PlaybackService`, and `DualSoundPanel` to `v3.0.0` (`versionCode="12"`) with `spk_volume=<N>`, `Auto-sync: ON` by default, balance offset on manual TV `−`/`+`, and `Match TV=ARC`.

**Action:**  
Built, signed, and installed `build/DualSound.apk` (`SHA-256: 58C93721FCF350C7EC0AA139AC154663B5614D67E712FC0620C465C6F066D117`). Switched TV from `Soundbar Only` to `Both (TV + Soundbar)` and simulated `KEYCODE_VOLUME_UP` (24) and `KEYCODE_VOLUME_DOWN` (25).

**Files / Areas:**  
`DualSound/AndroidManifest.xml`, `DualSound/DualSoundPanel.java`, `DualSound/DualSoundPrefs.java`, `DualSound/PlaybackService.java`, `DualSound/VolumeControl.java`.

**Result:**  
Automatic hardware speaker volume sync works live while HDMI ARC stays active. `Remote key: AD` stayed mapped.

**Evidence**

- **Type:** `MANUAL_TEST`
- **Command / Procedure:** `adb install -r build\DualSound.apk` → switch to `MODE_DUAL` → `input keyevent 24` → check `dumpsys media.audio_flinger` & `logcat` → `input keyevent 25` → check again
- **Exit Code:** `0`
- **Result / Metric:** `ARC 15 -> 17` drove `speaker vol:17`; `ARC 17 -> 15` drove `speaker vol:15`; `sink device` stayed `0x40000`.
- **Relevant Output:** `adev_set_parameters: spk_volume=17` / `mi_device_set: set volume: device speaker, volume index 17.` / `spk_volume=15` / `volume index 15.`
- **Evidence Artifact:** `NONE`
- **Verification:** `VERIFIED`

**Unresolved:**  
Echo/overlap between TV speakers and soundbar due to ARC latency.

**Next Action:**  
Test whether HAL supports any speaker-delay parameter.

**Task Status After Entry:**  
`IN_PROGRESS`

---

### `2026-12-23 19:56–20:09 +05:30 — Gemini Helium / local-windows-pc`

**User Input / Correction:**  
Asked to test speaker delay commands, push free open-source 5.1 test files (movies, dialogue, music), and explain why Dolby Digital didn't trigger.

**Understanding / Finding:**  
- Temporary probe app (`local.hisense.delayprobe`) tested 7 delay keys; HAL ignored all of them (and was uninstalled cleanly). Logs simultaneously captured `Auto-sync` live (`spk_volume=16 -> 14 -> 12`).
- Pushed 6 verified open-source/free 5.1 files (134 MB total; `798M` remaining free on `/sdcard`).
- VLC parsed `04_Movie_Dialogue_TearsOfSteel_5.1_AC3.ac3` as real 6-channel A/52 AC-3 (`48000 Hz`, `448 kbps`), but decoded it in software via `avcodec` instead of passthrough.

**Plan Change:**  
NONE (no changes to `DualSound` source).

**Action:**  
Ran and uninstalled `local.hisense.delayprobe`; downloaded, header-checked (`ftyp`, `0B 77`, `fLaC`), pushed, and media-scanned 6 files to `/sdcard/Movies/5.1_Audio_Tests/`; inspected VLC logcat.

**Files / Areas:**  
TV `/sdcard/Movies/5.1_Audio_Tests/` (external device only; repo unchanged).

**Result:**  
Delay keys unsupported; 5.1 test files delivered cleanly; VLC passthrough root cause identified (needs AudioTrack + passthrough ON, or Nova Video Player Mode 1 IEC).

**Evidence**

- **Type:** `MANUAL_TEST`
- **Command / Procedure:** `delayprobe` run + uninstall; `adb push` 6 files + `ls -lh` + `df -h /sdcard`; `adb logcat -d -s VLC:D`
- **Exit Code:** `0`
- **Result / Metric:** Probe uninstalled (`Success`); 6 files (134 MB) pushed (`798M` avail); VLC logged `A/52 channels:6 samplerate:48000 bitrate:448000` with `avcodec`.
- **Relevant Output:** `04_Movie_Dialogue_TearsOfSteel_5.1_AC3.ac3 => 0B 77 ...`; `libvlc decoder: using audio decoder module "avcodec"`
- **Evidence Artifact:** `NONE`
- **Verification:** `VERIFIED`

**Unresolved:**  
Dolby Digital passthrough ear-check after enabling VLC/Nova passthrough; full cold-boot test.

**Next Action:**  
Populate AI continuity files and validate health.

**Task Status After Entry:**  
`IN_PROGRESS`

---

### `2026-12-23 22:34 +05:30 — Gemini Helium / local-windows-pc`

**User Input / Correction:**  
"i just put my AI CONTINIUTY system in the project folder, update it and keep it upto datewith our project"

**Understanding / Finding:**  
Continuity templates (`ai/STATE.md`, `ai/PROJECT.md`), `AGENTS.md`, `tools/`, and an extra `README ne.md` were added to the workspace. All `v3.0.0` source changes remain uncommitted on top of `bda1131` (`v2.0.1`).

**Plan Change:**  
NONE.

**Action:**  
Populated `ai/PROJECT.md`, created decision `D-20261223-AA1A464A`, created and completed this task record, preserved `README ne.md` untouched, and updated `ai/STATE.md` last.

**Files / Areas:**  
`ai/PROJECT.md`, `ai/STATE.md`, `ai/decisions/D-20261223-AA1A464A.md`, `ai/tasks/T-20261223-23263F17-dual-sound-v3-0-0-overlay-volume-sync-and-remote.md`.

**Result:**  
Continuity system reflects actual workspace and live TV state accurately.

**Evidence**

- **Type:** `STATIC_CHECK`
- **Command / Procedure:** `python tools/ai_continuity_check.py`
- **Exit Code:** `0`
- **Result / Metric:** `CONTINUITY CHECK: PASS` (1 task, 1 decision, 0 errors, 0 warnings after removing angle-bracket notation from `PROJECT.md`)
- **Relevant Output:** `CONTINUITY CHECK: PASS`
- **Evidence Artifact:** `NONE`
- **Verification:** `VERIFIED`

**Unresolved:**  
Optional future work: confirm Dolby Digital passthrough with VLC/Nova settings enabled, test cold boot (`BOOT_COMPLETED`), decide whether to commit/push `v3.0.0` (and whether to keep or remove `README ne.md`), and turn off TV Wireless ADB when finished.

**Next Action:**  
NONE (await next user request).

**Task Status After Entry:**  
`DONE`

---

## 7. Latest Verification

**Entry:** `2026-12-23 19:46 +05:30 — Live v3.0.0 auto-sync hardware test`

**Verification Type:** `MANUAL_TEST`

**Result:** `Dual Sound v3.0.0` installed on Hisense 43A6H; `ARC 15 -> 17 -> 15` automatically synced hardware `speaker vol: 17 -> 15` while `sink device` stayed `0x40000`.

This section is only a pointer. The evidence itself belongs in the corresponding history entry.

---

## 8. Related Work

**Related Tasks:**
- NONE

**Related Decisions:**
- `D-20261223-AA1A464A`

---

## 9. Latest Handoff

**Completed:**  
- `Dual Sound v3.0.0` built, signed (`58C93721...D117`), installed, and live-verified on TV.
- Floating overlay (`SYSTEM_ALERT_WINDOW`), `RemoteKeyService` (mapped to `AD`), `Auto-sync: ON` (`spk_volume=<N>` with offset), `Match TV=ARC`, and `Sound` shortcut all working.
- Delay probe run and uninstalled. 6 free/open-source 5.1 test files pushed to `/sdcard/Movies/5.1_Audio_Tests/`. VLC AC-3 software-decode cause identified.
- AI Continuity system populated and up to date.

**Remaining:**  
- Optional: test Dolby Digital passthrough in VLC (AudioTrack + passthrough ON) or Nova Video Player (Mode 1 IEC).
- Optional: full TV cold-boot (`BOOT_COMPLETED`) verification.
- Optional: update `README.md` / `HANDOFF.md`, decide on `README ne.md`, and commit/push `v3.0.0` to Git (currently uncommitted on top of `bda1131`).
- Turn off Wireless ADB debugging on the TV once finished.

**Last Verified State:**  
`Dual Sound v3.0.0` running on Hisense 43A6H with `Both (TV + Soundbar)`, `Auto-sync: ON`, `Remote key` mapped, `RemoteKeyService connected`, and `spk_volume` tracking remote volume live.

**Unverified Changes:**  
- Uncommitted workspace changes across `DualSound/` and `build.ps1`, plus new `AGENTS.md`, `ai/`, `tools/`, and `README ne.md`.
- Cold boot (`BOOT_COMPLETED`) and standby wake on `v3.0.0`.
- Exact public `v2.0.1` APK was superseded by local `v3.0.0` before cold-boot testing.

**Blocker:**  
NONE

**Exact Next Action:**  
NONE (wait for user direction on Dolby Digital passthrough check, cold-boot test, or committing `v3.0.0`).

**Warning:**  
- `v3.0.0` is signed with a dedicated keystore stored outside the repo (`7668afb7...eba4`), NOT the `v2.0.1` release key (`10a16b2d...ef56a`). Never commit signing keys.
- Preserve any existing accessibility service if modifying `enabled_accessibility_services` over ADB.
- `README ne.md` is an untracked file from the continuity bundle; do not delete without user confirmation.

**AI:** `Gemini Helium`

**Device:** `local-windows-pc`
