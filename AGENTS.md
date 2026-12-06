# AGENTS.md — WiFi Pulse (`com.wifipulse.analyzer`)

Guide for AI coding agents working in this repository.

---

## 1. Project Overview & Tech Stack

**WiFi Pulse** is a native Android Wi-Fi channel & signal analyzer supporting **2.4 GHz / 5 GHz / 6 GHz** (FCC channel tables), parabolic channel overlap visualization, smart channel scoring, 1 Hz real-time connected signal stability monitoring, and in-app i18n (Traditional Chinese & English).

| Layer | Technology / Version |
|---|---|
| Platform | Native Android — **Kotlin + Jetpack Compose** (do not migrate to cross-platform frameworks) |
| Design System | **Material 3 Expressive (M3E)** (`material3:1.5.0`, `MaterialExpressiveTheme`, `MotionScheme.expressive()`) |
| Build Toolchain | AGP `9.1.0`, Gradle `9.3.1`, Kotlin `2.3.21`, Compose BOM `2026.12.00`, JDK 17 |
| Android SDK | `compileSdk = 37`, `targetSdk = 36` (Google Play 2026 requirement), `minSdk = 26` |
| Version Catalog | `gradle/libs.versions.toml` |

---

## 2. Repository Structure

```text
app/src/main/
├── AndroidManifest.xml
├── java/com/wifipulse/analyzer/
│   ├── MainActivity.kt                  # Edge-to-edge host + runtime permissions
│   ├── model/
│   │   ├── WifiBand.kt                  # 2.4 / 5 / 6 GHz FCC channel tables, DFS & PSC definitions
│   │   └── WifiModels.kt                # AP, CurrentConnectionInfo, ChannelRating, SignalStabilityMetrics
│   ├── domain/
│   │   └── ChannelAnalyzer.kt           # Pure Kotlin channel overlap & 0-100 scoring engine (no Android imports)
│   ├── data/
│   │   └── WifiScannerRepository.kt     # WifiManager / ConnectivityManager + Demo Mode generator
│   └── ui/
│       ├── WifiAnalyzerViewModel.kt     # StateFlow, 1 Hz live RSSI loop, 8s scan loop, language preference
│       ├── WifiPulseApp.kt              # Root scaffold, M3E top header, language dropdown, floating nav dock
│       ├── i18n/AppLanguage.kt          # Follow System / zh-TW / en manager + zero-restart CompositionLocalProvider
│       ├── theme/Theme.kt               # M3E color schemes, typography & SignalColors
│       ├── components/
│       │   ├── ExpressiveComponents.kt  # Band switcher, floating pill nav bar, permission card
│       │   ├── ChannelGraphCanvas.kt    # Parabolic channel overlap chart (Canvas)
│       │   └── SignalTrendCanvas.kt     # Rolling 60s dBm trend chart (Canvas)
│       └── screens/
│           ├── ChannelGraphScreen.kt
│           ├── RecommendationsScreen.kt
│           ├── SignalTrendScreen.kt     # Includes 1 Hz SignalStabilityCard
│           └── ApListScreen.kt          # Current connection card + searchable/sortable AP list
└── res/
    ├── values/strings.xml               # Default language: English
    └── values-b+zh+Hant/strings.xml     # Traditional Chinese (zh-TW / zh-HK / zh-MO)

app/src/test/java/com/wifipulse/analyzer/
└── ChannelAnalyzerTest.kt               # JUnit 4 unit tests for channel scoring

.github/workflows/
├── ci.yml                               # Push/PR on main -> unit tests + debug APK artifact
└── release.yml                          # Push on release / manual -> signed AAB & APK + GitHub Release
```

---

## 3. Build, Test & Emulator Commands

Always ensure JDK 17 and `ANDROID_HOME` are exported in non-login shells (macOS Apple Silicon):

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
```

Common tasks:

```bash
# Run unit tests + build debug APK (required before every commit)
./gradlew testDebugUnitTest assembleDebug

