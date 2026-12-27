# MedFamilyApp v1.0.1 — Installation & Checksum Guide / Guía de Instalación y Hashes

[🇺🇸 English](../README.md) | [🇪🇸 Español](../README.es.md)

## Official Signed APKs (`versionCode 2` · `commit a7e1187`)

All 5 packages are genuine multi-ABI / universal release APKs aligned with `zipalign -P 16 4` (16 KB page-size ready) and signed with APK Signature Scheme **v2 and v3** (`v1 = false`) using `medfamily-release-v2.jks` (`RSA 4096`, `PKCS12`).

| Architecture | Filename | Bytes | Size | Full SHA-256 |
| --- | --- | ---: | ---: | --- |
| **ARM64-v8a** *(Recommended)* | `MedFamilyApp-v1.0.1-arm64-v8a.apk` | `40,529,154` | 40.5 MB | `D1CF26E343F75AB7380F9346E99A3957935F6B199D4F279B3903F8914DFA7C82` |
| **ARMEABI-v7a** | `MedFamilyApp-v1.0.1-armeabi-v7a.apk` | `40,526,312` | 40.5 MB | `493F83C4ABE70F242CD5A4CB652F49490200E7168A3742DB22272CA43EC2E3DE` |
| **Universal** | `MedFamilyApp-v1.0.1-universal.apk` | `40,579,227` | 40.6 MB | `6244372E9DEB9CA5252105AD44E20FC5B90E6E7DD504A813CFE98483DD7D4A45` |
| **x86** | `MedFamilyApp-v1.0.1-x86.apk` | `40,528,336` | 40.5 MB | `42450AB0316185391FFE87B41D564E6C8A10F5ACFF3A30A5DC6A51D138DCCA77` |
| **x86_64** | `MedFamilyApp-v1.0.1-x86_64.apk` | `40,529,815` | 40.5 MB | `6FB0BC330193F82F69A6EAE1CC88A5A68484354D50C92472ED14D3D15280DFC8` |

### Public Signing Certificate Fingerprints

- **SHA-1:** `47:8A:41:E1:E5:6A:52:4A:2A:5D:80:3E:4A:0F:1E:F5:A0:1A:6A:AE`
- **SHA-256:** `8E:68:75:7C:26:EF:D8:8D:AD:8D:29:3A:50:A2:95:E5:12:2B:06:15:49:96:69:D7:53:45:10:F4:A1:8C:6D:7F`
- **DN:** `CN=MedFamily, OU=Innovatech, O=Innovatech, C=DO`

## Verify Your Download

- **Windows PowerShell:** `Get-FileHash -Algorithm SHA256 .\MedFamilyApp-v1.0.1-arm64-v8a.apk`
- **Linux / macOS:** `sha256sum MedFamilyApp-v1.0.1-arm64-v8a.apk`

## How to Identify Your Device Architecture

- **Most Android phones/tablets since 2015:** `arm64-v8a` (recommended).
- **Older 32-bit ARM devices:** `armeabi-v7a`.
- **Android emulators on PC/Mac (Intel/AMD):** `x86_64` (modern) or `x86` (legacy 32-bit).
- **Unsure:** download **`MedFamilyApp-v1.0.1-universal.apk`**.
- **Via ADB:** `adb shell getprop ro.product.cpu.abi`

## Step-by-Step Installation

1. Download the matching APK from the [GitHub Release v1.0.1](https://github.com/ronnyfeliz/MedFamily/releases/tag/v1.0.1).
2. *(Optional)* Compare its SHA-256 checksum against the table above.
3. Open the `.apk` file on your Android device.
4. If prompted, enable **Install unknown apps** for your browser or file manager.
5. Tap **Install**, then **Open**.
6. Sign in with your individual account, then open **Settings** to grant **Notifications**, **Exact Alarms**, and disable battery optimization for reliable 4-slot reminders.

### Troubleshooting

- **"App not installed" / signature conflict:** If you previously installed a `debug` APK or an older `v1`-signed build, uninstall it once before installing `v1.0.1`. Your cloud records remain safely stored in Firestore.
- **Delayed medication alarms:** Verify Android **Exact Alarms** permission and set Battery Saver to **Unrestricted / No restrictions** (important on Xiaomi/MIUI, Huawei, Oppo, and Samsung devices).
- **External `shrinkme.click` links:** The 4 active shortened links (`MedFamilyAppARM64`, `MedFamilyAppUniversal`, `MedFamilyAppX86`, `MedFamilyAppX8664`) return `HTTP 200` (ShrinkMe human verification / CAPTCHA interstitial; destination files behind the gate were not auto-verified). The old `MedFamilyARM64` (`HTTP 404`) link was removed, and `MedFamilyAppARMEABI` returned `HTTP 404` — no dedicated short link exists for `armeabi-v7a`, so use the direct GitHub Release APK assets above. See [README.md](../README.md#option-b--external-shortened-distribution-links-supplied).
