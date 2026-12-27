#!/bin/sh
cd "$(dirname "$0")" || exit 1
J=java/bin/java; [ -x java/Contents/Home/bin/java ] && J=java/Contents/Home/bin/java
if [ ! -x "$J" ]; then
  case $(uname -s) in Darwin) O=mac; J=java/Contents/Home/bin/java;; *) O=linux;; esac
  case $(uname -m) in arm64|aarch64) A=aarch64;; *) A=x64;; esac
  echo "Java 25 indiriliyor (yalniz ilk seferde)..."
  rm -rf java && mkdir java && curl -fL --retry 3 -o java.tgz "https://api.adoptium.net/v3/binary/latest/25/ga/$O/$A/jre/hotspot/normal/eclipse" && tar xzf java.tgz -C java --strip-components=1 && rm java.tgz
  [ -x "$J" ] || { echo "Java indirilemedi."; rm -rf java; exit 1; }
fi
exec "$J" -Xmx128M -Dstdout.encoding=UTF-8 -Dstdin.encoding=UTF-8 -cp motor/PisanYerel.jar PisanYerel
