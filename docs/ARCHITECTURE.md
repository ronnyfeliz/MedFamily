# MedFamilyApp v1.0.1 — Architecture Overview / Resumen de Arquitectura

[🇺🇸 English](../README.md) | [🇪🇸 Español](../README.es.md)

![MedFamilyApp v1.0.1 Android Architecture](assets/architecture-v1.0.1.png)

## Current Implementation (`v1.0.1` · Android Only)

MedFamilyApp `v1.0.1` (`com.feliz.medfamilia`, `versionCode 2`, `commit a7e1187`) is a **single-module Android application (`:app`)** written in Kotlin `2.2.10` with Jetpack Compose, Material 3, manual ViewModel factories (no Hilt), and Firebase (Spark plan).

### Verified Codebase Metrics (`a7e1187`)

| Layer / Folder | Files | LOC | Key Responsibilities |
| --- | ---: | ---: | --- |
| `MainActivity.kt`, `MedFamiliaApplication.kt` | 2 | 1,506 | Entry point, `NavHost` (`62` routes), deep links, channel initialization |
| `ui/screens/` | 48 | 47,411 | Full Compose screens (Home, Treatments, Stock, Shopping, Chat, Reports, Family, Settings, Audit, Legal) |
| `ui/components/` | 57 | 42,088 | `core` (35), `chat` (11), `designsystem` (6), `help` (3), `notes` (2) |
| `ui/viewmodel/` | 11 | 8,207 | `StateFlow` UI state holders with manual factories |
| `ui/theme/` | 6 | 872 | *Clinical Serenity* palette, typography, dark/light/system theme |
| `util/` | 99 | 42,710 | Policies, planners, parsers (`AuditLogParser`, `ShoppingScopePolicy`), Etapa 2 notification engine, 11 PDF/Canvas/MediaStore/FileProvider exporters, workers |
| `data/repository/` | 7 | 17,730 | `FirebaseRepository`, `ChatRepository`, `NoteRepository`, `TherapyRepository`, `MedicalSupplyRepository`, `TrashRepository`, `FeedbackRepository` |
| `data/model/` + `data/legal/` | 15 | 3,354 | 14 domain models + `InnovatechLegalContent.kt` |
| `domain/dosing/` | 1 | 232 | `DoseScheduleResolver.kt` |
| `service/` + `receiver/` | 3 | 607 | `MedicationForegroundService`, `BootCompletedReceiver`, `AlarmReceiver`, `ChatNotificationActionReceiver` |
| **Total main Kotlin** | **249** | **164,717** | **Android `:app` module** |

### Production Backend (`Firebase Spark Plan`)

- **Firebase Auth & Cloud Firestore (`firebase-bom 32.7.0`):** `48` collections, `2` composite indexes, strict `familyId` isolation, `medication_scope_locks`, transactional `medication_log` creation (`saveLogsIfAbsent`).
- **Live `firestore.rules`:** `3,375` lines, synced byte-for-byte with production ruleset `613e9e95-0ddb-4a3c-a4fe-4571c8c15f72` (SHA-256 `D11037FAD02C7F1335D996D3386D87A948228C93BC4C9673372AFEEDE67D5D46`).
- **Cloud Functions (`functions/`):** `7` JS files (`4` exports: `enforceFamilyChatSchedules`, `cleanupExpiredPresenceSessions`, `loginSecurityGate`, `purgeExpiredTrashDaily`) exist in the repository for reference and unit testing, **but are NOT deployed** in production on the free Spark plan.
- **FCM Push:** `firebase-messaging-ktx` is declared in Gradle, but there is **no server-side FCM push** when Android fully terminates the process. Live family alerts rely on `FamilyMedicationNotifier` while the app is active or alive in background.

### Planned Future Platforms (NOT Implemented in `v1.0.1`)

- **Linux desktop** (future KMP/CMP JVM — `DEB`, `AppImage`, `Flatpak`, `systemd --user`, D-Bus).
- **Windows desktop** (future KMP/CMP JVM — `MSI`, `EXE`, portable ZIP, Task Scheduler, Toast Notifications).
- **Web clinical app** (future PWA/SPA or Kotlin/Wasm — distinct from the current informational website `https://medfamily-app.netlify.app/`).
- **macOS / iOS:** outside current scope.

Static portability analysis over all `249` Kotlin files (`164,717` LOC): **`15.2 %` direct reusable** (`82` files / `25,082` LOC), **`72.0 %` adaptable** (`138` files / `118,536` LOC), and **`12.8 %` platform-specific rebuild** (`29` files / `21,099` LOC).
