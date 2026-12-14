# Bonbon Bloom — Release Build, Signing & Toolchain Verification

**Package:** `com.aistudio.bonbonbloom.qyjzvw`  
**Version:** `12.11.36` (Version Code: `121136`)  
**Compile SDK:** 36 | **Target SDK:** 36 | **Min SDK:** 24  
**Audit Date:** 2026-12-14  

---

## 1. Verified Release Deliverables

| Deliverable | File Path | File Size | SHA-256 Checksum |
| :--- | :--- | :--- | :--- |
| **Google Play AAB** | `app/build/outputs/bundle/release/BonbonBloom-release.aab` | 18,248,765 bytes (17.40 MB) | `773f23f33e2c5a160d0df709f3679bc0d21536765551a3dadc09d81d16a44839` |
| **Universal Release APK** | `app/build/outputs/apk/release/BonbonBloom-release.apk` | 10,984,011 bytes (10.48 MB) | `123d31635fc2311789a4a56b216bb86b8544d46f2b9468281326fb19a4f9174d` |
| **Public Download APK** | `public/BonbonBloom.apk` | 10,984,011 bytes (10.48 MB) | `123d31635fc2311789a4a56b216bb86b8544d46f2b9468281326fb19a4f9174d` |
| **Public Download AAB** | `public/BonbonBloom-release.aab` | 18,248,765 bytes (17.40 MB) | `773f23f33e2c5a160d0df709f3679bc0d21536765551a3dadc09d81d16a44839` |
| **Native Debug Symbols** | `public/native-debug-symbols.zip` | 983,727 bytes (0.94 MB) | `211919d8d10e3c0980da1fb04d933bed8c6a047b88c7bd33ed728784f3aa6c46` |

**Embedded Play Console Verification (`BonbonBloom-release.aab`):**
- R8 ProGuard Deobfuscation Map (`BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map`): **1 embedded**
- Native Debug Symbol Tables (`BUNDLE-METADATA/com.android.tools.build.debugsymbols/...`): **16 embedded** (includes Sentry NDK symbols)
- Sentry Crash/ANR/NDK SDK (`io.sentry:sentry-android:8.14.0`): **Integrated via `BuildConfig.SENTRY_DSN` with PII scrubbing**
- Live Production AdMob App ID (`ca-app-pub-9950623744691218~4994758991`): **Verified in merged release manifest**
- Firebase OAuth SHA-1 Certificates: **All 3 verified** (Play App Signing, Upload Key, Debug Key)
- Android 15/16 Edge-to-Edge (`enableEdgeToEdge` + `SystemBarStyle`): **Verified**
- Automated Test Verification: **90/90 pure-JVM unit & integration tests passing** across 8 suites

---

## 2. Signing Certificate Verification

Verified with `apksigner verify --verbose --print-certs` and `jarsigner -verify`:

* **Signer:** `CN=NOVARO TECHNOLOGIES, OU=Mobile Games, O=Novaro Technologies, C=US`
* **Algorithm:** `SHA384withRSA` (2048-bit RSA key)
* **Validity:** Valid until Thursday, March 26, 2054
* **Certificate SHA-1:** `0E:C8:79:CD:DA:4D:99:C7:64:C5:86:8C:86:8C:F9:7B:2A:25:D6:1B`
* **Certificate SHA-256:** `09:43:0A:BB:D1:CC:90:4F:DF:1B:93:38:F6:47:55:1F:82:43:63:D2:A0:04:17:E3:71:01:F3:8E:26:0D:20:B6`
* **APK Signature Scheme:** V2 (Full APK Signature Scheme v2) verified.

---

## 3. Toolchain & Runtime Alignment

* **Gradle:** 9.3.1
* **Kotlin:** 2.2.10
* **Android Gradle Plugin:** 9.1.1 (built-in Kotlin support + Compose plugin)
* **Java:** OpenJDK 21 (Temurin)
* **16 KB Memory Page Compatibility:** Verified compliant with modern 16 KB memory page architectures.
* **ProGuard / R8:** Rules preserved in `proguard-rules.pro`.
* **CI/CD:** GitHub Actions configured in `.github/workflows/android-build-release.yml` with automated unit testing, release APK compilation, and Google Play AAB bundle assembly.
