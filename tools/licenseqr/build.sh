#!/usr/bin/env bash
# Builds dist/HyfLicenseQR/ (HyfLicenseQR.exe + app/HyfLicenseQR.jar + runtime/) and dist/HyfLicenseQR.zip.
# Needs: JDK 11+ (javac, jar, jlink) and the .NET Framework csc.exe that ships with Windows. Run from Git Bash.
set -euo pipefail
cd "$(dirname "$0")"
JDK="${JDK:-/c/Program Files/Android/Android Studio/jre}"
CSC="${CSC:-/c/Windows/Microsoft.NET/Framework64/v4.0.30319/csc.exe}"
QR=../../app/src/main/java/org/hyf/farming/core/Qr.java

rm -rf build dist
mkdir -p build/src/org/hyf/farming/core build/classes dist/HyfLicenseQR/app
# reuse the app's QR encoder/decoder, minus its Android-only part
sed -e '/ANDROID-BEGIN/,/ANDROID-END/d' -e '/^import android/d' "$QR" > build/src/org/hyf/farming/core/Qr.java
cp src/HyfLicenseQR.java build/src/

"$JDK/bin/javac" -encoding UTF-8 --release 11 -d build/classes build/src/org/hyf/farming/core/Qr.java build/src/HyfLicenseQR.java
printf 'Main-Class: HyfLicenseQR\n' > build/manifest.txt
"$JDK/bin/jar" cfm dist/HyfLicenseQR/app/HyfLicenseQR.jar build/manifest.txt -C build/classes .

# private Java runtime. jlink needs the JDK's jmods folder; Android Studio's runtime has none, so when it is
# missing the whole runtime (OpenJDK 11, GPLv2 + Classpath Exception, ~90 MB) is bundled instead.
if [ -d "$JDK/jmods" ]; then
  "$JDK/bin/jlink" --module-path "$JDK/jmods" --add-modules java.base,java.desktop,java.prefs,jdk.crypto.ec       --strip-debug --no-header-files --no-man-pages --compress=2 --output dist/HyfLicenseQR/runtime
else
  cp -r "$JDK" dist/HyfLicenseQR/runtime
fi

"$CSC" -nologo -target:winexe -optimize+ -out:dist/HyfLicenseQR/HyfLicenseQR.exe -r:System.Windows.Forms.dll "$(cygpath -w launcher/Launcher.cs)"
cp README.txt dist/HyfLicenseQR/
(cd dist && powershell -NoProfile -Command "Compress-Archive -Path HyfLicenseQR -DestinationPath HyfLicenseQR.zip -Force")
echo "Built $(pwd)/dist/HyfLicenseQR/HyfLicenseQR.exe and dist/HyfLicenseQR.zip"
