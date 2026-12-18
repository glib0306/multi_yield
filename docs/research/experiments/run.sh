#!/usr/bin/env bash
# Reproduces the evaluation in docs/research (thesis chapter 9, paper section 5).
# Needs a JDK 11+ (javac, java). Usage: bash docs/research/experiments/run.sh [section]
# section: all | retrieval | irrigation | pest | image | qr | crypto   (default all)
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$HERE/../../../app/src/main/java/org/hyf/farming"
WORK="$HERE/build"
mkdir -p "$WORK/src/org/hyf/farming/data" "$WORK/src/org/hyf/farming/core" "$WORK/src/org/hyf/farming/measure" "$WORK/src/org/hyf/farming/ai"
cp -r "$HERE/src/." "$WORK/src/"
# the app's own classes, unchanged
cp "$APP/data/Agro.java" "$APP/data/Row.java" "$WORK/src/org/hyf/farming/data/"
cp "$APP/core/Dates.java" "$WORK/src/org/hyf/farming/core/"
cp "$APP/measure/ImageMeasure.java" "$WORK/src/org/hyf/farming/measure/"
cp "$APP/ai/LocalAssistant.java" "$WORK/src/org/hyf/farming/ai/"
# Qr.java without its Android-only section (bitmap helpers)
sed '/\/\/ ANDROID-BEGIN/,/\/\/ ANDROID-END/d' "$APP/core/Qr.java" | grep -v '^import android' > "$WORK/src/org/hyf/farming/core/Qr.java"
javac -encoding UTF-8 -nowarn -d "$WORK/classes" $(find "$WORK/src" -name '*.java')
cp "$HERE/articles.tsv" "$HERE/questions.tsv" "$WORK/"
java -Xmx2g -cp "$WORK/classes" Experiments "$WORK" "${1:-all}"
echo "Results: $WORK/results.tsv"
