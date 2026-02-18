# CharityAdmin

A small, self-contained Android administration app for managing beneficiaries, attendance (login/consume) and user records backed by:

- A Google Apps Script-based remote API (configured via BuildConfig.API_URL)
- Local Room database for beneficiaries and attendance log
- Firebase (Analytics, Storage, Firestore) for optional image upload / storage
- Jetpack Datastore for local counts and metrics

This README documents how the project is organized, how to build and run it, and pointers for common tasks.

---

## Quick facts

- ApplicationId: `com.darmasr.charity.administration`
- Package / namespace: `com.darmasr.charity`
- Minimum SDK: 24
- Target SDK: 34
- Compile SDK: 35
- Kotlin JVM target: 11
- AGP (Android Gradle Plugin): 8.7.3 (configured in `gradle/libs.versions.toml`)
- Hilt version: 2.51.1

The app version in `app/build.gradle.kts` is `versionName = "1.1"` and `versionCode = 2`.

---

## Features

- Scan QR codes to "Login" or "Consume" meals using Quickie (QR) scanner.
- Add beneficiaries with name, national ID, code and optional avatar (image picker + Firebase Storage).
- Local offline persistence using Room for beneficiaries and attendance logs.
- Counting and basic metrics stored in Jetpack Datastore (DataStore Preferences).
- Synchronization and remote calls implemented via Retrofit to a Google Apps Script endpoint.
- Dependency injection using Hilt.
- Image loading with Coil, image picking with `dhaval2404:imagepicker`, and logging with `LoggingInterceptor`.

---

## Project layout (high-level)

- `app/` - Android application module.
  - `src/main/java/com/darmasr/charity/`
    - `di/` - Hilt modules and DI wiring (`NetworkModule`, `BeneficiariesDBModule`, `RemoteApiModule`, `UpdateDataModule`).
    - `data/`
      - `local/` - Room database (`BeneficiariesDB`), DAOs, and `SharedPreferencesHandler` (DataStore wrapper).
      - `remote/` - Retrofit service interface (`RemoteConnectionAPI`) used for Google Sheet calls.
    - `repository/` - Repository implementations bridging local, remote and business logic (e.g. `GoogleSheetCallsImpl`, `LoginRepositoryImpl`).
    - `model/` - Data models and request/response classes.
    - `ui/`
      - `screens/` - Compose screens (`HomeScreen`, `AddUserScreen`, etc.).
      - `viewmodels/` - ViewModels (Hilt-enabled) coordinating UI events and repository calls.
      - `custom_compose/` - Reusable Compose UI components (dialogs, toolbar, progress UI).
    - `MainActivity.kt` - App entry point (Compose + Navigation host).
    - `MyApp.kt` - Application class annotated with `@HiltAndroidApp`.

---

## Architecture

The app follows a lightweight MVVM flow:

- UI (Jetpack Compose) -> ViewModel (Hilt-injected) -> Repository -> Data sources (Room, Retrofit) -> Remote API / Local DB
- DataStore is used to persist aggregated counters (meals, members, login/consumption stats).

Key libraries used:
- Hilt (DI)
- Retrofit + Gson (network)
- OkHttp + LoggingInterceptor (network logging)
- Room (local DB)
- Jetpack DataStore (preferences)
- Firebase (Analytics, Storage, Firestore) — optional, used for image upload in `AddUserScreen`.
- Coil (image loading)
- Quickie (QR scanning)
- ImagePicker (image selection & cropping)

---

## Configuration / Secrets

- API endpoint: The app embeds an `API_URL` string into `BuildConfig` via `app/build.gradle.kts`:

  buildConfigField(
    "String", "API_URL",
    "\"https://script.google.com/macros/s/AKfycbzVs1DKD2cEBogCrpWbgi6LvCgQGUbJ5_icAW4vWva06iCT6DQsnUKrRIvzVIkCmMn/\""
  )

  If you need to change the remote endpoint, edit `app/build.gradle.kts` or better surface it via a gradle property that is not committed to VCS.

- Firebase: `app/google-services.json` is present. If you replace the Firebase project, update this file accordingly.

- Signing: A keystore `CharityKeyStore.jks` and `CharityKeyStorePass.txt` appear in the repo root. These contain signing material — keep them secure and avoid committing real production keys. If this repository is public, consider removing these files and using environment-based secrets.

---

## Build & run (local)

Prerequisites

- JDK 11 (the project targets Java 11)
- Android Studio with a matching Gradle toolchain (project uses AGP 8.7.3; use the Gradle wrapper included)
- An Android device or emulator with API level >= 24

Basic steps

1. Open the project in Android Studio (recommended) or use the command line.
2. To build the debug APK from the command line:

```bash
./gradlew assembleDebug
```

3. To install the debug APK on a connected device:

```bash
./gradlew installDebug
```

4. To run from Android Studio: press Run (green ▶), choose a device/emulator.

Notes
- The project uses the Gradle version and plugin versions declared in `gradle/` and the Gradle wrapper — prefer using `./gradlew` so developers get the correct toolchain.
- If you change the keystore configuration for release builds, update the signing config in `app/build.gradle.kts` or provide `signingConfigs` via gradle properties.

---

## Common tasks

- Replace remote API: Update the `API_URL` buildConfigField or provide a safer mechanism (gradle properties, CI secrets).
- Update Firebase: replace `app/google-services.json` and sync Gradle.
- Clear attendance counters in DataStore: The app exposes `SharedPreferencesHandler.clearAttendanceCounts()` that sets counters to 0; you can call this from a temporary debug UI or via a small test function.

---

## Testing

- There are no dedicated unit tests checked in with this snapshot. You can add tests in `app/src/test` and `app/src/androidTest`.
- To run instrumentation tests (if present):

```bash
./gradlew connectedAndroidTest
```

---

## Troubleshooting

- Build errors about AGP/Kotlin mismatch: ensure your Android Studio and Gradle wrapper support the Kotlin and AGP versions in `gradle/libs.versions.toml`.
- Firebase runtime errors: ensure `google-services.json` matches your app package name and Firebase SDK BOM version.
- Crash while scanning QR: check camera permission is granted (`CAMERA`) and the device has a camera (the manifest requires camera feature).

---

## Useful commands

- Clean build: `./gradlew clean assembleDebug`
- Install debug APK: `./gradlew installDebug`
- Run lint (if configured): `./gradlew lint`

---

## Next steps & improvements

If you want to continue improving the project, here are suggestions:

- Extract `API_URL` into an uncommitted gradle property and add a sample `local.properties.sample` to avoid leaking endpoints.
- Add unit and instrumentation tests for core flows (login/consume, add user, repository sync).
- Improve error handling around network calls and show more contextual UI errors.
- Add CI checks to run lint and unit tests on push/PR.

---

## License & Attribution

This repository does not contain an explicit LICENSE file. Add a license (e.g., MIT) if you plan to open-source it.

---

If you want, I can also:
- Add a CONTRIBUTING.md and ISSUE_TEMPLATEs
- Add a developer convenience script to run the app on an emulator
- Move API configuration into an uncommitted properties file and wire it into Gradle (I can implement this change)
