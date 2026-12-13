#!/bin/bash
# PisanKopru.jar: bilgisayar için yerel köprü (Android köprüsüyle aynı Bridge.java) + gömülü PisanMobil.html
set -e
cd "$(dirname "$0")"
node ../tools/build-html.js
OUT=build; rm -rf $OUT; mkdir -p $OUT/classes/web
javac --release 8 -nowarn -encoding UTF-8 -d $OUT/classes $(find src -name '*.java') ../android/src/tr/pisan/mobil/Bridge.java 2>&1 | grep -v "^warning\|^Picked\|^Note\|warning$" || true
cp ../dist/PisanMobil.html $OUT/classes/web/index.html
printf 'Main-Class: tr.pisan.mobil.Desktop\n' > $OUT/manifest.txt
jar cfm ../dist/PisanKopru.jar $OUT/manifest.txt -C $OUT/classes .
ls -la ../dist/PisanKopru.jar
