#!/bin/bash
# NexusPvP-modern.jar (orijinal) + Pisan yamalari => NexusPvP-modern-pisan.jar
#  - AutoEvents (otomatik etkinlikler)
#  - Takim Oyunlari: BedWars + SkyWars. Kaynak pisanarcade/ ile ORTAK; paket adi derlemede degistirilir.
#  - NexusPlugin sinifi taban jar'dakiyle ayni kalir (canli 1.6.8-pisan2 Arcade kancalarini zaten iceriyor).
# Kullanim: ./build.sh <orijinal NexusPvP-modern.jar> <paper-api classpath>
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
ARC="$HERE/../pisanarcade/src/main/java/com/pisan/arcade"
ORIG="$1"; CP="$2"
OUT="$HERE/build"; rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/src/dev/nexuspvp"
cp "$HERE"/src/dev/nexuspvp/*.java "$HERE"/common/dev/nexuspvp/*.java "$OUT/src/dev/nexuspvp/"
for f in "$ARC"/*.java; do
  case "$(basename "$f")" in ArcadePlugin.java|ArcadeHub.java|ArcadeDecor.java|Menus.java|SkywarsLoot.java) continue;; esac
  sed -e 's/^package com\.pisan\.arcade;/package dev.nexuspvp;/' -e 's/\bArcadePlugin\b/NexusPlugin/g' \
      -e 's/\bMenus\.item(/PlayerMenus.item(/g' -e 's/"pisanarcade\.admin"/"nexuspvp.admin"/g' \
      "$f" > "$OUT/src/dev/nexuspvp/$(basename "$f")"
done
javac -nowarn -proc:none --release 21 -encoding UTF-8 -d "$OUT/classes" -cp "$CP:$ORIG" $(find "$OUT/src" -name '*.java')
cp "$ORIG" "$OUT/NexusPvP-modern-pisan.jar"
# plugin.yml taban jar'dan gelir (canli surum komutlari korunur)
(cd "$OUT/classes" && zip -q -r "$OUT/NexusPvP-modern-pisan.jar" .)
echo "built $OUT/NexusPvP-modern-pisan.jar"
