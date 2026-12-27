<div align="center">

<p>
  <a href="README.md"><strong>🇺🇸 English</strong></a> &nbsp;|&nbsp;
  <a href="README.es.md">🇪🇸 Español</a>
</p>

<img src="docs/assets/medfamily-banner.png" alt="MedFamilyApp Official Banner" width="100%" />

<br />

<img src="docs/assets/medfamily-logo.png" alt="MedFamilyApp Logo" width="110" />

# MedFamilyApp

**Collaborative family medical management, treatment tracking, and centralized medication inventory — built for Android.**

[![Version](https://img.shields.io/badge/Version-1.0.1%20(build%202)-0054A6?style=for-the-badge)](https://github.com/ronnyfeliz/MedFamily/releases/tag/v1.0.1)
[![Platform](https://img.shields.io/badge/Platform-Android%208.0%E2%80%9315%20(API%2026%E2%80%9335)-00A884?style=for-the-badge&logo=android&logoColor=white)](docs/INSTALLATION.md)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](docs/ARCHITECTURE.md)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](docs/ARCHITECTURE.md)
[![Languages](https://img.shields.io/badge/Languages-5%20(EN%20%7C%20ES%20%7C%20FR%20%7C%20IT%20%7C%20PT)-008FE8?style=for-the-badge)](#key-features)
[![Tests](https://img.shields.io/badge/JVM%20Tests-498%2F498%20Passing-10B981?style=for-the-badge)](docs/DEVELOPMENT.md)
[![License](https://img.shields.io/badge/License-All%20Rights%20Reserved-405570?style=for-the-badge)](LICENSE)

<p>
  <a href="https://medfamily-app.netlify.app/"><strong>🌐 Official Website</strong></a> &nbsp;·&nbsp;
  <a href="https://github.com/ronnyfeliz/MedFamily/releases/tag/v1.0.1"><strong>⬇️ Download v1.0.1</strong></a> &nbsp;·&nbsp;
  <a href="docs/INSTALLATION.md"><strong>Installation Guide</strong></a> &nbsp;·&nbsp;
  <a href="docs/ARCHITECTURE.md"><strong>Architecture</strong></a> &nbsp;·&nbsp;
  <a href="docs/DEVELOPMENT.md"><strong>Development</strong></a> &nbsp;·&nbsp;
  <a href="docs/PRIVACY.md"><strong>Privacy</strong></a>
</p>

</div>

> **Health & Scope Disclaimer:** MedFamilyApp is a family organizational and medication-tracking support tool developed by **Innovatech**. It is **not** a certified medical device, does **not** diagnose or prescribe, does **not** integrate with institutional healthcare systems, and does **not** replace advice from qualified healthcare professionals.

---

## Table of Contents

- [About MedFamilyApp](#about-medfamilyapp)
- [What Does MedFamilyApp Do?](#what-does-medfamilyapp-do)
- [The Problem MedFamilyApp Addresses](#the-problem-medfamilyapp-addresses)
- [Target Audience](#target-audience)
- [Project Objectives](#project-objectives)
- [Key Features & Screenshots](#key-features--screenshots)
- [Development History & Project Evolution](#development-history--project-evolution)
- [What's New in v1.0.1](#whats-new-in-v101)
- [Technical Architecture & Technologies](#technical-architecture--technologies)
- [Minimum System Requirements](#minimum-system-requirements)
- [Download & Installation](#download--installation)
- [Official Website & Useful Links](#official-website--useful-links)
- [Innovatech Credits & Attribution](#innovatech-credits--attribution)
- [Copyright and Intellectual Property](#copyright-and-intellectual-property)
- [Privacy Policy and Data Protection](#privacy-policy-and-data-protection)
- [FAQ, Troubleshooting & Known Issues](#faq-troubleshooting--known-issues)
- [Contact & Support](#contact--support)

---

## About MedFamilyApp

**MedFamilyApp** (`com.feliz.medfamilia`) is a collaborative Android application that helps individuals, families, and caregivers organize daily medication schedules, complex treatments, centralized medication inventory, shopping lists, therapies, medical appointments, notes, reports, and real-time family communication within a single portable platform.

Each family member signs in with **their own personal account**—without sharing passwords—and interacts with shared family data according to granular roles (`admin`, `cuidador`, `readonly`) enforced directly by **Cloud Firestore security rules**.

Version **1.0.1** consolidates MedFamilyApp as a **comprehensive portable medical organization suite** for Android phones, tablets, and compatible emulators. **Linux, Windows, and a full Web application are planned for future versions** and are **not** included in v1.0.1.

---

## What Does MedFamilyApp Do?

Every module documented below is verified in the `v1.0.1` source code (`commit a7e1187`):

| Functional Category | Verified Capabilities & Practical Value |
| --- | --- |
| **Medications & Centralized Stock** | Maintains a single centralized inventory record per medication, independent of specific treatments. Tracks quantities, minimums, alerts, movements, reversible personal/family visibility, associated treatments, and combinable live filters (name, category, availability, visibility, treatment). |
| **Treatments & Dosing Plans** | Supports fixed, progressive, intermittent, custom calendar, PRN, and phased treatments. Unifies administration plans with daily dose tracking (`DailyTreatmentDosePlanner`), records on-time/late/missed/skipped/reversed doses, preserves history, and handles concurrent family writes safely. |
| **Patients, Therapies & Appointments** | Organizes multi-family patient profiles with strict `familyId` isolation, therapy sessions, payment/reversion logs, therapy calendars, and medical appointment scheduling with reminders. |
| **Shopping List & Replenishment** | Connects low-stock alerts to pending shopping items with real-unit replenishment autocomplete and `ShoppingScopePolicy` validation so family purchases never accidentally alter private personal stock. |
| **Exact Notifications & Quiet Hours** | Schedules **4 exact reminders per dose** (before dose, at exact time, before dosing-window close, and after window close marked *"unregistered"*), supports daily rescheduling, real vibration toggle channels (`*_novib`), midnight-crossing quiet hours (silencing only non-critical notices), reminder frequency, and live family event alerts while active. |
| **Family Chat & Coordination** | Real-time messaging per family with replies, reactions, scheduled messages, presence, media gallery/video playback (Coil + Media3), backgrounds, emoji picker, system events, and chat export. |
| **Reports, Notes, Trash & Directory** | Generates structured **PDF, PNG, JSON, and TXT** reports with official branding, scheduled report tracking, categorized personal/treatment/chat notes, unified trash with automatic purge, and a medical directory (doctors, facilities, pharmacies) with quick call/WhatsApp/Telegram/email/maps actions. |
| **Security, Governance & Audit** | Individual email/Google authentication, email verification, `zxcvbn` password strength checks, rate-limited login protection, granular family permission matrix, succession rules, defensive Audit Log viewer (`AuditLogParser`), and in-app Legal Center. |

---

## The Problem MedFamilyApp Addresses

Managing ongoing care inside a family frequently breaks down due to everyday organizational gaps:

- **Fragmented medical information:** Prescriptions, schedules, doctor contacts, notes, and stock quantities often live scattered across paper notes, messaging threads, and different phones.
- **Lack of caregiver coordination:** When multiple relatives care for a child, older adult, or chronic patient, it is easy to lose track of *who* already gave a dose, whether stock ran out, or when the next dose window closes.
- **Medication inventory confusion:** Without a centralized inventory separated from individual treatments, families face duplicate entries, accidental stock overwrites, or lost medication associations when sharing/unsharing treatments.
- **Unreliable reminders:** Basic alarm apps ignore dosing windows, cross-midnight schedules, device reboots, time-zone shifts, or whether another caregiver already logged the dose.
- **Device portability limits:** Caregivers use varied Android hardware (modern 64-bit phones, older 32-bit devices, tablets, and emulators) and prefer different languages and light/dark themes.

MedFamilyApp addresses these needs by combining real-time collaborative tracking, strict scope/permission isolation, dose-window-aware reminders, and multi-architecture Android packaging inside one cohesive interface.

---

## Target Audience

- **Intended users:**
  - **Individuals** managing personal medications, prescriptions, appointments, and stock.
  - **Families** coordinating treatments across multiple relatives with individual accounts.
  - **Caregivers** logging daily administrations, monitoring adherence, and checking stock or doctor contacts.
- **Important distinction:** MedFamilyApp is designed for **personal and family organization**. It is **not** positioned or certified as an Electronic Health Record (EHR) system, hospital platform, diagnostic tool, or institutional healthcare service.

---

## Project Objectives

1. **Centralize** treatments, medications, inventory, appointments, therapies, notes, and family coordination in one app.
2. **Preserve data integrity** through deterministic daily dose logs, reversible treatment scope conversions, and strict `familyId` isolation.
3. **Improve reminder reliability** with exact dose-window notifications, reboot/time-zone recovery, and remote-resolution checks before alerting.
4. **Simplify everyday usability** with responsive Material 3 screens, dark/light/system themes, unified settings sheets, and 5 complete languages.
5. **Deliver broad Android portability** via verified builds for `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, and `universal`.
6. **Support sustainable evolution** with comprehensive unit/rules testing and clean architectural documentation.

---

## Key Features & Screenshots

- **Full Light, Dark & System theme** with live preview cards (`ThemeModeSelector`), audited globally for text contrast.
- **5 complete languages** (`5,310` localized strings each): English, Spanish (`es` + `es-rUS`), French, Italian, and Portuguese.
- **Responsive Android layout** (`BoxWithConstraints` + `NavigationRail` across 22 UI files) adapting to phones and tablets.
- **Unified Settings sheets** (`SettingsChoiceBottomSheet`) for time format, notification method, reminder frequency, lead time, and preferences.
- **Resilient Audit Log viewer** (`AuditLogParser`) tolerating legacy malformed records with loading/empty/retry states.
- **Real-time family activity monitor** (`FamilyMedicationNotifier`) paired with **4-slot Etapa 2 exact dose alarms**.

<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/01-home.jpg" alt="Daily Dashboard" width="180" /><br /><sub><strong>Daily Dashboard</strong></sub></td>
    <td align="center"><img src="docs/assets/screenshots/02-treatments.jpg" alt="Treatments & Doses" width="180" /><br /><sub><strong>Treatments & Doses</strong></sub></td>
    <td align="center"><img src="docs/assets/screenshots/03-inventory.jpg" alt="Centralized Stock & Filters" width="180" /><br /><sub><strong>Inventory & Filters</strong></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/04-family.jpg" alt="Family & Roles" width="180" /><br /><sub><strong>Family & Roles</strong></sub></td>
    <td align="center"><img src="docs/assets/screenshots/05-chat.jpg" alt="Family Chat" width="180" /><br /><sub><strong>Family Chat</strong></sub></td>
    <td align="center"><img src="docs/assets/screenshots/06-settings.jpg" alt="Settings & Appearance" width="180" /><br /><sub><strong>Settings & Appearance</strong></sub></td>
  </tr>
</table>

<sub>Real screenshots captured from MedFamilyApp v1.0.1 in Dark Mode.</sub>

---

## Development History & Project Evolution

### Initial Version (`v1.0.0` — May–June 2026)

`v1.0.0` established the core family adherence MVP across five documented development phases:

1. **Phase 1 — MVP (May 31, 2026):** Email authentication, Admin/Caregiver roles, daily dose tracking, custom notification sounds, persistent foreground service, basic stock, and MVVM + Compose foundation.
2. **Phase 2 — Family System (June 1, 2026):** `families` / `members` collections, 6-character invite codes, `familyId` migration, and Firestore security rules.
3. **Phase 3 — Stabilization (June 2, 2026):** Fixed coroutine startup race conditions, intermittent `familyId` loss, StrictMode violations, and MediaPlayer memory leaks.
4. **Phase 4 — Robustness (June 2, 2026):** BootReceiver alarm recovery, Android 12+ notification permissions, Firestore N+1 query optimizations, selective offline handling, and midnight-crossing windows.
5. **Phase 5 — Critical Fix (June 6, 2026):** Eliminated persistent `familyId` loss when editing family medications by switching destructive writes to safe merges.

### Evolution from `v1.0.0` to `v1.0.1` (Major Development Update — December 2026)

`v1.0.1` is **not** a minor bug-fix release. It evolved into a comprehensive, multi-module medical organization suite incorporating numerous capabilities that expanded well beyond the original MVP plan—including Family Chat, Therapies, Medical Directory, Shopping List, Notes & Trash, Legal Center, 5 full languages, Audit Log resilience, Dark Mode overhaul, Etapa 2 exact 4-slot alarms, and signed multi-ABI release packaging.

<div align="center">
  <img src="docs/assets/evolution-v1.0.1-en.png" alt="MedFamilyApp v1.0.0 vs v1.0.1 Scale Transformation" width="100%" />
</div>

| Area | Initial Version (`v1.0.0`) | Release Version (`v1.0.1` · `a7e1187`) |
| --- | --- | --- |
| **Functional scope** | Core medication & family adherence MVP | Full medical suite: stock, shopping, therapies, appointments, chat, notes, trash, reports, directory, audit, legal |
| **Kotlin codebase** | `40` files (`9,595` LOC) | **`249` files (`164,717` LOC)** — `17.2x` growth |
| **Screens / UI components** | `17` screens · `1` component | **`48` screens · `62` routes · `57` reusable components** |
| **Data & architecture** | `1` repo · `4` VMs · `3` models | **`7` repos · `11` VMs · `14` models · `99` util files** |
| **Automated tests** | `1` test file | **`85` JVM suites · `498/498` passing** (`0` failures/errors) |
| **User interface & theme** | Base Material 3 interface | Audited **Light/Dark/System** mode, `ThemeModeSelector`, `SettingsChoiceBottomSheet`, **Clinical Serenity** DS |
| **Localization** | Initial single/base strings | **5 complete languages** (`5,310` strings each: EN, ES + es-rUS, FR, IT, PT) |
| **Security & Firestore** | Initial family rules | **`3,375`-line live ruleset** (`48` collections), transactional `medication_log`, `medication_scope_locks`, `ShoppingScopePolicy` |
| **Android portability** | `5` **debug** APKs (`~26.8 MB`) | **`5` signed release APKs** (`40.5–40.6 MB`, v2/v3, **16 KB page aligned**) |

---

## What's New in v1.0.1

- **New Modules:** Family Chat (with media/video, reactions, polls, scheduled messages), Therapies & Payments, Medical Appointments, Medical Directory, Shopping List & History, Notes & Unified Trash, Report Center (PDF/PNG/JSON/TXT), Audit Log Viewer, and In-App Legal Center.
- **New Features:** Combinable centralized Inventory filters (with horizontal scrollable chip row), associated treatments viewer inside medication editing, reversible **Personal ↔ Family ↔ Personal** treatment conversions, explicit confirmation when adding existing inventory meds, real-unit *"Restocked"* autocomplete, **Quiet Hours** (midnight-crossing, medical alerts protected), **Reminder Frequency** (`PeriodicReminderWorker`), and live family event alerts (`FamilyMedicationNotifier`).
- **UI/UX Enhancements:** Global dark mode text-contrast audit, `ThemeModeSelector` preview cards, unified `SettingsChoiceBottomSheet` across 5 Settings pickers, updated read-only info (`ⓘ`) dialogs, and responsive layouts for tablets.
- **Technical & Notification Upgrades:** Etapa 2 exact **4-slot dose alarms** (`ANTES`, `HORA`, `PRE_CLOSE`, `POST_CLOSE`), immutable `*_novib` channels wired to `SettingsManager.isVibrationEnabled()`, `ReminderRescheduleWorker`, 6 s remote resolution check (`isDoseAlreadyResolvedRemotely`), and `saveLogsIfAbsent` transactional concurrency.
- **Bug Fixes:** Fixed Audit Log crash on malformed legacy entries (`AuditLogParser`), fixed caregiver unlink permissions in Firestore rules, repaired `MED3` shopping scope mismatch and added `ShoppingScopePolicy`, eliminated duplicate alarms across doses of the same medication, and removed `google-services.json` from Git tracking.
- **Portability & Packaging:** Verified multi-ABI release builds (`arm64-v8a`, `armeabi-v7a`, `universal`, `x86`, `x86_64`), signed with `medfamily-release-v2.jks` (RSA 4096, v2/v3), `zipalign -P 16 4`, and live launch verified on physical hardware (`POCO 2201116PG`, Android 13, `318 ms`, 0 crashes).

### Development Philosophy & Future Roadmap

MedFamilyApp prioritizes **data safety, offline resilience, real-device verification, and zero-cost Spark compatibility** before shipping features. Future versions under evaluation—**not yet implemented in `v1.0.1`**—include:

- **Linux desktop** (future KMP/Compose Multiplatform JVM — `DEB`, `AppImage`, `Flatpak`).
- **Windows desktop** (future KMP/Compose Multiplatform JVM — `MSI`, `EXE`, portable ZIP).
- **Web clinical application** (future PWA/SPA or Kotlin/Wasm evaluation, distinct from the current informational Netlify website).
- Optional upgrade to Firebase Blaze if server-side FCM push and scheduled Cloud Functions are needed later.

See [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) for the full build, test, and evolution reference.

---

## Technical Architecture & Technologies

MedFamilyApp `v1.0.1` is a **single-module Android app (`:app`)** built with Kotlin, Jetpack Compose, Material 3, manual ViewModel factories (no Hilt), and Firebase (Spark plan).

<div align="center">
  <img src="docs/assets/architecture-v1.0.1.png" alt="MedFamilyApp v1.0.1 Android Architecture" width="100%" />
</div>

| Layer / Item | Verified Specification |
| --- | --- |
| **Language / Toolchain** | Kotlin `2.2.10` · Java `11` (`jvmToolchain(11)`) |
| **Build System** | Gradle `9.4.1` · Android Gradle Plugin `9.2.1` · Compose Compiler plugin |
| **Android SDK** | `minSdk 26` (Android 8.0) · `targetSdk 35` (Android 15) · `compileSdk 35` |
| **UI & Navigation** | Compose BOM `2025.05.01` · Material 3 · `navigation-compose 2.7.6` · `activity-compose 1.10.1` |
| **Async & Lifecycle** | `kotlinx-coroutines-android 1.7.3` · Flow / `StateFlow` · `lifecycle-runtime-ktx 2.9.1` |
| **Backend (Spark Plan)** | Firebase BOM `32.7.0` (`auth-ktx`, `firestore-ktx`, `messaging-ktx` declared) · `play-services-auth 21.0.0` |
| **Background & Media** | `work-runtime-ktx 2.9.0` · `AlarmManager` · `ForegroundService` · `Coil 2.7.0` · `Media3 1.6.1` · `emoji2-emojipicker 1.6.0` |
| **Security & Utilities** | `zxcvbn 1.9.0` · `3,375`-line `firestore.rules` (`48` collections, `2` composite indexes) |
| **Cloud Functions** | `functions/` exists in repo (`7` JS files, `4` exports) for reference — **NOT deployed** on the active Spark plan |
| **Support Channel** | HTTP POST from `FeedbackRepository` to Google Apps Script → Telegram |
| **Native Libraries** | `libandroidx.graphics.path.so` bundled uncompressed across all 4 ABIs (`extractNativeLibs=false`, 16 KB aligned) |

Full architectural breakdown: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Minimum System Requirements

| Requirement | Verified Value / Guidance |
| --- | --- |
| **Operating System** | Android **8.0 (API 26)** minimum · Android **15 (API 35)** target |
| **Recommended Android** | Android **10+** for modern dark mode, notification channels, and scoped storage |
| **Package Size** | `~40.5–40.6 MB` APK download (allow extra free space for installation, cached images, and exported reports) |
| **Network** | Internet required for sign-in, real-time family sync, remote chat media, and feedback; personal reminders work locally |
| **Permissions** | `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM`*, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` |

<sub>*`USE_EXACT_ALARM` is kept intentionally for direct (sideload) distribution; it would be reviewed before any future Google Play submission.</sub>

### Android Architecture Compatibility

| Architecture | Description | Intended Devices |
| --- | --- | --- |
| **ARM64-v8a** | 64-bit ARM | **Recommended** — most modern Android phones and tablets (post-2015) |
| **ARMEABI-v7a** | 32-bit ARM | Older compatible 32-bit ARM Android devices |
| **Universal** | Multi-ABI all-in-one | Broad compatibility when architecture is unknown |
| **x86** | 32-bit Intel/AMD | Legacy 32-bit Android emulators and compatible environments |
| **x86_64** | 64-bit Intel/AMD | Modern 64-bit Android emulators and compatible environments |

---

## Download & Installation

### Option A — Direct Verified Downloads (GitHub Release `v1.0.1`)

All 5 signed v1.0.1 APKs (`versionCode 2`, signed v2/v3 with `medfamily-release-v2.jks`, SHA-256 verified) are attached directly to the official GitHub Release:

| Distribution | Filename | Size | SHA-256 (prefix) | GitHub Release Download |
| --- | --- | --- | --- | --- |
| **ARM64-v8a** *(Recommended)* | `MedFamilyApp-v1.0.1-arm64-v8a.apk` | 40.5 MB | `D1CF26E3…4DFA7C82` | [Download APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-arm64-v8a.apk) |
| **ARMEABI-v7a** | `MedFamilyApp-v1.0.1-armeabi-v7a.apk` | 40.5 MB | `493F83C4…3EC2E3DE` | [Download APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-armeabi-v7a.apk) |
| **Universal** *(All ABIs)* | `MedFamilyApp-v1.0.1-universal.apk` | 40.6 MB | `6244372E…DD7D4A45` | [Download APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-universal.apk) |
| **x86** *(32-bit emulator)* | `MedFamilyApp-v1.0.1-x86.apk` | 40.5 MB | `42450AB0…38DCCA77` | [Download APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-x86.apk) |
| **x86_64** *(64-bit emulator)* | `MedFamilyApp-v1.0.1-x86_64.apk` | 40.5 MB | `6FB0BC33…280DFC8` | [Download APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-x86_64.apk) |

Full 64-character SHA-256 checksums and verification commands are listed in [docs/INSTALLATION.md](docs/INSTALLATION.md).

### Option B — External Shortened Distribution Links (Supplied)

> **Important Link Verification Notice (updated 2026-12-26):** The external `shrinkme.click` links below are preserved as supplied (with the broken `HTTP 404` URL `MedFamilyARM64` replaced by **`https://shrinkme.click/MedFamilyAppARM64`**):
> - The 4 listed `MedFamilyApp*` links return **`HTTP 200`** with a legitimate **ShrinkMe.io human verification / CAPTCHA interstitial** (no `404` errors or circular redirects).
> - **ARMEABI-v7a** currently has **no dedicated valid `shrinkme.click` URL** (`MedFamilyAppARMEABI` returned `HTTP 404`) — use the **verified direct GitHub Release APK** above.
> - Because `shrinkme.click` serves a human verification gate, **final destination files behind the short links could not be verified automatically** (no anti-bot/CAPTCHA bypass was attempted). Use the **GitHub Release links above** for direct, SHA-256-verified APKs.

| Architecture | Filename | External Link | Verification Status |
| --- | --- | --- | --- |
| **ARM64-v8a** | `MedFamilyApp-v1.0.1-arm64-v8a.apk` | https://shrinkme.click/MedFamilyAppARM64 | ✅ Live · Human verification (`HTTP 200`, destination unverified) |
| **ARMEABI-v7a** | `MedFamilyApp-v1.0.1-armeabi-v7a.apk` | *Pending valid short link — use GitHub Release above* | ⚠️ No dedicated valid short link |
| **Universal** | `MedFamilyApp-v1.0.1-universal.apk` | https://shrinkme.click/MedFamilyAppUniversal | ✅ Live · Human verification (`HTTP 200`, destination unverified) |
| **x86** | `MedFamilyApp-v1.0.1-x86.apk` | https://shrinkme.click/MedFamilyAppX86 | ✅ Live · Human verification (`HTTP 200`, destination unverified) |
| **x86_64** | `MedFamilyApp-v1.0.1-x86_64.apk` | https://shrinkme.click/MedFamilyAppX8664 | ✅ Live · Human verification (`HTTP 200`, destination unverified) |

### Quick Installation Steps

1. **Choose your APK:** Most modern Android devices should download **`arm64-v8a`**. If unsure, download **`universal`**.
2. **Allow unknown sources (if prompted):** On Android 8+, tap the downloaded APK and grant *Install unknown apps* to your browser or file manager.
3. **Install & open:** Confirm installation and open **MedFamilyApp**. Sign in or create an account, then grant **Notifications**, **Exact Alarms**, and (recommended) disable battery optimization from inside **Settings** for reliable 4-slot reminders.
4. **Upgrading from older debug / v1-signed builds:** Android requires uninstalling a differently signed build once before installing the v2-signed `v1.0.1` APK. Your cloud data stays safe in Firestore and restores after signing in.

Step-by-step architecture detection and troubleshooting: [docs/INSTALLATION.md](docs/INSTALLATION.md).

---

## Official Website & Useful Links

- **Official Website – MedFamilyApp:** https://medfamily-app.netlify.app/
- **Official GitHub Releases:** https://github.com/ronnyfeliz/MedFamily/releases
- **Innovatech Official Website:** [INNOVATECH — Soluciones Tecnológicas en Baní, RD](https://innovatech1801.netlify.app/)
- **Innovatech Legal Center:** https://innovatech1801.netlify.app/legal/
- **Documentation in this repo:** [Architecture](docs/ARCHITECTURE.md) · [Development](docs/DEVELOPMENT.md) · [Installation](docs/INSTALLATION.md) · [Privacy](docs/PRIVACY.md)

---

## Innovatech Credits & Attribution

<div align="center">
  <img src="docs/assets/innovatech-logo.png" alt="Innovatech Logo" width="140" />
</div>

### Developed and maintained by Innovatech

MedFamilyApp is a software project developed under the **Innovatech** initiative, focused on creating practical, integrated, and accessible technological solutions.

- **Organization / Commercial Name:** INNOVATECH (Baní, Peravia, Dominican Republic)
- **Author & Maintainer:** Ronny Feliz
- **Official Website:** [INNOVATECH — Soluciones Tecnológicas en Baní, RD](https://innovatech1801.netlify.app/)
- **Contact Email:** `innovatech.1801@gmail.com`

<sub>Note: As documented in the app's official Legal Center (`InnovatechLegalContent.kt`), INNOVATECH operates informally as a natural person under this commercial name without a corporate registration/RNC.</sub>

---

## Copyright and Intellectual Property

**Copyright © 2026 INNOVATECH. All rights reserved.**

(`© 2026 INNOVATECH. Baní, Peravia, República Dominicana`)

- **Proprietary license:** See **[LICENSE](LICENSE)** (*Proprietary Software — All Rights Reserved*). This project is **not** open source (`MIT`, `Apache`, `GPL`, etc. do **not** apply). Redistribution, modification, or commercial use requires prior written authorization from INNOVATECH, except where applicable law provides otherwise.
- **Official IP notice:** https://innovatech1801.netlify.app/legal/propiedad-intelectual
- **Third-party software acknowledgments:** MedFamilyApp builds on open-source and platform libraries under their respective licenses, including Kotlin, AndroidX, Jetpack Compose, Material 3, Coroutines, Firebase Android SDK, Coil, Media3 ExoPlayer, AndroidX Emoji2, and `zxcvbn`.

---

## Privacy Policy and Data Protection

Please review the official INNOVATECH legal documents before using MedFamilyApp:

- **Corporate Privacy Policy:** https://innovatech1801.netlify.app/legal/privacidad
- **Security & Data Protection:** https://innovatech1801.netlify.app/legal/seguridad
- **Terms & Conditions:** https://innovatech1801.netlify.app/legal/terminos
- **Legal Notice:** https://innovatech1801.netlify.app/legal/aviso-legal

Because the active corporate privacy policy covers INNOVATECH products broadly and notes that formal app-specific notices are not yet published on `innovatech1801.netlify.app`, **[docs/PRIVACY.md](docs/PRIVACY.md)** includes both a verified technical summary and a **draft MedFamilyApp v1.0.1 Supplemental Privacy Notice** ready for owner approval and publication prior to any future Google Play submission.

---

## FAQ, Troubleshooting & Known Issues

- **Why didn't a family member's dose update immediately when the app was force-closed?**
  Production runs on Firebase's **Spark (free) plan** without deployed Cloud Functions or server-side FCM push. Live alerts run via `FamilyMedicationNotifier` while the app is active or alive in background; when closed, dose resolution is checked remotely right before firing an alarm (`6 s` timeout) and synced immediately on reopen.
- **Why does the app ask for battery optimization exemption and exact alarms?**
  Aggressive OEM battery savers (e.g., Xiaomi/MIUI, Samsung) can delay scheduled medication alerts. Shortcuts to both Android settings are built into **Settings**.
- **Is `v1.0.1` available on Linux, Windows, or Web?**
  No. `v1.0.1` is **Android-only**. Linux, Windows, and a browser-based clinical app are documented as **future versions**.
- **Why is there no Google Play link yet?**
  `v1.0.1` is distributed directly (sideload APKs). Before a future Play Store release, `USE_EXACT_ALARM` and Play App Signing will be reviewed.

---

## Contact & Support

- **In-app Feedback:** Open **Settings → Feedback / Support** inside MedFamilyApp (delivered securely via Google Apps Script → Telegram).
- **Email:** `innovatech.1801@gmail.com`
- **Official Product Website:** https://medfamily-app.netlify.app/
- **Innovatech Website:** [INNOVATECH — Soluciones Tecnológicas en Baní, RD](https://innovatech1801.netlify.app/)

---

<div align="center">
  <sub>Made with care by <strong>INNOVATECH</strong> · MedFamilyApp v1.0.1 · Copyright © 2026 INNOVATECH. All rights reserved.</sub>
</div>
