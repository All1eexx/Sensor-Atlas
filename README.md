# 🧭 Sensor Atlas

**Comprehensive Hardware Telemetry, Real-Time 4-Axis Oscilloscope & 16-Step Diagnostics Suite for Android**

[![Release](https://shields.io/github/v/release/All1eexx/Sensor-Atlas?style=flat-square&color=blue)](https://github.com)
[![License](https://shields.io/github/license/All1eexx/Sensor-Atlas?style=flat-square&color=green)](LICENSE)
[![Language](https://shields.io/github/languages/top/All1eexx/Sensor-Atlas?style=flat-square&color=7F52FF)](https://github.com)
[![Last Commit](https://shields.io/github/last-commit/All1eexx/Sensor-Atlas?style=flat-square)](https://github.com)
[![Platform](https://shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://android.com)
[![Offline](https://shields.io/badge/Network-100%25%20Offline-success?style=flat-square)](#-privacy--on-demand-architecture)

*Zero ads • Zero analytics • Zero `INTERNET` permission*

---

## 📖 Overview

**Sensor Atlas** is an open-source, privacy-first hardware inspection and diagnostics suite built with **100% Kotlin**
and **Jetpack Compose (Material 3)**. It unifies low-level HAL sensor specifications, multi-axis real-time graphing,
GNSS satellite skyplot radar, and interactive hardware tests into a single screen without clutter.

---

## ✨ Key Capabilities

| Subsystem | Inspected Sensors, Metrics & Interactive Tools |
| :--- | :--- |
| **Motion & Orientation** | Gyroscope, Accelerometer, G-Force (`g`), Gravity, Linear Acceleration, Rotation Vector, Uncalibrated Drift, 6DoF Pose, Step Counter/Detector, Hinge Angle (foldables), **3D Compass / Horizon** (`°`), and **2D Bubble Level** |
| **Environment & Biometrics** | Barometer, Altimeter, Waterproof Seal Check, Magnetometer (`µT`), **Metal Detector** (vibration alert `> 80 µT`), Light, Proximity, Temperature, Humidity, Heart Rate, Off-Body Detect, SpO2/ECG/EDA/BIA, and **SoC Thermal Zones** |
| **GNSS & Cellular RF** | **Polar GNSS Skyplot Radar** (azimuth, elevation, fix status), Constellations (`GPS`, `GLONASS`, `Galileo`, `BeiDou`, `QZSS`, `NavIC`), `C/N0 (dB-Hz)`, and **5G NR / LTE RF Telemetry** (`RSRP`, `SINR`, `RSRQ`, `EARFCN`, `CID`) |
| **Optics, Display & Audio** | Multi-camera matrix (`MP`, physical size `mm`, `OIS`, `RAW`), **Horizontal & Vertical FOV (`°`)**, Multi-level Torch, Live Refresh Rate (`LTPO Hz` + HDR), **Widevine DRM (`L1`/`L3`)**, HW Video Codecs (`AV1`, `HEVC`, `VP9`, `AVC`), Decibel Meter (`dB`), Earpiece, USB-DAC, and MIDI |
| **Connectivity & System** | Wi-Fi frequency/standard/RSSI, Bluetooth/BLE, UWB, Wi-Fi RTT, NFC/HCE, IR Blaster, **USB OTG Bus (`VID:PID`)**, Gamepad/Stylus axes, Android 16+ Advanced Protection, Screen Capture/Recording detectors, and **OEM Private Sensors** |

---

## 📈 Real-Time Oscilloscope & HAL Passport

* **4-Axis Live Waveform:** Smooth plotting for `X`, `Y`, `Z`, and `W` axes with **Unified** and **Split-Axis** independent scaling.
* **Live Sampling Rate:** Real-time calculation of actual driver event frequency (`Hz`) alongside `Min`, `Avg`, `Max`, and `Δ`.
* **Complete HAL Chip Info:** Chip name, vendor, `stringType`, resolution, max range, power draw (`mA`), `minDelay`/`maxDelay` (`µs`), FIFO buffer capacity, reporting mode, and `SensorDirectChannel` (`SharedMem` / `HwBuf` / `AddInfo`) flags.
* **CSV Export & Favorites:** Copy raw multi-axis time-series data as CSV in one tap, or pin (`★`) key sensors to a dedicated **Saved** filter tab.

---

## 🛠️ 16-Step Interactive Diagnostics Wizard

Run a guided full-hardware checkup and copy a formatted Pass/Fail report:

1. **OLED / LCD Matrix Test** (`Red`, `Green`, `Blue`, `White`, `Black`, `Gray`)
2. **10-Finger Visual Multitouch Canvas**
3. **Earpiece Voice Receiver** (`STREAM_VOICE_CALL` acoustic test)
4. **Main Loudspeaker** (`STREAM_MUSIC` tone generator)
5. **Microphone & Live Decibel Meter**
6. **Rear & Front Cameras**
7. **LED Flashlight / Torch**
8. **Vibration Motor**
9. **Biometric Fingerprint / Face Sensor**
10. **GPS / GNSS Satellite Receiver**
11. **Wi-Fi Radio & Network Scanner**
12. **Bluetooth Radio & Discovery**
13. **NFC Contactless Module**
14. **Infrared (IR) Blaster**
15. **Gyroscope & 3D Horizon**
16. **Magnetometer & Metal Detector**

---

## 🔒 Privacy & On-Demand Architecture

* **No `INTERNET` Permission:** Physically unable to transmit or receive network data. Everything stays 100% offline.
* **Zero Startup Permission Dialogs:** No permissions are requested when opening the app.
* **Strict On-Demand Hardware Access:** High-power modules (`AudioRecord` microphone and `GPS/GNSS` receiver) stay completely off until you tap **Test** or open the sensor sheet, and stop immediately upon dismissal.

---

## 🏗️ Tech Stack

* **Language:** Kotlin 2.5 (Coroutines, `callbackFlow`, `StateFlow`)
* **UI:** Jetpack Compose, Material 3 Dynamic Color, Glance AppWidget
* **SDK:** Android 8.0 (API 26) — Android 17 (API 37.1)
* **Build:** R8 full-mode shrinking & resource optimization (`~3.5 MB` release APK)

---

## 🚀 Getting Started

### Download APK
Download the latest signed APK from [**GitHub Releases**][repo_releases] and install it on your device.

### Build from Source
```bash
git clone https://github.com
cd Sensor-Atlas
./gradlew assembleRelease
```

---

## 📄 License

Distributed under the **MIT License**. See [LICENSE](LICENSE) for details.
