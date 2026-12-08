# NoiseMax

![Platform](https://img.shields.io/badge/Platform-Android%20%26%20Google%20TV-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4)
![License](https://img.shields.io/badge/License-MIT-blue)

Discreet, invisible audio attenuation and scheduled volume limiting for **Chromecast with Google TV** (Android TV), controlled from an Android mobile companion app over local Wi-Fi.

## Why NoiseMax?

Changing Android's system volume slider immediately pops up the TV volume bar and lets anyone turn it right back up. **NoiseMax** solves this by attaching Android's `DynamicsProcessing` DSP effect directly to the global output mix (`session 0`) and attenuating audio smoothly in decibels (`0 dB` down to `-30 dB`)—leaving the TV's on-screen volume indicator completely untouched.

## Key Features

- **Invisible on TV**: The TV/Chromecast volume bar never moves—volume can show `100%` on screen while playing much quieter.
- **Discreet TV App (`Audio Sync`)**: Appears neutrally as **Audio Sync**, auto-starts on boot, runs silently without overlays, and shows only a normal calibration confirmation dialog (`"HDMI audio calibration is up to date"`) if opened. Pressing **Up → Down → Left → Right** on the D-pad unlocks the hidden diagnostics panel (plus optional PIN).
- **Shown vs. Real Volume Comparison**: The mobile app displays both **Shown on TV** (e.g. `100% (15/15)`) and **Real sound level** (e.g. `50% (-10.0 dB)`), with intuitive left-to-right sliders (`Min -30 dB` → `Max 0 dB`).
- **Multi-Chromecast & Live Sync**: Save multiple Chromecasts/Android TVs, switch in 1 tap via the top quick-switcher chips, automatically reconnect to the last configured TV, and stay synchronized live via Server-Sent Events (`/api/events`) with per-TV snapshot caching and transient-drop grace hysteresis.
- **Imperceptible Smooth Ramps**: Fade changes gradually over `30s`, `60s`, `2 min`, or `5 min` using an ease-in-out cosine curve.
- **Automatic Bluetooth / Headphone Bypass**: Detects connected Bluetooth headphones, BLE headsets, or wired headsets via `AudioDeviceCallback`, dropping attenuation to `0 dB` immediately and smoothly restoring when returning to TV/HDMI.
- **Scheduled Rules & Daily 05:00 AM Auto-Reset**: Create time windows (including overnight ranges like `23:00–08:00`) with custom dB targets and fade durations, plus a configurable **Daily Auto-Reset** (enabled by default at `05:00 AM`, instant) that restores `100%` normal volume once per day—even on boot if the Chromecast was turned off overnight and powered on after 5 AM.
- **Bilingual UI (EN / ES)**: Full English and Spanish localization verified via automated i18n key-parity checks.

## Architecture

```text
+----------------------------------+         LAN HTTP / SSE (:8765)         +----------------------------------+
|     Mobile Controller (:mobile)  | <====================================> |   TV Background Service (:tv)    |
|  - mDNS discovery (_noisemax)    |          mDNS (_noisemax._tcp.)        |  - LanApiServer + MdnsAdvertiser |
|  - Multi-TV profiles & cache     |                                        |  - AudioOutputMonitor (BT bypass)|
|  - Presets, slider & schedules   |                                        |  - DspAttenuator (session 0)     |
+----------------------------------+                                        +----------------------------------+
                                                       ^
                                                       |
                                          +------------------------------+
                                          |       Shared (:shared)       |
                                          |  - ProtocolModels            |
                                          |  - GainRampEngine            |
                                          |  - ScheduleEvaluator         |
                                          |  - TvProfileRegistry         |
                                          |  - SecretSequenceDetector    |
                                          |  - VolumeMath                |
                                          +------------------------------+
```

## Download APKs

Pre-built APKs for both Google TV (`NoiseMax-TV`) and Android phones (`NoiseMax-Mobile`) are available on the [Releases](https://github.com/ismael6499/noise-max/releases) page.

## Build & Test

Requires **JDK 17** and **Android SDK 34**.

```bash
# Audit EN/ES string parity
node scripts/audit-i18n.js

# Run unit tests
./gradlew :shared:test

# Build APKs
./gradlew :tv:assembleDebug :mobile:assembleDebug
```

## Chromecast Setup & Audio Tip

1. **One-time installation (no permanent ADB required)**:
   - Either enable **USB/Wireless debugging** temporarily on your Chromecast (`Settings → System → About` → click **Android TV OS build** 7 times) and run `adb install -r NoiseMax-TV-v1.0.3.apk`, **or** transfer the APK using *Send Files to TV* without enabling ADB at all.
   - **Once installed, you can turn Wi-Fi ADB debugging OFF permanently.** NoiseMax runs natively on the Chromecast and communicates over regular local Wi-Fi.
2. Open **Audio Sync** once on the TV to start the background service (it auto-starts on future reboots).
3. **Important PCM / Stereo Tip**: In **Google TV Settings → Display & Sound → Advanced sound settings → Format selection**, set Surround Sound to **Never** (Stereo / PCM). Apps that output raw Dolby Digital / AC3 bitstream passthrough bypass Android's mixer DSP until PCM output is selected.
4. Install `NoiseMax-Mobile-v1.0.3.apk` on your Android phone on the same Wi-Fi network—it discovers your Chromecasts automatically via mDNS and remembers the last one you configured.

## License

MIT — see [LICENSE](./LICENSE).
