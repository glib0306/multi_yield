# High-Yield Farming

An offline Android app that brings an agricultural institute's knowledge base, forecasts, field measurement and farm records to farmers' phones. It has **no Internet permission**: everything is exchanged as signed files over USB, SD card or a local network.

<p align="center">
  <img src="docs/userguide/img_s/home.jpg" width="200" alt="Home screen">
  <img src="docs/userguide/img_s/forecast.jpg" width="200" alt="Forecast">
  <img src="docs/userguide/img_s/image.jpg" width="200" alt="Image measurement">
  <img src="docs/userguide/img_s/license.jpg" width="200" alt="License with QR code">
</p>

📘 **User guide:** [`userguide.pdf`](userguide.pdf) (30 pages, for farmers, extension officers and institute administrators)

## Features

| Area | What it does |
|---|---|
| Knowledge | Crop guides, pest and disease sheets, best practices, pesticide manual, a library with a built-in PDF reader, full-text search (SQLite FTS4) |
| Question Service | Offline assistant that answers from the local knowledge base and cites its sources. Encrypted expert requests (`.hyfquery`) and signed answers (`.hyfanswer`) |
| Forecasts | Imported weather forecasts, crop-stage estimates, weather-rule pest risk, FAO-56 (Hargreaves ET0 × Kc) irrigation advice from your own sensor data |
| Measurement | Sensor readings, the phone's light sensor, photo colour indices (ExG, DGCI), leaf area, grain count, calibrated length/height. Every photo goes through a rotate/crop step first |
| Farm records | Fields, activities, crop diary, yields; GIS map with GPS survey, GeoJSON import/export and georeferenced base maps |
| Sensors | Sensor map, trends and local alert rules. Data arrives by CSV, or by a live **Bluetooth SPP** or **USB-OTG CDC-ACM** link |
| Data exchange | CSV import with column mapping, CSV export, encrypted backups (AES-256-GCM), automatic restore points |
| Packages | ECDSA P-256 signed packages for knowledge, forecasts, catalogues, books, maps, AI Q&A, app updates and key rotation/revocation, with conflict review and rollback |
| Licensing | Licences bound to a 16-digit installation ID, delivered as a `.hyflicense` file or as a **QR code image**; tamper-sealed clock check |

The UI is built in code with the plain Android framework (no AndroidX), Material Round icons and photo-based cards.

## Repository layout

```
app/                    Android app (Java)
  src/main/java/org/hyf/farming/
    core/               crypto, packages, licensing, QR encoder/decoder, serial link, geo, backup
    data/               SQLite schema and migrations, agronomy models
    screens/            one Activity per module
    ui/                 UI helpers, widgets (carousel, charts, map, region selector)
tools/
  HyfSigner.java        institute signing tool (licences, packages, keys, vouchers, updates)
  licenseqr/            Windows licence QR generator source (Swing GUI + exe launcher)
  dev-keys/             public development keys only (private keys are not in the repo)
QR/                     built licence QR generator (HyfLicenseQR.exe), see QR/README.md
docs/userguide/         HTML source of the user guide and its screenshots
userguide.pdf           the user guide
```

## Building the app

