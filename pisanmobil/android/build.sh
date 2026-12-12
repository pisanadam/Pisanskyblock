#!/bin/bash
# Pisan Mobil APK (WebView + yerel köprü). Gradle gerekmez.
# Gerekli: BT=<android build-tools dizini> PF=<android-35 platform dizini>
set -e
cd "$(dirname "$0")"
: "${BT:?build-tools}" "${PF:?platform}"
OUT=build; rm -rf $OUT; mkdir -p $OUT/res $OUT/classes $OUT/gen $OUT/assets
cp -r ../web $OUT/assets/web
$BT/aapt2 compile --dir res -o $OUT/res.zip
$BT/aapt2 link -I $PF/android.jar --manifest AndroidManifest.xml -A $OUT/assets --java $OUT/gen \
  --min-sdk-version 24 --target-sdk-version 35 -0 json -o $OUT/base.apk $OUT/res.zip
javac -source 8 -target 8 -bootclasspath $PF/android.jar:$BT/core-lambda-stubs.jar -d $OUT/classes -Xlint:-options \
  $(find src $OUT/gen -name '*.java')
$BT/d8 --release --lib $PF/android.jar --min-api 24 --output $OUT $(find $OUT/classes -name '*.class')
(cd $OUT && zip -q -j base.apk classes.dex)
$BT/zipalign -f -p 4 $OUT/base.apk $OUT/aligned.apk
[ -f pisan-mobil.keystore ] || keytool -genkeypair -keystore pisan-mobil.keystore -storepass pisanmobil -keypass pisanmobil \
  -alias pisan -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Pisan Mobil" >/dev/null 2>&1
$BT/apksigner sign --ks pisan-mobil.keystore --ks-pass pass:pisanmobil --key-pass pass:pisanmobil --out $OUT/PisanMobil.apk $OUT/aligned.apk
$BT/apksigner verify $OUT/PisanMobil.apk && ls -la $OUT/PisanMobil.apk
