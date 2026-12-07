# Pak Call Recorder

Privacy-first Android call recording management application built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM**, **Room**, **WorkManager**, **AndroidKeyStore AES-256-GCM encryption**, **Credential Manager**, and **Google Drive REST v3**.

## Key Features & Android Compliance

- **Device Capability Detection (`DeviceCapabilityDetector`)**: Inspects manufacturer, model, Android API level, runtime permissions, `CAPTURE_AUDIO_OUTPUT` privilege status, `AudioRecord` source probes (`VOICE_CALL`, `VOICE_COMMUNICATION`, `MIC`), and permitted WhatsApp package availability (`<queries>`).
- **Honest Recording Engine (`CallRecordingEngine` & `CallRecordingService`)**: Runs a `microphone` Foreground Service with a persistent visible recording notification. Monitors real amplitude/bytes during capture and explicitly reports `BlockedBySystem` / `Failed` if Android silences audio capture—never saving fake or empty recordings.
- **WhatsApp & VoIP Policy Compliance**: Does not use `AccessibilityService`, hidden APIs, root exploits, or access private WhatsApp databases. Provides a zero-permission Storage Access Framework (`OpenDocument`) flow to import, encrypt, organize, play, and back up permitted external audio files.
- **Encrypted Local Storage (`AudioCryptoManager`)**: Encrypts all recordings at rest inside app-private storage using chunked AES-256-GCM backed by `AndroidKeyStore`.
- **Google Account & Drive Backup (`GoogleAuthManager`, `GoogleDriveService`, `DriveBackupWorker`)**:
  - Uses Jetpack Credential Manager (`GetSignInWithGoogleOption` / `GetGoogleIdOption`) + Play Services `AuthorizationClient` with OAuth 2.0 scope `drive.file`.
  - Stores backups under `Pak Call Recorder / Recordings` with SHA-256 duplicate detection, Wi-Fi-only vs mobile data constraints, pause/resume/retry, selective upload, backup history, and explicit user confirmation before cloud deletion.

---

## Testing Instructions

### 1. Local JVM & Robolectric Tests
Run all Room, AES-256-GCM encryption, capability detector, and Compose UI tests without an emulator:

```bash
./gradlew :app:testDebugUnitTest
```

### 2. Real Device Audio & Call State Testing
Because emulators lack real cellular baseband audio routing, test call capture on a physical Android device:
1. Open **Dashboard** → tap **Enable & Consent** and accept the Informed Recording Consent dialog.
2. Grant `RECORD_AUDIO`, `READ_PHONE_STATE`, `READ_CALL_LOG` (optional), `READ_CONTACTS` (optional), and `POST_NOTIFICATIONS`.
3. Tap **Capability Card** on the Dashboard to inspect what your specific OEM/Android version permits (`VOICE_CALL`, `VOICE_COMMUNICATION`, or `MIC`).
4. Tap **Test Mic Capture** to verify end-to-end encrypted recording, live waveform telemetry, visible foreground notification, playback/seek, share, and SAF export.
5. Enable **Automatic Recording** in **Settings** and place/receive a test SIM call. On Android 10+ devices without system `CAPTURE_AUDIO_OUTPUT`, verify whether your OEM permits local mic capture or reports the OS block honestly.
6. In **Cloud Backup**, tap **Sign in with Google** → **Connect Drive**, then verify uploads appear in Google Drive under `Pak Call Recorder / Recordings`.

---

## APK Build Instructions

### Prerequisites
- Android Studio Ladybug / Meerkat+ (or JDK 17+)
- Android SDK 36 installed (`ANDROID_SDK_ROOT` configured)
- For Google Sign-In & Drive OAuth on your own signing certificate: register your package name (`com.aistudio.pakcallrecorder.pkrcdr`) and SHA-1 fingerprint (`keytool -list -v -keystore debug.keystore`) in Google Cloud Console under the OAuth client in `firebase-applet-config.json` (or pass `GOOGLE_OAUTH_CLIENT_ID` via environment variable).

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Build Release APK / App Bundle (AAB)
Configure signing environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) and run:
```bash
./gradlew :app:assembleRelease
# or for Google Play App Bundle:
./gradlew :app:bundleRelease
```
