#!/bin/bash
# NexusPvP-legacy.jar (canli 1.6.6) + Pisan yamalari => NexusPvP-legacy-pisan.jar
#  - legacy/src: NexusPlugin (canli jar'dan acilip Takim Oyunlari kancalari eklendi) + Arcade (1.8 Bed Wars / Sky Wars)
#  - common: TeamQueues (takimli PvP siralari, modern ile ortak)
# Kullanim: ./build-legacy.sh <canli NexusPvP-legacy.jar> <paperspigot-api-1.8.8 jar>
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
ORIG="$1"; API="$2"
OUT="$HERE/build-legacy"; rm -rf "$OUT"; mkdir -p "$OUT/classes"
javac -nowarn -proc:none --release 8 -encoding UTF-8 -d "$OUT/classes" -cp "$API:$ORIG" \
  "$HERE"/legacy/src/dev/nexuspvp/*.java "$HERE"/common/dev/nexuspvp/*.java
cp "$ORIG" "$OUT/NexusPvP-legacy-pisan.jar"
(cd "$OUT/classes" && zip -q -r "$OUT/NexusPvP-legacy-pisan.jar" .)
echo "built $OUT/NexusPvP-legacy-pisan.jar"
