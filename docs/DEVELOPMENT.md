# MedFamilyApp — Development History & Build Guide / Historia de Desarrollo y Compilación

[🇺🇸 English](../README.md) | [🇪🇸 Español](../README.es.md)

![MedFamilyApp v1.0.0 vs v1.0.1 Growth](assets/evolution-v1.0.1-en.png)

## Release Evolution (`v1.0.0` → `v1.0.1`)

- **`v1.0.0` (May–June 2026):** 5 initial development phases delivering the core Android MVP (`40` Kotlin files, `9,595` LOC, `17` screens, `1` repo, `1` test file, 5 debug APKs).
- **`v1.0.1` (December 2026 — Major Development Update, `commit a7e1187`):** Comprehensive expansion into a full medical organization suite (`249` Kotlin files, `164,717` LOC, `48` screens, `57` UI components, `7` repos, `85` JVM test suites / **`498/498` passing**, 5 complete languages with `5,310` strings each, 5 signed multi-ABI release APKs).

### Key `v1.0.1` Engineering Milestones

- Family Chat, Therapies & Payments, Appointments, Medical Directory, Shopping List & History, Notes & Unified Trash, Report Center (PDF/PNG/JSON/TXT), Audit Log Viewer (`AuditLogParser`), and Legal Center.
- Centralized Inventory with combinable filters, associated treatments view, reversible Personal ↔ Family ↔ Personal conversions, and `ShoppingScopePolicy`.
- **Etapa 2** exact 4-slot dose alarms (`ANTES`, `HORA`, `PRE_CLOSE`, `POST_CLOSE`), immutable `*_novib` vibration channels (`CHANNEL_VERSION = 5`), midnight-crossing Quiet Hours, `PeriodicReminderWorker`, `ReminderRescheduleWorker`, 6 s remote resolution check, and `FamilyMedicationNotifier`.
- Transactional `saveLogsIfAbsent` preventing concurrent daily-log duplicates/overwrites across devices.
- Global dark mode audit, `ThemeModeSelector`, `SettingsChoiceBottomSheet`, and full 5-locale translation parity.

## Local Build & Verification

### Requirements

- Android Studio compatible with **AGP `9.2.1`**, **Kotlin `2.2.10`**, **Gradle `9.4.1`**
- **JDK 11** (`jvmToolchain(11)`)
- **Android SDK 35**
- Optional: **Node.js** for Firestore rules emulator tests in `tests/firestore-rules/`

### Required Local Files (gitignored — NEVER commit!)

1. **`local.properties`:**
   ```properties
   sdk.dir=PATH_TO_ANDROID_SDK
   FEEDBACK_APP_KEY=YOUR_LOCAL_FEEDBACK_KEY
   # Optional release signing (or pass via environment variables):
   # MEDFAMILY_RELEASE_STORE_FILE=PATH_TO_OUTSIDE_KEYSTORE.jks
   # MEDFAMILY_RELEASE_STORE_PASSWORD=***
   # MEDFAMILY_RELEASE_KEY_ALIAS=medfamily
   # MEDFAMILY_RELEASE_KEY_PASSWORD=***
   ```
2. **`app/google-services.json`:** Download from Firebase Console for `com.feliz.medfamilia` and register the SHA-1 / SHA-256 fingerprints of your signing key for Google Sign-In.

### Commands (Windows PowerShell)

```powershell
# Run JVM unit tests (verified: 85 suites, 498/498 passing)
.\gradlew.bat :app:testDebugUnitTest --no-daemon --no-parallel

# Build Debug APK
.\gradlew.bat :app:assembleDebug --no-daemon --no-parallel

# Build Release multi-ABI APKs (signed when release env/properties are set)
.\gradlew.bat :app:assembleRelease --no-daemon --no-parallel

# Run Firestore rules emulator tests
cd tests\firestore-rules
npm install
npm test
```

> **Note:** Always verify the live published ruleset before running `firebase deploy --only firestore:rules`. Production currently runs on Firebase **Spark** (free plan) without deployed Cloud Functions.
