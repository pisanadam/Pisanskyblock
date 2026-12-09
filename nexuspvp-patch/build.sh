#!/bin/bash
# NexusPvP-modern.jar (orijinal) + Pisan Arcade => NexusPvP-modern-pisan.jar
# Kullanim: ./build.sh <orijinal NexusPvP-modern.jar> <paper-api classpath>
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
ORIG="$1"; CP="$2"
OUT="$HERE/build"; rm -rf "$OUT"; mkdir -p "$OUT/classes"
javac -nowarn -proc:none --release 21 -encoding UTF-8 -d "$OUT/classes" -cp "$CP:$ORIG" $(find "$HERE/src" -name '*.java')
cp "$ORIG" "$OUT/NexusPvP-modern-pisan.jar"
cp "$HERE/plugin.yml" "$OUT/classes/plugin.yml"
(cd "$OUT/classes" && zip -q -r "$OUT/NexusPvP-modern-pisan.jar" .)
echo "built $OUT/NexusPvP-modern-pisan.jar"
