# VitalDeck

**VitalDeck** is a privacy-first, **Kotlin Multiplatform (Compose Multiplatform)** health dashboard that unifies **Android Health Connect**, **Apple HealthKit**, and **Gadgetbridge** wearable synchronization behind a deeply customizable multi-tab interface inspired by **Garmin Connect**, **Apple Health**, and **Google Health**.

> **Download Android APK (1.7 MB, R8-optimized):** [VitalDeck-v1.0.1-alpha.apk](https://github.com/AfzalivE/vitaldeck/raw/main/releases/VitalDeck-v1.0.1-alpha.apk) (`minSdk 26` / Android 8.0+)

## Screenshots

| Onboarding (Health Connect) | Garmin Performance (Dark) | Apple Health Clean (Light) |
| :---: | :---: | :---: |
| ![Onboarding](docs/screenshots/06_onboarding_health_connect.png) | ![Garmin Performance](docs/screenshots/01_garmin_performance_dark.png) | ![Apple Health Clean](docs/screenshots/02_apple_health_clean_light.png) |

| Google Health Focus (Dark) | Metric Detail & Multi-Year History | Gadgetbridge Sync Hub |
| :---: | :---: | :---: |
| ![Google Health Focus](docs/screenshots/03_google_health_focus_dark.png) | ![Metric Detail History](docs/screenshots/07_metric_detail_history.png) | ![Gadgetbridge Sync Hub](docs/screenshots/05_gadgetbridge_sync_hub.png) |

| Custom Layout Edit Mode |
| :---: |
| ![Custom Layout Edit Mode](docs/screenshots/04_custom_layout_edit_mode.png) |

---

## Highlights

- **Cross-Platform Health Telemetry**
  - **Android (Health Connect SDK 1.1.0)**: Reads steps, active & total calories, distance, heart rate curves, resting HR, HRV (RMSSD), sleep sessions & stages, SpO2, respiratory rate, VO2 Max, weight, body fat, hydration, and workouts — complete with Android 14+ `PermissionsRationaleActivity` and `PermissionController`.
  - **iOS (Apple HealthKit)**: Native Kotlin/Native `platform.HealthKit` (`HKHealthStore`) bridge querying cumulative stats, quantity samples, sleep stages (`HKCategoryValueSleepAnalysis`), and `HKWorkout` sessions.
  - **On-Device Insights Engine**: Pure KMP scoring engine computing Garmin-style **Training Readiness** & **Body Battery**, Apple-style **Activity Rings**, and Google Health-style **Cardio Load** target zones locally with zero cloud servers.
  - **Instant Demo Mode**: Ships with cohesive sample telemetry so you can explore every chart, preset, and layout editor before connecting hardware or permissions.

- **Three Signature Visual Presets + Deep Customization**
  - **Garmin Performance**: Obsidian high-contrast athletic layout with radial readiness gauges, Body Battery, and compact telemetry spacing.
  - **Apple Health Clean**: Crisp grouped cards, vibrant concentric Move/Exercise/Steps rings, and category accent typography.
  - **Google Health Focus**: Warm tonal surfaces with rounded cards centered on Daily Readiness and Cardio Load zones.
  - **Full Layout Customizer**:
    - Create, rename, pick icons for, duplicate, reorder, and delete **custom user-defined dashboard tabs/pages**.
    - Reorder widgets, cycle card sizes (**Compact**, **Half**, **Wide**, **Hero**), remove or add from 13 modular health & device widgets, and toggle Light / Dark / System theme.
    - All layout changes persist locally (`SharedPreferences` on Android, `NSUserDefaults` on iOS).

- **First-Class Gadgetbridge Sync Integration (Android)**
  - Auto-detects installed Gadgetbridge flavors (`Mainline`, `Nightly`, `Bangle.js`, `Nightly Bangle.js`, `Nightly No Pebble`).
  - Dispatches official Gadgetbridge Intent API broadcasts:
    - `nodomain.freeyourgadget.gadgetbridge.command.ACTIVITY_SYNC` with customizable `dataTypesHex` bitflags (`RecordedDataTypes`) and optional target `device` MAC address
    - `nodomain.freeyourgadget.gadgetbridge.BLUETOOTH_CONNECT` / `BLUETOOTH_DISCONNECT`
    - `nodomain.freeyourgadget.gadgetbridge.command.TRIGGER_DATABASE_EXPORT` & `TRIGGER_ZIP_EXPORT`
  - Registers a live `BroadcastReceiver` for `ACTIVITY_SYNC_FINISH`, `BLUETOOTH_CONNECTED`, and export result intents — automatically refreshing Health Connect metrics as soon as Gadgetbridge finishes syncing.
  - Includes **WorkManager** periodic background auto-sync (`15m`, `30m`, `1h`, `3h`, `6h`).

---

## Project Structure

```text
vitaldeck/
├── composeApp/
│   └── src/
│       ├── commonMain/kotlin/com/vitaldeck/app/
│       │   ├── App.kt                          # Root Compose Multiplatform app
│       │   ├── domain/                         # Models & HealthInsightsEngine
│       │   ├── data/                           # Platform contracts, presets, sample data
│       │   ├── state/                          # VitalDeckStateHolder
│       │   └── ui/                             # Adaptive themes, Canvas charts, widgets, sheets
│       ├── commonTest/kotlin/com/vitaldeck/app/ # Shared KMP unit tests
│       ├── androidMain/                        # Health Connect, Gadgetbridge, WorkManager, MainActivity
│       └── iosMain/                            # Native HealthKit interop & MainViewController
└── iosApp/                                     # SwiftUI wrapper, Info.plist & HealthKit entitlements
```

---

## Building & Running

### Android
```bash
# Run unit tests
./gradlew :composeApp:testDebugUnitTest

# Build debug APK
./gradlew :composeApp:assembleDebug
```
The debug APK is generated at `composeApp/build/outputs/apk/debug/composeApp-debug.apk`.

### iOS (macOS + Xcode)
1. Open `iosApp/` in Xcode (or create an Xcode iOS App target referencing the Swift files in `iosApp/iosApp/` and linking the `ComposeApp` framework produced by `./gradlew :composeApp:embedAndSignAppleFrameworkForXcode`).
2. Ensure the **HealthKit** capability is enabled (`iosApp/iosApp/iosApp.entitlements`) and `NSHealthShareUsageDescription` is present in `Info.plist`.

---

## Gadgetbridge Setup on Android

To allow VitalDeck to trigger wearable syncs and exports:
1. Open **Gadgetbridge** → **Settings → Developer options → Intent API**.
2. Enable the intent categories you want VitalDeck to use (Activity Sync, Database/ZIP Export, and Bluetooth Intent API).
3. Enable **Health Connect** integration in Gadgetbridge so synced watch metrics automatically populate Android Health Connect for VitalDeck to read.