Requirements: JDK 11 (Android Studio's bundled runtime works), Android SDK with platform 28. The project uses Gradle 5.4.1 (wrapper) and Android Gradle Plugin 3.4.0.

```bash
./gradlew assembleDebug            # add --offline once dependencies are cached
# APK: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- minSdk 26 (Android 8.0), targetSdk 28, application ID `org.hyf.farming`.
- Unit tests (39 JVM tests: QR, sensor parsing, CSV, geometry, backup crypto, FAO-56 radiation): `./gradlew testDebugUnitTest`.
- Signed release APK: create a keystore once (`keytool -genkeypair -keystore release.jks -alias hyf -keyalg RSA -keysize 3072 -validity 10000`), copy `keystore.properties.example` to `keystore.properties` (git-ignored), fill it in, then run `./gradlew assembleRelease`. Keep the keystore safe: every later update must be signed with the same key. Without `keystore.properties` the release APK is built unsigned.
- Create `local.properties` with `sdk.dir=...` if Android Studio has not done so.
- Debug builds accept `adb shell am start -n org.hyf.farming/.screens.SplashActivity --es hyf.goto ForecastActivity --ei tab 1` to open a screen directly (used for documentation screenshots). Release builds ignore it.

## Signing keys

The app verifies every licence and package against the public key in `app/src/main/res/raw/institution_pub.txt`. **Generate your own keys before any real distribution:**

```bash
java tools/HyfSigner.java genkey keys/
cp keys/public.b64 app/src/main/res/raw/institution_pub.txt
```

`genkey` creates a signing pair (`private.pk8.b64` / `public.b64`) and an encryption pair for expert requests (`enc_private.pk8.b64` / `enc_public.b64`). Keep the private keys on an offline PC. Anyone who has them can issue licences and packages that the app accepts. `.gitignore` keeps `*.pk8.b64` out of the repository.

## Institute tools

### HyfSigner (command line, JDK 11+)

```bash
java tools/HyfSigner.java license <private.pk8.b64> <installationId> forecast,question <from> <until> <serial> out.hyflicense
java tools/HyfSigner.java pack    <private.pk8.b64> book payload.json files/ out.hyfbook
java tools/HyfSigner.java keys    <private.pk8.b64> KEYS-2027-01 out.hyfkeys --add new/public.b64 --revoke-license LIC-42
java tools/HyfSigner.java verify  <public.b64> some.package
```

It also supports `sign`, `answer`, `open`, `voucher`, `update` and `kid`. Signing commands take `--kid <public.b64>` after a key rotation. Run it with no arguments for usage, or see chapter 13 of the user guide.

### Licence QR Generator (Windows)

<img src="docs/userguide/img_s/generator.jpg" width="520" alt="Licence QR Generator">

Signs a licence for one installation and saves it as a 1-bit QR image (`.bmp`, ~40 KB) plus a `.hyflicense` file, and logs it in `issued_licenses.csv`. Before saving, it reads the QR code back from the image and verifies the signature. Farmers import either file under *My Account › License › Import license*.

```bash
bash tools/licenseqr/build.sh QR   # Git Bash; needs JDK 11+ and Windows' built-in .NET csc.exe
# -> QR/HyfLicenseQR/HyfLicenseQR.exe  (+ app/ and a bundled Java runtime)
# -> QR/HyfLicenseQR.zip
```

Without an argument the build goes to `tools/licenseqr/dist/`. The built files are not in Git (about 160 MB).

The tool reuses the app's `core/Qr.java` (the Android-only part is stripped at build time). Batch mode:
`runtime\bin\java -jar app\HyfLicenseQR.jar --cli <private> <public|-> <id> <ents> <from> <until> <serial> <outDir>`.

## Sensor nodes

For the live link, a node sends one text line per reading:

```
ID=S-01,T=24.5,H=61,SM=32,PH=6.4,EC=1.2,L=18000,CO2=420,RAIN=0,WIND=2.1
```

Bluetooth nodes need the Serial Port Profile (HC-05/06, ESP32 BluetoothSerial). USB nodes must be CDC-ACM (Arduino Uno/Leonardo/Micro, ESP32-S2/S3 native USB, Raspberry Pi Pico). CH340 and CP210x adapters are not supported. Values are range-checked and stored at most once a minute per sensor. See appendix C of the user guide.

## Testing status

- Verified on an Android emulator: all screens, licence import from a generated QR image, package import, carousel controls, light sensor.
- QR encoder/decoder: bit-exact against the Python `qrcode` reference library for levels L and M up to version 40. Decodes reference PNG/BMP images at various scales, and rejects tampered images.
- **Not yet tested on hardware:** the Bluetooth and USB serial links (the emulator has neither), and calibrated length measurement on a real photo.
- An "application not responding" event was seen once in an earlier emulator session; its cause was not identified, and it has not recurred.

## Licence

No licence has been chosen for this repository yet. The bundled Java runtime in the generator's build output is OpenJDK (GPLv2 with Classpath Exception).
