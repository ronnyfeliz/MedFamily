# Privacy & Data Protection — MedFamilyApp `v1.0.1`

[🇺🇸 English](../README.md) | [🇪🇸 Español](../README.es.md)

## 1. Official INNOVATECH Corporate Legal Policies (Active)

All active corporate legal policies are published by [INNOVATECH — Soluciones Tecnológicas en Baní, RD](https://innovatech1801.netlify.app/) and embedded inside the app under **Settings → Legal Center**:

- **Corporate Privacy Policy:** https://innovatech1801.netlify.app/legal/privacidad
- **Security & Data Protection:** https://innovatech1801.netlify.app/legal/seguridad
- **Terms & Conditions:** https://innovatech1801.netlify.app/legal/terminos
- **Intellectual Property:** https://innovatech1801.netlify.app/legal/propiedad-intelectual
- **Legal Notice:** https://innovatech1801.netlify.app/legal/aviso-legal

---

## 2. MedFamilyApp Supplemental Privacy Notice *(Draft v1.0.1 — Pending Formal Approval & Publication)*

> **Status / Estado:** **DRAFT FOR OWNER REVIEW (not yet published as a separate page on `innovatech1801.netlify.app`).**
> Because INNOVATECH's active corporate privacy policy notes that service-specific supplemental notices have not yet been published, this draft documents MedFamilyApp `v1.0.1`'s **verified** data practices to assist users today and prepare for any future Google Play Data Safety review. **It does not constitute legal advice or claim regulatory certification (e.g., HIPAA/GDPR).**

### English Summary

1. **Controller & Contact:** INNOVATECH (commercial name operated as a natural person, Baní, Peravia, Dominican Republic; no RNC/corporate registry) · `innovatech.1801@gmail.com` · https://innovatech1801.netlify.app/
2. **Data Processed (verified in `Code/v1.0.1`):**
   - **Account identifiers:** Email address, display name, profile preferences, and optional Google Sign-In ID via **Firebase Authentication**.
   - **User-entered family & medication data:** Families, member roles, patients, medications, stock quantities/movements, treatments, dosing schedules, administration logs, therapies, appointments, shopping lists, notes, medical directory contacts, audit logs, and family chat messages (including optional attachments/media) stored in **Cloud Firestore** with per-family (`familyId`) access rules (`3,375` lines).
   - **Device-local storage:** `SharedPreferences` (theme, language, notification preferences, quiet hours, alarm/deduplication keys), image cache (Coil), and user-requested exported files (`PDF`, `PNG`, `JSON`, `TXT` via `FileProvider` / `MediaStore`).
   - **Support / feedback:** Messages submitted manually from **Settings → Feedback / Support** are sent over HTTPS POST to a Google Apps Script web app, which forwards them to Telegram.
3. **What MedFamilyApp Does NOT Include:** No advertising SDKs, no Firebase Analytics, no third-party behavioral tracking SDKs, no sale of personal data, and no AI model training using user data.
4. **External Services & Processors:** Firebase Auth & Cloud Firestore (Google), Google Play Services Auth (optional Google Sign-In), Google Apps Script → Telegram (manual support only), Netlify (`medfamily-app.netlify.app` informational site/embedded video player), and on-demand Openverse/Wikimedia/GitHub raw icon assets used in chat customization.
5. **Android Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM` *(kept for direct sideload distribution; review before Play Store)*, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`.
6. **Retention, Correction & Deletion:** Users control their data inside the app (editing, unified trash with automatic purge, and family membership management). For account or data-deletion requests—or to withdraw consent—contact `innovatech.1801@gmail.com`. Before a future Google Play release, formally publish this supplemental notice on `innovatech1801.netlify.app` and add an in-app/web deletion request page if required by Play policy.

---

### Resumen en Español *(Borrador v1.0.1 — Pendiente de aprobación y publicación formal)*

1. **Responsable y contacto:** INNOVATECH (nombre comercial operado como persona física en Baní, Peravia, República Dominicana; sin RNC/registro mercantil) · `innovatech.1801@gmail.com` · [INNOVATECH — Soluciones Tecnológicas en Baní, RD](https://innovatech1801.netlify.app/).
2. **Datos tratados (verificados en `Code/v1.0.1`):**
   - **Identificación de cuenta:** correo electrónico, nombre visible, preferencias de perfil e inicio de sesión opcional con Google mediante **Firebase Authentication**.
   - **Información ingresada por el usuario:** familias, roles, pacientes, medicamentos, stock y movimientos, tratamientos, horarios, registros de tomas, terapias, citas, lista de compras, notas, directorio médico, auditoría y chat familiar (incluidos adjuntos/medios opcionales) almacenados en **Cloud Firestore** con aislamiento por `familyId` (`3.375` líneas de reglas).
   - **Almacenamiento local:** `SharedPreferences` (tema, idioma, preferencias de notificaciones, horario silencioso, claves de alarma y deduplicación), caché de imágenes (Coil) y archivos exportados solo cuando el usuario lo solicita (`PDF`, `PNG`, `JSON`, `TXT` vía `FileProvider` / `MediaStore`).
   - **Soporte / comentarios:** los mensajes enviados manualmente desde **Ajustes → Comentarios / Soporte** viajan por HTTPS POST a Google Apps Script, que los reenvía a Telegram.
3. **Qué NO incluye MedFamilyApp:** no incorpora SDKs de publicidad, ni Firebase Analytics, ni rastreadores de comportamiento de terceros, no vende datos personales ni entrena modelos de IA con información del usuario.
4. **Servicios externos:** Firebase Auth y Cloud Firestore (Google), Google Play Services Auth (opcional), Google Apps Script → Telegram (soporte manual), Netlify (`medfamily-app.netlify.app`, sitio informativo y reproductor embebido) y recursos opcionales bajo demanda (Openverse/Wikimedia/GitHub raw) para personalización del chat.
5. **Permisos Android:** `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM` *(conservado para distribución directa; revisar antes de Google Play)*, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`.
6. **Conservación, rectificación y eliminación:** el usuario gestiona su información desde la app (edición, papelera unificada con purga automática y administración familiar). Para solicitudes de eliminación de cuenta/datos o retiro de consentimiento, escribir a `innovatech.1801@gmail.com`. Antes de una futura publicación en Google Play, se recomienda aprobar y publicar formalmente este aviso complementario en `innovatech1801.netlify.app` junto con una página web de solicitud de eliminación si la tienda lo exige.
