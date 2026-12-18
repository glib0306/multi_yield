#!/usr/bin/env bash
# Builds the HYF License QR Generator:
#   <out>/HyfLicenseQR/  (HyfLicenseQR.exe + app/HyfLicenseQR.jar + runtime/)  and  <out>/HyfLicenseQR.zip
# Usage (Git Bash):  bash tools/licenseqr/build.sh [outDir]      default outDir: tools/licenseqr/dist
#   e.g.             bash tools/licenseqr/build.sh QR             -> QR/HyfLicenseQR/HyfLicenseQR.exe
# Needs: JDK 11+ (javac, jar; jlink if the JDK has jmods) and the .NET Framework csc.exe that ships with Windows.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
HERE="$ROOT/tools/licenseqr"
OUT="${1:-$HERE/dist}"
case "$OUT" in /*|[A-Za-z]:*) ;; *) OUT="$(pwd)/$OUT" ;; esac
JDK="${JDK:-/c/Program Files/Android/Android Studio/jre}"
CSC="${CSC:-/c/Windows/Microsoft.NET/Framework64/v4.0.30319/csc.exe}"
QR="$ROOT/app/src/main/java/org/hyf/farming/core/Qr.java"
BUILD="$HERE/build"
APP="$OUT/HyfLicenseQR"

rm -rf "$BUILD" "$APP" "$OUT/HyfLicenseQR.zip"
mkdir -p "$BUILD/src/org/hyf/farming/core" "$BUILD/classes" "$APP/app"
# reuse the app's QR encoder/decoder, minus its Android-only part
sed -e '/ANDROID-BEGIN/,/ANDROID-END/d' -e '/^import android/d' "$QR" > "$BUILD/src/org/hyf/farming/core/Qr.java"
cp "$HERE/src/HyfLicenseQR.java" "$BUILD/src/"

"$JDK/bin/javac" -encoding UTF-8 --release 11 -d "$BUILD/classes" "$BUILD/src/org/hyf/farming/core/Qr.java" "$BUILD/src/HyfLicenseQR.java"
printf 'Main-Class: HyfLicenseQR\n' > "$BUILD/manifest.txt"
"$JDK/bin/jar" cfm "$APP/app/HyfLicenseQR.jar" "$BUILD/manifest.txt" -C "$BUILD/classes" .

# private Java runtime. jlink needs the JDK's jmods folder; Android Studio's runtime has none, so when it is
# missing the whole runtime (OpenJDK 11, GPLv2 + Classpath Exception, ~90 MB) is bundled instead.
if [ -d "$JDK/jmods" ]; then
  "$JDK/bin/jlink" --module-path "$JDK/jmods" --add-modules java.base,java.desktop,java.prefs,jdk.crypto.ec \
      --strip-debug --no-header-files --no-man-pages --compress=2 --output "$APP/runtime"
else
  cp -r "$JDK" "$APP/runtime"
fi

"$CSC" -nologo -target:winexe -optimize+ -out:"$(cygpath -w "$APP/HyfLicenseQR.exe")" -r:System.Windows.Forms.dll "$(cygpath -w "$HERE/launcher/Launcher.cs")"
cp "$HERE/README.txt" "$APP/"
(cd "$OUT" && powershell -NoProfile -Command "Compress-Archive -Path HyfLicenseQR -DestinationPath HyfLicenseQR.zip -Force")
echo "Built $APP/HyfLicenseQR.exe and $OUT/HyfLicenseQR.zip"
