# NEGM CONNECT — Unified Android Communication Platform

NEGM CONNECT is a native Android communication hub built with **Kotlin**, **Jetpack Compose (Material 3)**, **Android Telecom APIs**, **CameraX**, **Real-Time PCM Voice DSP**, **AES-256-GCM Encrypted Messaging**, **Firebase (Firestore, Auth, AI Logic, App Check)**, a **Node.js WebSocket Signaling Backend**, and an **Admin Web Control Center**.

## Architecture
- `app/`: Native Android client (`minSdk 24`, `targetSdk 36`, `compileSdk 36`)
  - `telecom/`: `NegmInCallService`, `NegmCallScreeningService`, `InCallActivity`, `TelecomHelper` (`RoleManager`, Dual-SIM `PhoneAccountHandle`), `DeviceContactsAndLogsReader` (`ContactsContract`, `CallLog`, DTMF `ToneGenerator`)
  - `callerid/`: Verified `CallerIdEngine` (Contacts, Whitelist/Blacklist, Verified Directory, Behavioral Pattern Analyzer; never fabricates personal names)
  - `voip/`: `NegmVoiceDspEngine` (real-time 16-bit PCM DSP: Deep, Robot, Radio, Echo, Studio, Pitch, Noise Reduction, Voice Enhancement), `SignalingClient` (OkHttp WebSocket + STUN/TURN), `NegmVoipConnectionService` & `VoipCallForegroundService`
  - `ai/`: `NegmAiRepository` powered by Firebase AI Logic (`gemini-4-hydrogen` + `gemini-3.5-flash-lite` failover)
  - `core/`: `NegmCryptoEngine` (AES-256-GCM), `FirebaseSafe` (graceful local fallback when `google-services.json` is absent), `UserPreferences` (DataStore)
- `backend/`: Express + WebSocket (`ws`) signaling server, rate limiter, error monitor, and RBAC-protected Admin API
- `admin-dashboard/`: Standalone Admin Web Console (bilingual AR/EN)
- `.github/workflows/build-apk.yml`: Automated APK CI/CD publishing to Artifacts and GitHub Releases

## Platform Notes & Android Constraints
- **Voice Changer Scope**: Real-time voice modulation runs exclusively on NEGM CONNECT VoIP calls. Android restricts third-party apps from altering raw uplink audio on standard cellular SIM calls.
- **Firebase Optionality on GitHub**: `FirebaseSafe` checks `FirebaseApp.getApps(context)` and resolves `default_web_client_id` / `firestore_database_id` dynamically via `resources.getIdentifier(...)`. Builds without `google-services.json` compile and launch in Local Telecom Mode without crashing.

## Build & Installation
1. Copy `.env.example` to `.env` if needed.
2. Debug APK: `gradle :app:assembleDebug` -> `app/build/outputs/apk/debug/app-debug.apk`.
3. Release APK signing: configure `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` as CI/environment secrets (never commit passwords or keystores to Git).
4. Run unit & Robolectric tests: `gradle :app:testDebugUnitTest`.