# Build signed release APK & AAB (requires local keystore.properties & app/upload-keystore.jks)
./gradlew bundleRelease assembleRelease

# Install and launch on running emulator (AVD: WifiPulse_Pixel)
"$ANDROID_HOME/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
"$ANDROID_HOME/platform-tools/adb" shell am force-stop com.wifipulse.analyzer.debug
"$ANDROID_HOME/platform-tools/adb" shell am start -n com.wifipulse.analyzer.debug/com.wifipulse.analyzer.MainActivity
```

---

## 4. Coding & Design Conventions

### Material 3 Expressive & Compose Layout
- Keep the **M3E** visual language (`MaterialExpressiveTheme`, expressive rounded containers, spring animations, floating pill nav bar).
- **Prevent text crushing in `Row`s**: Whenever a `Row` has variable-length text on the left and a score/dBm/badge on the right, give the left container `Modifier.weight(1f)` and put `maxLines = 1, softWrap = false` on the right-side metric/badge.
- Use `Icons.AutoMirrored.Rounded.*` where applicable to keep Kotlin compilation at **0 warnings**.
- Keep `domain/ChannelAnalyzer.kt` pure Kotlin (zero `android.*` imports) so unit tests run fast on JVM without Robolectric.

### Internationalization (i18n)
- **No hardcoded user-facing strings** in Composables; always use `stringResource(R.string.xxx)` or the localized extensions in `ui/i18n/AppLanguage.kt`.
- Keep both `res/values/strings.xml` (English) and `res/values-b+zh+Hant/strings.xml` (Traditional Chinese) in sync whenever adding or editing strings.
- **Important**: Always use `values-b+zh+Hant` (not `values-zh`) for Traditional Chinese; on Android 7+, `values-zh` is treated as Simplified (`zh-Hans`) and causes `zh-Hant-TW` to fall back to English.
- Language switching uses `ProvideAppLanguage` (`LocalContext`, `LocalConfiguration`, `LocalResources` + `LocaleList`) so changes take effect immediately without restarting the Activity or losing 60s signal history.

### Wi-Fi Scanning & Demo Mode
- Respect Android's Wi-Fi scan throttling (4 scans / 2 min on Android 9+) for full-band `WifiManager.startScan()`.
- Poll the currently connected network's RSSI at **1 Hz** via `ConnectivityManager` / `WifiInfo` (unthrottled) to power the real-time Signal Stability analytics.
- Every new screen or metric must work seamlessly in **Demo Mode** so it can be verified on emulators or devices without 6 GHz hardware.

### AGP 9 / Gradle Constraints
- AGP `9.1.0` includes built-in Kotlin Android support: **do not** add the legacy `org.jetbrains.kotlin.android` plugin or `kotlinOptions { ... }` block.
- `material3:1.5.0` requires `compileSdk = 37` and `AGP >= 9.1.0`; do not downgrade `compileSdk`.

---

## 5. Git Workflow, CI/CD & Security Rules

### Branches & Releases
- `main`: active development branch; pushes/PRs trigger `.github/workflows/ci.yml`.
- `release`: production branch; pushes trigger `.github/workflows/release.yml`, which runs unit tests, signs AAB/APK from GitHub Secrets, and automatically publishes a GitHub Release (`v<versionName>`).
- To cut a release:
  1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
  2. Run `./gradlew testDebugUnitTest assembleDebug` and verify zero errors/warnings.
  3. Commit and push to `main`.
  4. Fast-forward merge `main` into `release` and push `origin release`, then switch back to `main`.

### GitHub Actions & Secrets Hygiene
- **Never commit** `keystore.properties`, `*.jks`, `*.keystore`, `local.properties`, or Play Store service account JSON files.
- **Never reference `secrets.*` directly inside a step-level `if:`** in `.github/workflows/*.yml` (GitHub Actions rejects the workflow file). Always pass secrets into a step's `env:` and emit a boolean flag to `$GITHUB_OUTPUT`.
