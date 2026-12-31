# VitalDeck

**VitalDeck** is a privacy-first, **Kotlin Multiplatform (Compose Multiplatform)** health dashboard that unifies **Android Health Connect**, **Apple HealthKit**, and **Gadgetbridge** wearable synchronization behind a deeply customizable multi-tab interface inspired by **Garmin Connect**, **Apple Health**, and **Google Health**.

> **Download Android APK (2.9 MB, R8-optimized):** [VitalDeck-v1.3.2-alpha.apk](https://github.com/AfzalivE/vitaldeck/raw/main/releases/VitalDeck-v1.3.2-alpha.apk) (`minSdk 26` / Android 8.0+)

## Screenshots

| Garmin Performance (Athletic Grid) | Apple Health Clean (iOS Summary) | Google Health Focus (M3 Expressive) |
| :---: | :---: | :---: |
| ![Garmin Performance](docs/screenshots/01_garmin_performance_dark.png) | ![Apple Health Clean](docs/screenshots/02_apple_health_clean_light.png) | ![Google Health Focus](docs/screenshots/03_google_health_focus_dark.png) |

| AI Coach Brief (Gemini Nano 4 Fast) | AI Coach Chat & Memory | Metric Detail (D / W / M / 6M / Y / All) |
| :---: | :---: | :---: |
| ![AI Coach Brief](docs/screenshots/08_ai_coach_brief.png) | ![AI Coach Chat](docs/screenshots/09_ai_coach_chat.png) | ![Metric Detail History](docs/screenshots/07_metric_detail_history.png) |

| Onboarding (Health Connect) | Wearable Sync Hub | Custom Layout Edit Mode |
| :---: | :---: | :---: |
| ![Onboarding](docs/screenshots/06_onboarding_health_connect.png) | ![Wearable Sync Hub](docs/screenshots/05_gadgetbridge_sync_hub.png) | ![Custom Layout Edit Mode](docs/screenshots/04_custom_layout_edit_mode.png) |

---

## Highlights

- **On-Device AI Coach (Android AICore — Gemini Nano 4 Fast / Gemma 4 E2B)**
  - Integrates the official **ML Kit GenAI Prompt API 1.0.0** (`com.google.mlkit:genai-prompt:1.0.0`) targeting `ModelReleaseStage.PREVIEW` + `ModelPreference.FAST` (cascading safely to `STABLE` + `FAST`, default AICore Gemini Nano, and a pure KMP local cross-metric pattern engine on unsupported devices/iOS/Desktop).
  - **Non-Obvious Cross-Metric & Multi-Month Synthesis**: Detects Hidden Autonomic Strain (sleep vs HRV decoupling), Parasympathetic Supercompensation, REM Cycle Truncation, Slow-Wave Deficits, true **7d/28d Acute-to-Chronic Workload Ratio (ACWR)** spikes/sweet spots, **30d vs 90d HRV trajectory**, Evening Sympathetic Spillover, and Cardio-Respiratory Drift — generating a concrete **"How to Take Today"** protocol plus a live **"How's the Day Going So Far?"** intraday check-in.
  - **Interactive Feedback & Persistent Coach Memory**: Multi-turn streaming chat that automatically captures soreness, schedule constraints, and goals (`Today:` / `Goal:` chips), lets you pick Coaching Tone (`Balanced` / `Performance` / `Recovery-First`), and regenerates Today's Brief on demand.

- **Cross-Platform Health Telemetry & Background All-Time History Archive**
  - **Android (Health Connect SDK 1.1.0)**: Declares and requests both `READ_HEALTH_DATA_HISTORY` and `READ_HEALTH_DATA_IN_BACKGROUND`. An expedited **WorkManager** foreground service (`dataSync`) automatically imports up to 10 years of Health Connect history in 180-day chunks into a persistent atomic on-device archive (`vitaldeck_history_archive_v1.json`) with live progress in the **Android notification shade** and a **Home screen pill**, followed by periodic 6-hour incremental delta syncs via Health Connect's **`ChangesToken` API** — delivering instant (<2 ms) `W / M / 6M / Y / All` charts and feeding 30d/90d/All-Time baselines into the AI Coach.
  - **iOS (Apple HealthKit)**: Native Kotlin/Native `platform.HealthKit` (`HKHealthStore`) bridge querying cumulative stats, quantity samples, sleep stages (`HKCategoryValueSleepAnalysis`), and `HKWorkout` sessions.
  - **On-Device Insights Engine**: Pure KMP scoring engine computing Garmin-style **Training Readiness** & **Body Battery**, Apple-style **Activity Rings**, and Google Health-style **Cardio Load** target zones locally with zero cloud servers.
  - **Opt-In Demo Mode**: Fresh installs guide you straight into connecting Health Connect / HealthKit without fake telemetry; Demo Mode can be toggled anytime from Settings.

- **Three Distinct Layout Architectures + Deep Customization**
  - **Garmin Performance**: Compact athletic header, tracked `IN FOCUS` hero card with top accent bar, dense 2-column `AT A GLANCE` hairline-bordered telemetry grid, and docked bottom nav with a sharp top-edge active indicator bar.
  - **Apple Health Clean**: Authentic iOS `34sp` large display title with uppercase date kicker, single-column full-width `Pinned` & `Highlights` inset card stack, bare colored category headers with `>` disclosure chevrons, and classic borderless iOS bottom tab bar.
  - **Google Health Focus**: Expressive Material 3 top bar, clickable 3-stat quick-glance tonal strip (`Steps` / `Readiness` / `Sleep`), `28dp` borderless tinted `Today's Focus` hero + spacious tonal cards, and Material 3 NavigationBar with a wide `64×32dp` active pill.
  - **Full Layout Customizer**:
    - Create, rename, pick icons for, duplicate, reorder, and delete **custom user-defined dashboard tabs/pages**.
    - Reorder widgets, cycle card sizes (**Compact**, **Half**, **Wide**, **Hero**), remove or add from 14 modular health & device widgets, and toggle Light / Dark / System theme.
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
