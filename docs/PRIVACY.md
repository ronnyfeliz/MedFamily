# Privacy & Data Handling Summary / Resumen de Privacidad y Datos

[🇺🇸 English](../README.md) | [🇪🇸 Español](../README.es.md)

> **Important:** This page is a **verified technical summary** of MedFamilyApp `v1.0.1`'s actual data handling, permissions, and external services. It does **not** replace legal counsel or the official INNOVATECH privacy policy.

## Official INNOVATECH Legal Policies

All official legal documents are published by INNOVATECH (and also embedded inside the app under **Settings → Legal Center**):

- **Corporate Privacy Policy:** https://innovatech1801.netlify.app/legal/privacidad
- **Security & Data Protection:** https://innovatech1801.netlify.app/legal/seguridad
- **Terms & Conditions:** https://innovatech1801.netlify.app/legal/terminos
- **Intellectual Property:** https://innovatech1801.netlify.app/legal/propiedad-intelectual
- **Legal Notice:** https://innovatech1801.netlify.app/legal/aviso-legal

> **Documentation gap noted:** As stated in the official corporate policy (`InnovatechLegalContent.kt`, last updated November 28, 2026), **no MedFamilyApp-specific supplemental privacy notice has been published yet** (e.g., detailing exact health-data retention/deletion SLAs, GDPR/HIPAA applicability, or Play Store Data Safety disclosures). A formal app-specific policy should be reviewed and approved before any future Google Play submission.

## Verified Data Handled by MedFamilyApp `v1.0.1`

- **Account & Authentication:** Email address, display name, profile preferences, and optional Google Sign-In identity via **Firebase Authentication**.
- **User-Entered Family & Health Organization Data:** Families, member roles, patients, medications, stock counts/movements, treatments, dosing schedules, administration logs, therapies, appointments, shopping lists, notes, directory contacts, audit logs, and family chat messages stored in **Cloud Firestore** with per-family (`familyId`) access rules (`3,375` lines).
- **Local Device Storage:** `SharedPreferences` (theme, language, notification preferences, quiet hours, alarm keys, deduplication keys), image cache (Coil), and temporary/exported PDF/PNG/JSON/TXT files created only when requested by the user (`FileProvider` / `MediaStore`).
- **Support / Feedback:** Messages submitted manually from **Settings → Feedback / Support** are sent via HTTPS POST to a Google Apps Script web app, which forwards them to Telegram.

## Verified External Services

| Service | Purpose |
| --- | --- |
| **Firebase Auth & Cloud Firestore** | User accounts, real-time family sync, and access rules |
| **Google Play Services Auth** | Optional Google Sign-In |
| **Google Apps Script → Telegram** | Manual in-app support / feedback delivery |
| **Netlify (`medfamily-app.netlify.app`)** | Informational website, invite deep links, and embedded video player |
| **Openverse / Wikimedia Commons / GitHub raw icons** | Optional chat wallpapers and icon assets loaded on demand |

## Verified Android Permissions

`INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM` (for direct sideload distribution), `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`.

## Data Contact

To request information, corrections, or deletion inquiries, contact **INNOVATECH** at `innovatech.1801@gmail.com` or visit https://innovatech1801.netlify.app/legal/.
