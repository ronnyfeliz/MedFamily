<div align="center">

<p>
  <a href="README.md">🇺🇸 English</a> &nbsp;|&nbsp;
  <a href="README.es.md"><strong>🇪🇸 Español</strong></a>
</p>

<img src="docs/assets/medfamily-banner.png" alt="Banner Oficial de MedFamilyApp" width="100%" />

<br />

<img src="docs/assets/medfamily-logo.png" alt="Logotipo de MedFamilyApp" width="110" />

# MedFamilyApp

**Gestión médica familiar colaborativa, seguimiento de tratamientos e inventario centralizado de medicamentos — diseñada para Android.**

[![Versión](https://img.shields.io/badge/Versi%C3%B3n-1.0.1%20(build%202)-0054A6?style=for-the-badge)](https://github.com/ronnyfeliz/MedFamily/releases/tag/v1.0.1)
[![Plataforma](https://img.shields.io/badge/Plataforma-Android%208.0%E2%80%9315%20(API%2026%E2%80%9335)-00A884?style=for-the-badge&logo=android&logoColor=white)](docs/INSTALLATION.md)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](docs/ARCHITECTURE.md)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](docs/ARCHITECTURE.md)
[![Idiomas](https://img.shields.io/badge/Idiomas-5%20(ES%20%7C%20EN%20%7C%20FR%20%7C%20IT%20%7C%20PT)-008FE8?style=for-the-badge)](#caracter%C3%ADsticas-principales-y-capturas)
[![Pruebas](https://img.shields.io/badge/Tests%20JVM-498%2F498%20Aprobados-10B981?style=for-the-badge)](docs/DEVELOPMENT.md)
[![Licencia](https://img.shields.io/badge/Licencia-Todos%20los%20derechos%20reservados-405570?style=for-the-badge)](LICENSE)

<p>
  <a href="https://medfamily-app.netlify.app/"><strong>🌐 Sitio web oficial</strong></a> &nbsp;·&nbsp;
  <a href="https://github.com/ronnyfeliz/MedFamily/releases/tag/v1.0.1"><strong>⬇️ Descargar v1.0.1</strong></a> &nbsp;·&nbsp;
  <a href="docs/INSTALLATION.md"><strong>Instalación</strong></a> &nbsp;·&nbsp;
  <a href="docs/ARCHITECTURE.md"><strong>Arquitectura</strong></a> &nbsp;·&nbsp;
  <a href="docs/DEVELOPMENT.md"><strong>Desarrollo</strong></a> &nbsp;·&nbsp;
  <a href="docs/PRIVACY.md"><strong>Privacidad</strong></a>
</p>

</div>

> **Aviso de salud y alcance:** MedFamilyApp es una herramienta de apoyo para la organización familiar y el seguimiento de tratamientos desarrollada por **Innovatech**. **No** es un dispositivo médico certificado, **no** diagnostica ni prescribe, **no** se integra con instituciones sanitarias y **no** sustituye la orientación de profesionales de la salud.

---

## Tabla de contenidos

- [Acerca de MedFamilyApp](#acerca-de-medfamilyapp)
- [¿Qué hace MedFamilyApp?](#qu%C3%A9-hace-medfamilyapp)
- [El problema que resuelve](#el-problema-que-resuelve)
- [Público objetivo](#p%C3%BAblico-objetivo)
- [Objetivos del proyecto](#objetivos-del-proyecto)
- [Características principales y capturas](#caracter%C3%ADsticas-principales-y-capturas)
- [Historia de desarrollo y evolución](#historia-de-desarrollo-y-evoluci%C3%B3n)
- [Novedades de la versión v1.0.1](#novedades-de-la-versi%C3%B3n-v101)
- [Arquitectura técnica y tecnologías](#arquitectura-t%C3%A9cnica-y-tecnolog%C3%ADas)
- [Requisitos mínimos del sistema](#requisitos-m%C3%ADnimos-del-sistema)
- [Descarga e instalación](#descarga-e-instalaci%C3%B3n)
- [Sitio web oficial y enlaces útiles](#sitio-web-oficial-y-enlaces-%C3%BAtiles)
- [Créditos y atribución a Innovatech](#cr%C3%A9ditos-y-atribuci%C3%B3n-a-innovatech)
- [Copyright y propiedad intelectual](#copyright-y-propiedad-intelectual)
- [Política de privacidad y protección de datos](#pol%C3%ADtica-de-privacidad-y-protecci%C3%B3n-de-datos)
- [Preguntas frecuentes, soporte y limitaciones conocidas](#preguntas-frecuentes-soporte-y-limitaciones-conocidas)
- [Contacto y soporte](#contacto-y-soporte)

---

## Acerca de MedFamilyApp

**MedFamilyApp** (`com.feliz.medfamilia`) es una aplicación Android colaborativa que ayuda a personas, familias y cuidadores a organizar horarios diarios de medicación, tratamientos complejos, inventario centralizado de medicamentos, listas de compras, terapias, citas médicas, notas, reportes y comunicación familiar en tiempo real dentro de una misma plataforma portátil.

Cada integrante de la familia inicia sesión con **su propia cuenta individual** —sin compartir contraseñas— y accede a la información compartida según roles y permisos granulares (`admin`, `cuidador`, `readonly`) aplicados directamente mediante las **reglas de seguridad de Cloud Firestore**.

La versión **1.0.1** consolida a MedFamilyApp como una **suite médica organizativa integral y portátil** para teléfonos, tabletas y emuladores Android compatibles. **Linux, Windows y una aplicación Web clínica completa están planificados para versiones futuras** y **no** forman parte de v1.0.1.

---

## ¿Qué hace MedFamilyApp?

Todos los módulos listados a continuación están verificados directamente en el código fuente de `v1.0.1` (`commit a7e1187`):

| Categoría funcional | Capacidades verificadas y valor práctico |
| --- | --- |
| **Medicamentos e inventario centralizado** | Mantiene un único registro central por medicamento, independiente de cada tratamiento. Controla existencias, mínimos, alertas, movimientos, visibilidad personal/familiar reversible, tratamientos asociados y filtros combinables dinámicos (nombre, categoría, disponibilidad, visibilidad y tratamiento). |
| **Tratamientos y planes de dosificación** | Soporta dosis fija, progresiva, intermitente, calendario personalizado, PRN y fases. Unifica planes de administración con el seguimiento diario (`DailyTreatmentDosePlanner`), registra tomas a tiempo/tarde/omitidas/no administradas/revertidas, conserva el historial y gestiona concurrencia segura entre familiares. |
| **Pacientes, terapias y citas médicas** | Perfiles de pacientes multifamiliares con aislamiento por `familyId`, sesiones de terapia, pagos y reversiones, calendario de terapias y agenda de citas médicas con recordatorios. |
| **Lista de compras y reposición** | Conecta el stock bajo con compras pendientes, incluye autocompletado real de unidades al reponer y aplica `ShoppingScopePolicy` para impedir que compras familiares alteren accidentalmente inventarios personales. |
| **Notificaciones exactas y Horario silencioso** | Programa **4 avisos exactos por dosis** (antes de la dosis, hora exacta, antes del cierre de ventana y después del cierre como *«sin registrar»*), reprogramación diaria, vibración real por canales (`*_novib`), Horario silencioso con cruce de medianoche (sin silenciar alertas médicas), frecuencia de recordatorios y monitor familiar en tiempo real mientras la app está activa. |
| **Chat familiar y coordinación** | Mensajería en tiempo real por familia con respuestas, reacciones, mensajes programados, presencia, galería/vídeo (Coil + Media3), fondos, selector de emojis, eventos del sistema y exportación. |
| **Reportes, notas, papelera y directorio** | Exportación estructurada en **PDF, PNG, JSON y TXT** con logotipo oficial, seguimiento de reportes automáticos, notas personales/tratamiento/chat por grupos, papelera unificada con purga automática y directorio médico (médicos, centros y farmacias) con accesos a llamada, WhatsApp, Telegram, correo y mapas. |
| **Seguridad, gobernanza y auditoría** | Acceso por correo/Google, verificación de correo, evaluación `zxcvbn` de contraseñas, protección frente a intentos fallidos, matriz granular de permisos familiares, sucesión, visor de auditoría tolerante a fallos (`AuditLogParser`) y Centro Legal integrado. |

---

## El problema que resuelve

El cuidado continuo dentro de una familia suele fallar por problemas cotidianos de organización:

- **Información médica dispersa:** recetas, horarios, contactos médicos, notas y existencias terminan repartidos entre papeles, mensajes y distintos teléfonos.
- **Falta de coordinación entre cuidadores:** cuando varias personas atienden a un niño, adulto mayor o paciente crónico, resulta difícil saber *quién* administró la dosis, si queda stock o cuándo cierra la ventana de toma.
- **Confusión en el inventario:** sin un inventario centralizado separado de los tratamientos, surgen duplicaciones, sobrescrituras de existencias o pérdida de vínculos al compartir o dejar de compartir tratamientos.
- **Recordatorios poco fiables:** las alarmas simples ignoran ventanas horarias, cruces de medianoche, reinicios, cambios de zona horaria o si otro familiar ya marcó la toma.
- **Limitaciones de portabilidad:** cada cuidador usa equipos Android distintos (modernos de 64 bits, antiguos de 32 bits, tabletas o emuladores) y diferentes idiomas o temas visuales.

MedFamilyApp resuelve estos retos integrando seguimiento colaborativo en tiempo real, aislamiento estricto por ámbito y permisos, alarmas sensibles a ventanas de dosis y empaquetado Android multi-arquitectura.

---

## Público objetivo

- **Usuarios previstos:**
  - **Personas individuales** que organizan sus medicamentos, recetas, citas y existencias.
  - **Familias** que coordinan tratamientos entre varios integrantes con cuentas separadas.
  - **Cuidadores** que registran administraciones diarias, consultan adherencia y revisan stock o contactos médicos.
- **Distinción importante:** MedFamilyApp está pensada para **organización personal y familiar**. **No** está certificada ni planteada como historia clínica electrónica (EHR), sistema hospitalario, herramienta diagnóstica ni plataforma institucional de salud.

---

## Objetivos del proyecto

1. **Centralizar** tratamientos, medicamentos, inventario, citas, terapias, notas y coordinación familiar en una sola app.
2. **Preservar la integridad de los datos** mediante registros diarios deterministas, conversiones reversibles de ámbito y aislamiento por `familyId`.
3. **Mejorar la fiabilidad de los avisos** con 4 recordatorios por ventana de dosis, restauración tras reinicio/zona horaria y comprobación remota previa.
4. **Facilitar la usabilidad diaria** con diseño Material 3 responsivo, tema claro/oscuro/sistema, selectores unificados y 5 idiomas completos.
5. **Garantizar portabilidad Android** con compilaciones verificadas para `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` y `universal`.
6. **Mantener evolución sostenible** respaldada por pruebas automatizadas y documentación técnica actualizada.

---

## Características principales y capturas

- **Tema Claro, Oscuro y Sistema** con tarjetas de vista previa en vivo (`ThemeModeSelector`), auditado globalmente para contraste legible.
- **5 idiomas completos** (`5.310` cadenas cada uno): español (`es` + `es-rUS`), inglés, francés, italiano y portugués.
- **Diseño Android responsivo** (`BoxWithConstraints` + `NavigationRail` en 22 archivos UI) adaptable a teléfonos y tabletas.
- **Selectores unificados en Ajustes** (`SettingsChoiceBottomSheet`) para formato de hora, método, frecuencia y anticipación de recordatorios.
- **Visor de auditoría defensivo** (`AuditLogParser`) tolerante a registros antiguos dañados con estados de carga, vacío y reintento.
- **Monitor familiar en tiempo real** (`FamilyMedicationNotifier`) combinado con el **motor Etapa 2 de 4 alarmas exactas por dosis**.

<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/01-home.jpg" alt="Panel diario" width="180" /><br /><sub><strong>Panel diario</strong></sub></td>
    <td align="center"><img src="docs/assets/screenshots/02-treatments.jpg" alt="Tratamientos y tomas" width="180" /><br /><sub><strong>Tratamientos y tomas</strong></sub></td>
    <td align="center"><img src="docs/assets/screenshots/03-inventory.jpg" alt="Inventario y filtros" width="180" /><br /><sub><strong>Inventario y filtros</strong></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/04-family.jpg" alt="Mi Familia y roles" width="180" /><br /><sub><strong>Mi Familia y roles</strong></sub></td>
    <td align="center"><img src="docs/assets/screenshots/05-chat.jpg" alt="Chat familiar" width="180" /><br /><sub><strong>Chat familiar</strong></sub></td>
    <td align="center"><img src="docs/assets/screenshots/06-settings.jpg" alt="Ajustes y apariencia" width="180" /><br /><sub><strong>Ajustes y apariencia</strong></sub></td>
  </tr>
</table>

<sub>Capturas reales de MedFamilyApp v1.0.1 en modo oscuro.</sub>

---

## Historia de desarrollo y evolución

### Versión inicial (`v1.0.0` — mayo–junio 2026)

`v1.0.0` estableció el MVP colaborativo de adherencia familiar en cinco fases documentadas:

1. **Fase 1 — MVP (31 mayo 2026):** autenticación por correo, roles Admin/Cuidador, seguimiento diario de tomas, sonidos personalizados, servicio persistente en primer plano, stock básico y base MVVM + Compose.
2. **Fase 2 — Sistema de familias (1 junio 2026):** colecciones `families` / `members`, códigos de invitación de 6 caracteres, migración de `familyId` y reglas de seguridad en Firestore.
3. **Fase 3 — Estabilización (2 junio 2026):** corrección de carreras de corrutinas al iniciar, pérdida intermitente de `familyId`, violaciones StrictMode y fugas de memoria en MediaPlayer.
4. **Fase 4 — Robustez (2 junio 2026):** `BootReceiver` para restaurar alarmas, permisos Android 12+, eliminación de consultas N+1, manejo offline selectivo y cruce de medianoche.
5. **Fase 5 — Corrección crítica final (6 junio 2026):** eliminación definitiva de la pérdida de `familyId` al editar medicamentos familiares sustituyendo escrituras totales por combinaciones seguras (`merge`).

### Evolución de `v1.0.0` a `v1.0.1` (Actualización mayor — diciembre 2026)

`v1.0.1` **no** es una actualización menor de mantenimiento. Evolucionó hasta convertirse en una suite médica organizativa completa e incorporó funcionalidades que surgieron durante el desarrollo más allá del alcance inicial: Chat Familiar, Terapias, Directorio Médico, Lista de Compras, Notas y Papelera, Centro Legal, 5 idiomas completos, Auditoría defensiva, auditoría global de modo oscuro, alarmas exactas Etapa 2 y compilación release multi-ABI firmada.

<div align="center">
  <img src="docs/assets/evolution-v1.0.1-es.png" alt="Evolución de escala MedFamilyApp v1.0.0 vs v1.0.1" width="100%" />
</div>

| Área | Versión inicial (`v1.0.0`) | Versión `v1.0.1` (`a7e1187`) |
| --- | --- | --- |
| **Alcance funcional** | MVP de adherencia y familias | Suite integral: inventario, compras, terapias, citas, chat, notas, papelera, reportes, directorio, auditoría y legal |
| **Código Kotlin** | `40` archivos (`9.595` LOC) | **`249` archivos (`164.717` LOC)** — crecimiento `17,2×` |
| **Pantallas / componentes** | `17` pantallas · `1` componente | **`48` pantallas · `62` rutas · `57` componentes UI** |
| **Datos y arquitectura** | `1` repo · `4` VMs · `3` modelos | **`7` repos · `11` VMs · `14` modelos · `99` utilidades** |
| **Pruebas automatizadas** | `1` archivo de prueba | **`85` suites JVM · `498/498` aprobadas** (`0` fallos/errores) |
| **Interfaz y tema** | Interfaz Material 3 inicial | Modo **Claro/Oscuro/Sistema** auditado, `ThemeModeSelector`, `SettingsChoiceBottomSheet`, DS **Clinical Serenity** |
| **Localización** | Idioma base inicial | **5 idiomas completos** (`5.310` cadenas c/u: ES + es-rUS, EN, FR, IT, PT) |
| **Seguridad y Firestore** | Reglas familiares iniciales | **`3.375` líneas en producción** (`48` colecciones), `medication_log` transaccional, `medication_scope_locks`, `ShoppingScopePolicy` |
| **Portabilidad Android** | `5` APKs **debug** (`~26,8 MB`) | **`5` APKs release firmados** (`40,5–40,6 MB`, v2/v3, **alineación 16 KB**) |

---

## Novedades de la versión v1.0.1

- **Nuevos módulos:** Chat Familiar (multimedia/vídeo, reacciones, encuestas, mensajes programados), Terapias y pagos, Citas médicas, Directorio Médico, Lista e historial de compras, Notas y Papelera unificada, Centro de Reportes (PDF/PNG/JSON/TXT), Registro de auditoría y Centro Legal integrado.
- **Nuevas funciones:** Filtros combinables en Stock (en una fila desplazable), consulta de tratamientos asociados al editar medicamentos, conversión reversible **Personal ↔ Familiar ↔ Personal**, confirmación real al agregar medicamentos existentes, autocompletado de unidades en *«Repuesto»*, **Horario silencioso** (cruce de medianoche sin silenciar alertas médicas), **Frecuencia de recordatorios** (`PeriodicReminderWorker`) y monitor familiar en tiempo real (`FamilyMedicationNotifier`).
- **Mejoras UI/UX:** Auditoría global de modo oscuro, tarjetas `ThemeModeSelector`, `SettingsChoiceBottomSheet` unificado en 5 selectores de Ajustes, ventanas informativas (`ⓘ`) actualizadas y diseño responsivo para tabletas.
- **Mejoras técnicas y de alarmas:** Motor Etapa 2 de **4 avisos exactos por dosis** (`ANTES`, `HORA`, `PRE_CLOSE`, `POST_CLOSE`), canales inmutables `*_novib` conectados al interruptor de vibración, `ReminderRescheduleWorker`, verificación remota `6 s` (`isDoseAlreadyResolvedRemotely`) y `saveLogsIfAbsent` transaccional.
- **Correcciones:** Crash en Registro de auditoría (`AuditLogParser`), permisos de desvinculación de cuidadores en Firestore, inconsistencia de ámbito `MED3` en compras y `ShoppingScopePolicy`, cancelación selectiva por toma sin borrar otras alarmas y exclusión de `google-services.json` del repositorio.
- **Portabilidad y empaquetado:** 5 APKs release firmados (`arm64-v8a`, `armeabi-v7a`, `universal`, `x86`, `x86_64`) con `medfamily-release-v2.jks` (RSA 4096, v2/v3), `zipalign -P 16 4` y arranque real verificado en `POCO 2201116PG` (Android 13, `318 ms`, 0 fallos).

### Filosofía de desarrollo y evolución futura

MedFamilyApp prioriza **integridad de datos, resiliencia sin conexión, verificación en dispositivos reales y compatibilidad gratuita con Firebase Spark**. Las siguientes versiones —**NO implementadas en `v1.0.1`**— están previstas para el futuro:

- **Linux (escritorio):** futura versión KMP/Compose Multiplatform JVM (`DEB`, `AppImage`, `Flatpak`).
- **Windows (escritorio):** futura versión KMP/Compose Multiplatform JVM (`MSI`, `EXE`, ZIP portable).
- **Aplicación Web clínica:** futura PWA/SPA o evaluación Kotlin/Wasm, distinta del portal informativo actual en Netlify.
- Posible actualización futura a plan Blaze si se requieren notificaciones push FCM y tareas programadas en servidor.

Consulta [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) para los detalles de compilación, pruebas y evolución.

---

## Arquitectura técnica y tecnologías

MedFamilyApp `v1.0.1` es una **aplicación Android de módulo único (`:app`)** construida con Kotlin, Jetpack Compose, Material 3, factories manuales de ViewModel (sin Hilt) y Firebase (plan Spark).

<div align="center">
  <img src="docs/assets/architecture-v1.0.1.png" alt="Arquitectura Android MedFamilyApp v1.0.1" width="100%" />
</div>

| Capa / elemento | Especificación verificada |
| --- | --- |
| **Lenguaje / toolchain** | Kotlin `2.2.10` · Java `11` (`jvmToolchain(11)`) |
| **Sistema de compilación** | Gradle `9.4.1` · Android Gradle Plugin `9.2.1` · plugin Compose |
| **SDK Android** | `minSdk 26` (Android 8.0) · `targetSdk 35` (Android 15) · `compileSdk 35` |
| **UI y navegación** | Compose BOM `2025.05.01` · Material 3 · `navigation-compose 2.7.6` · `activity-compose 1.10.1` |
| **Asincronía y ciclo de vida** | `kotlinx-coroutines-android 1.7.3` · Flow / `StateFlow` · `lifecycle-runtime-ktx 2.9.1` |
| **Backend (plan Spark)** | Firebase BOM `32.7.0` (`auth-ktx`, `firestore-ktx`, `messaging-ktx` declarado) · `play-services-auth 21.0.0` |
| **Segundo plano y medios** | `work-runtime-ktx 2.9.0` · `AlarmManager` · `ForegroundService` · `Coil 2.7.0` · `Media3 1.6.1` · `emoji2-emojipicker 1.6.0` |
| **Seguridad y utilidades** | `zxcvbn 1.9.0` · `firestore.rules` (`3.375` líneas, `48` colecciones, `2` índices compuestos) |
| **Cloud Functions** | `functions/` existe en el repo (`7` archivos JS, `4` exports) como referencia — **NO desplegado** en Spark |
| **Soporte** | Envío HTTP POST desde `FeedbackRepository` a Google Apps Script → Telegram |
| **Librerías nativas** | `libandroidx.graphics.path.so` sin comprimir en las 4 ABIs (`extractNativeLibs=false`, alineación 16 KB) |

Detalle arquitectónico completo: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Requisitos mínimos del sistema

| Requisito | Valor verificado / orientación |
| --- | --- |
| **Sistema operativo** | Android **8.0 (API 26)** mínimo · Android **15 (API 35)** objetivo |
| **Android recomendado** | Android **10+** para modo oscuro moderno, canales de notificación y almacenamiento seguro |
| **Tamaño del paquete** | `~40,5–40,6 MB` de descarga APK (reservar espacio adicional para instalación, caché y reportes exportados) |
| **Conectividad** | Internet requerido para inicio de sesión, sincronización familiar, medios remotos y soporte; recordatorios personales operan localmente |
| **Permisos** | `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM`*, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` |

<sub>*`USE_EXACT_ALARM` se conserva intencionalmente para distribución directa (sideload); deberá revisarse antes de una futura publicación en Google Play.</sub>

### Compatibilidad de arquitecturas Android

| Arquitectura | Descripción | Dispositivos previstos |
| --- | --- | --- |
| **ARM64-v8a** | ARM de 64 bits | **Recomendado** — la mayoría de teléfonos y tabletas Android modernos (posteriores a 2015) |
| **ARMEABI-v7a** | ARM de 32 bits | Dispositivos Android antiguos compatibles de 32 bits |
| **Universal** | Multi-ABI todo en uno | Amplia compatibilidad cuando no se conoce la arquitectura |
| **x86** | Intel/AMD de 32 bits | Emuladores Android antiguos de 32 bits y entornos compatibles |
| **x86_64** | Intel/AMD de 64 bits | Emuladores Android modernos de 64 bits y entornos compatibles |

---

## Descarga e instalación

### Opción A — Descargas directas verificadas (GitHub Release `v1.0.1`)

Los 5 APKs firmados de v1.0.1 (`versionCode 2`, firma v2/v3 con `medfamily-release-v2.jks`, verificados con SHA-256) están adjuntos directamente en el Release oficial de GitHub:

| Distribución | Archivo | Tamaño | SHA-256 (resumen) | Descarga en GitHub Release |
| --- | --- | --- | --- | --- |
| **ARM64-v8a** *(Recomendado)* | `MedFamilyApp-v1.0.1-arm64-v8a.apk` | 40,5 MB | `D1CF26E3…4DFA7C82` | [Descargar APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-arm64-v8a.apk) |
| **ARMEABI-v7a** | `MedFamilyApp-v1.0.1-armeabi-v7a.apk` | 40,5 MB | `493F83C4…3EC2E3DE` | [Descargar APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-armeabi-v7a.apk) |
| **Universal** *(Todas las ABIs)* | `MedFamilyApp-v1.0.1-universal.apk` | 40,6 MB | `6244372E…DD7D4A45` | [Descargar APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-universal.apk) |
| **x86** *(emulador 32 bits)* | `MedFamilyApp-v1.0.1-x86.apk` | 40,5 MB | `42450AB0…38DCCA77` | [Descargar APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-x86.apk) |
| **x86_64** *(emulador 64 bits)* | `MedFamilyApp-v1.0.1-x86_64.apk` | 40,5 MB | `6FB0BC33…280DFC8` | [Descargar APK](https://github.com/ronnyfeliz/MedFamily/releases/download/v1.0.1/MedFamilyApp-v1.0.1-x86_64.apk) |

Las huellas SHA-256 completas de 64 caracteres están en [docs/INSTALLATION.md](docs/INSTALLATION.md).

### Opción B — Enlaces externos acortados (suministrados)

> **Aviso importante de verificación de enlaces (actualizado el 26/12/2026):** Se reemplazó el enlace roto (`HTTP 404`: `MedFamilyARM64`) por **`https://shrinkme.click/MedFamilyAppARM64`** en la fila de **ARM64-v8a**:
> - Los 4 enlaces `MedFamilyApp*` devuelven **`HTTP 200`** con el intersticial legítimo de **verificación humana / CAPTCHA de ShrinkMe.io** (sin errores `404` ni redirecciones circulares).
> - **ARMEABI-v7a** queda actualmente **sin enlace corto válido dedicado** (`MedFamilyAppARMEABI` devolvió `HTTP 404`) — utilice la **descarga directa de GitHub Release** anterior.
> - Debido al control de verificación humana de `shrinkme.click`, **no se pudo verificar automáticamente el archivo final** tras los enlaces cortos (no se eludieron bloqueos ni puertas anti-bot). Para descargas directas verificadas por SHA-256, use los **enlaces de GitHub Release** anteriores.

| Arquitectura | Archivo | Enlace externo | Estado verificado |
| --- | --- | --- | --- |
| **ARM64-v8a** | `MedFamilyApp-v1.0.1-arm64-v8a.apk` | https://shrinkme.click/MedFamilyAppARM64 | ✅ Operativo · Verificación humana (`HTTP 200`, destino no verificado) |
| **ARMEABI-v7a** | `MedFamilyApp-v1.0.1-armeabi-v7a.apk` | *Pendiente de enlace corto válido — use GitHub Release* | ⚠️ Sin enlace corto válido dedicado |
| **Universal** | `MedFamilyApp-v1.0.1-universal.apk` | https://shrinkme.click/MedFamilyAppUniversal | ✅ Operativo · Verificación humana (`HTTP 200`, destino no verificado) |
| **x86** | `MedFamilyApp-v1.0.1-x86.apk` | https://shrinkme.click/MedFamilyAppX86 | ✅ Operativo · Verificación humana (`HTTP 200`, destino no verificado) |
| **x86_64** | `MedFamilyApp-v1.0.1-x86_64.apk` | https://shrinkme.click/MedFamilyAppX8664 | ✅ Operativo · Verificación humana (`HTTP 200`, destino no verificado) |

### Pasos rápidos de instalación

1. **Elija el APK adecuado:** En dispositivos Android modernos descargue **`arm64-v8a`**. Si desconoce la arquitectura, descargue **`universal`**.
2. **Autorice la instalación si se solicita:** En Android 8+, abra el archivo descargado y permita *Instalar apps desconocidas* desde su navegador o gestor de archivos.
3. **Instale y abra:** Confirme la instalación, inicie sesión y conceda **Notificaciones**, **Alarmas exactas** y exclusión de ahorro de batería (accesos directos en **Ajustes**).
4. **Actualización desde firma antigua (`v1` o `debug`):** Android exige desinstalar la versión anterior una sola vez antes de instalar el APK firmado con `v2`. Los datos de su cuenta permanecen intactos en Cloud Firestore.

Guía detallada de detección de arquitectura y solución de problemas: [docs/INSTALLATION.md](docs/INSTALLATION.md).

---

## Sitio web oficial y enlaces útiles

- **Sitio web oficial – MedFamilyApp:** https://medfamily-app.netlify.app/
- **Releases oficiales en GitHub:** https://github.com/ronnyfeliz/MedFamily/releases
- **Sitio web oficial de Innovatech:** [INNOVATECH — Soluciones Tecnológicas en Baní, RD](https://innovatech1801.netlify.app/)
- **Centro Legal de Innovatech:** https://innovatech1801.netlify.app/legal/
- **Documentación del repositorio:** [Arquitectura](docs/ARCHITECTURE.md) · [Desarrollo](docs/DEVELOPMENT.md) · [Instalación](docs/INSTALLATION.md) · [Privacidad](docs/PRIVACY.md)

---

## Créditos y atribución a Innovatech

<div align="center">
  <img src="docs/assets/innovatech-logo.png" alt="Logotipo de Innovatech" width="140" />
</div>

### Desarrollado y mantenido por Innovatech

MedFamilyApp es un proyecto de software desarrollado bajo la iniciativa **Innovatech**, orientado a crear soluciones tecnológicas prácticas, integradas y accesibles.

- **Nombre comercial:** INNOVATECH (Baní, Peravia, República Dominicana)
- **Autor y mantenedor:** Ronny Feliz
- **Sitio web oficial:** [INNOVATECH — Soluciones Tecnológicas en Baní, RD](https://innovatech1801.netlify.app/)
- **Correo de contacto:** `innovatech.1801@gmail.com`

<sub>Nota: según el Centro Legal integrado en la aplicación (`InnovatechLegalContent.kt`), INNOVATECH opera de forma informal como persona física bajo este nombre comercial (sin RNC ni registro mercantil constituido).</sub>

---

## Copyright y propiedad intelectual

**Copyright © 2026 INNOVATECH. Todos los derechos reservados.**

(`© 2026 INNOVATECH. Baní, Peravia, República Dominicana`)

- **Licencia propietaria:** Consulte **[LICENSE](LICENSE)** (*Software propietario — Todos los derechos reservados*). Este proyecto **no** es de código abierto (`MIT`, `Apache`, `GPL`, etc. **no** aplican). La redistribución, modificación o uso comercial requieren autorización previa y por escrito de INNOVATECH, salvo lo dispuesto por la legislación aplicable.
- **Aviso oficial de propiedad intelectual:** https://innovatech1801.netlify.app/legal/propiedad-intelectual
- **Bibliotecas de terceros:** MedFamilyApp utiliza componentes y SDKs bajo sus respectivas licencias, incluidos Kotlin, AndroidX, Jetpack Compose, Material 3, Coroutines, Firebase Android SDK, Coil, Media3 ExoPlayer, AndroidX Emoji2 y `zxcvbn`.

---

## Política de privacidad y protección de datos

Consulte la documentación legal oficial de INNOVATECH antes de utilizar MedFamilyApp:

- **Política de privacidad corporativa:** https://innovatech1801.netlify.app/legal/privacidad
- **Seguridad y protección de datos:** https://innovatech1801.netlify.app/legal/seguridad
- **Términos y condiciones generales:** https://innovatech1801.netlify.app/legal/terminos
- **Aviso legal:** https://innovatech1801.netlify.app/legal/aviso-legal

Dado que la política corporativa vigente cubre de forma general los servicios de INNOVATECH e indica que aún no se ha publicado un aviso complementario específico por aplicación en `innovatech1801.netlify.app`, **[docs/PRIVACY.md](docs/PRIVACY.md)** incluye tanto el resumen técnico verificado como un **borrador de Aviso de Privacidad Complementario de MedFamilyApp v1.0.1**, listo para revisión y publicación formal antes de una futura subida a Google Play.

---

## Preguntas frecuentes, soporte y limitaciones conocidas

- **¿Por qué un cambio hecho por otro familiar no notifica al instante si la app fue cerrada por completo?**
  Producción opera en el **plan gratuito Firebase Spark**, sin Cloud Functions ni push FCM de servidor desplegados. Los avisos en tiempo real se emiten mediante `FamilyMedicationNotifier` con la app activa o viva en segundo plano; si se cerró, la cancelación remota se valida justo antes de disparar la alarma (`6 s`) y los cambios se sincronizan al reabrir.
- **¿Por qué solicita exención de ahorro de batería y alarmas exactas?**
  Algunos fabricantes (por ejemplo Xiaomi/MIUI o Samsung) retrasan recordatorios en segundo plano. **Ajustes** incluye accesos directos para configurar ambos permisos.
- **¿Existe versión para Linux, Windows o Web?**
  No. `v1.0.1` es **exclusivamente Android**. Linux, Windows y una aplicación Web clínica figuran como **versiones futuras**.
- **¿Por qué no hay enlace de Google Play todavía?**
  `v1.0.1` se distribuye directamente mediante APKs firmados. Antes de una eventual publicación en Google Play se revisarán `USE_EXACT_ALARM` y Play App Signing.

---

## Contacto y soporte

- **Soporte dentro de la app:** **Ajustes → Comentarios / Soporte** (envío seguro mediante Google Apps Script → Telegram).
- **Correo:** `innovatech.1801@gmail.com`
- **Web oficial del producto:** https://medfamily-app.netlify.app/
- **Web de Innovatech:** [INNOVATECH — Soluciones Tecnológicas en Baní, RD](https://innovatech1801.netlify.app/)

---

<div align="center">
  <sub>Hecho con dedicación por <strong>INNOVATECH</strong> · MedFamilyApp v1.0.1 · Copyright © 2026 INNOVATECH. Todos los derechos reservados.</sub>
</div>
