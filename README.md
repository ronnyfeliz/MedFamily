# MedFamily

Aplicación Android desarrollada por **Innovatech** para la gestión colaborativa de tratamientos médicos familiares, inventario centralizado de medicamentos, terapias, pacientes, citas, notas, reportes y chat familiar sincronizado en tiempo real con Firebase.

- **Versión actual:** `1.0.1` (`versionCode = 2`)
- **Identificador de paquete:** `com.feliz.medfamilia`
- **Plataforma:** Android (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`)
- **Autor:** Ronny Feliz (Innovatech)
- **Web oficial:** https://medfamily-app.netlify.app/

---

## Características principales

- **Inventario centralizado de medicamentos:** catálogo independiente de tratamientos, entradas/salidas/ajustes, reposición con autocompletado real, filtros combinables e historial de movimientos.
- **Tratamientos y dosificaciones:** dosis fija, progresiva, intermitente, calendario personalizado, PRN, fases, herencia de visibilidad (personal/familiar) y conversión reversible.
- **Administración y trazabilidad:** registro de tomas, reversiones con justificación obligatoria, tomas fuera de horario con motivo, cola offline por usuario y cierre automático tras 24 h.
- **Pacientes, terapias y citas médicas:** perfiles multifamiliares con aislamiento de datos, agenda consolidada y recordatorios locales.
- **Lista de compras y reportes:** recepción de compras en inventario sin doble suma y exportación en PDF, PNG, JSON y TXT.
- **Chat familiar y notas:** mensajería en tiempo real, adjuntos, encuestas, programación de apertura/cierre, notas organizadas y papelera.
- **Accesibilidad e idiomas:** tema Claro, Oscuro y Sistema; 5 idiomas implementados (`es`, `en`, `fr`, `it`, `pt`).

---

## Requisitos

- **Android Studio** compatible con AGP `9.2.1` / Kotlin `2.2.10` / Gradle `9.4.1`
- **JDK 11** (toolchain configurado en Gradle)
- **Android SDK 35**
- **Node.js** (opcional, para ejecutar pruebas de reglas de Firestore con el emulador)
- Proyecto **Firebase** (`Authentication` + `Cloud Firestore`)

---

## Configuración local

1. **Archivo `local.properties`** (ignorado por Git; nunca se versiona):
   ```properties
   sdk.dir=RUTA_AL_ANDROID_SDK
   FEEDBACK_APP_KEY=TU_CLAVE_LOCAL_DE_FEEDBACK
   # Opcional si deseas sobreescribir el endpoint por defecto:
   # FEEDBACK_ENDPOINT_URL=https://...
   ```
2. **Archivo `app/google-services.json`** (ignorado por Git):
   - Descárgalo desde **Firebase Console → Project Settings → App Android (`com.feliz.medfamilia`)**.
   - Asegúrate de registrar la huella **SHA-1** / **SHA-256** del keystore que vayas a utilizar para que **Google Sign-In** funcione correctamente.
3. **Firma de Release (producción):**
   - No guardes archivos `.jks`/`.keystore` ni contraseñas dentro del repositorio ni en `build.gradle.kts`.
   - Almacena el keystore fuera del proyecto y pasa la ruta, alias y contraseñas mediante variables de entorno o propiedades locales ignoradas por Git.

---

## Estructura del proyecto

```text
.
├── app/
│   ├── src/main/java/com/feliz/medfamilia/
│   │   ├── data/          # Modelos, repositorios Firebase y contenido legal
│   │   ├── domain/        # Resolución de horarios y lógica de dominio
│   │   ├── receiver/      # BootCompletedReceiver, AlarmReceiver, acciones de chat
│   │   ├── service/       # MedicationForegroundService
│   │   ├── ui/            # Pantallas Compose, componentes, sistema de diseño y tema
│   │   └── util/          # Políticas, exportadores, notificaciones e i18n
│   ├── src/main/res/      # Layouts, drawables, sonidos (raw/), strings (5 idiomas) y XML
│   ├── src/test/          # Pruebas unitarias JVM (82 suites)
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── functions/             # Código fuente de Cloud Functions (referencia; plan Spark)
├── tests/firestore-rules/ # Pruebas de reglas de Firestore en emulador
├── gradle/                # Wrapper y catálogo de versiones (libs.versions.toml)
├── firebase.json
├── firebase.emulator.json
├── firestore.rules
├── firestore.indexes.json
└── database.rules.json
```

---

## Compilación y pruebas

En Windows PowerShell (usar `--no-parallel` si la RAM del daemon JVM es de 2 GB):

```powershell
# Compilar Debug y ejecutar pruebas unitarias
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --no-daemon --no-parallel

# Compilar Release (sin firmar hasta configurar signingConfigs)
.\gradlew.bat :app:assembleRelease --no-daemon --no-parallel

# Análisis estático Lint
.\gradlew.bat :app:lintDebug --no-daemon
```

Último resultado verificado (`2026-12-26`):
- `:app:assembleDebug`: aprobado (`app-universal-debug.apk`, `53,666,021` B)
- `:app:testDebugUnitTest`: **82 suites, 474/474 aprobadas**
- `:app:lintVitalRelease`: **0 errores (`No issues found.`)**
- `:app:assembleRelease`: aprobado sin firmar (`app-universal-release-unsigned.apk`, `40,454,555` B)

### Pruebas de reglas de Firestore (emulador)

```powershell
cd tests\firestore-rules
npm install
npm test
```

> **Importante:** verifica siempre qué ruleset está publicado en producción antes de ejecutar `firebase deploy --only firestore:rules`. El archivo local `firestore.rules` puede contener cambios pendientes aún no aprobados para despliegue.

---

## Despliegue y distribución

- **Android APK:** la variante `splits.abi` genera APKs por arquitectura y un APK universal (`app-universal-*.apk`). Actualmente la distribución de pruebas se realiza de forma manual (FTP local) con APK de depuración firmado; para distribución oficial se requiere un keystore de producción y registrar su SHA-1/SHA-256 en Firebase.
- **Aviso legal:** no se debe confundir subir el código fuente a GitHub con publicar la aplicación o desplegar reglas en Firebase.

---

## Aviso médico

MedFamily es una herramienta de apoyo para la organización y el seguimiento de tratamientos médicos. No sustituye el criterio ni las indicaciones de profesionales de la salud.
