#!/bin/bash
# Pisan Network Android APK (WebView + yerel HTTP sunucusu). Gradle gerekmez.
# Gerekli: BT=<android build-tools dizini> PF=<android-35 platform dizini> HTML=<tek dosya istemci (minecraft.html)>
set -e
cd "$(dirname "$0")"
: "${BT:?build-tools}" "${PF:?platform}" "${HTML:?html}"
OUT=build; rm -rf $OUT; mkdir -p $OUT/res $OUT/classes $OUT/gen $OUT/assets/web
cp "$HTML" $OUT/assets/web/index.html
$BT/aapt2 compile --dir res -o $OUT/res.zip
$BT/aapt2 link -I $PF/android.jar --manifest AndroidManifest.xml -A $OUT/assets --java $OUT/gen \
  --min-sdk-version 24 --target-sdk-version 35 -o $OUT/base.apk $OUT/res.zip
javac -source 8 -target 8 -bootclasspath $PF/android.jar:$BT/core-lambda-stubs.jar -d $OUT/classes -Xlint:-options \
  $(find src $OUT/gen -name '*.java')
$BT/d8 --release --lib $PF/android.jar --min-api 24 --output $OUT $(find $OUT/classes -name '*.class')
(cd $OUT && zip -q -j base.apk classes.dex)
$BT/zipalign -f -p 4 $OUT/base.apk $OUT/aligned.apk
[ -f pisan-web.keystore ] || keytool -genkeypair -keystore pisan-web.keystore -storepass pisanweb -keypass pisanweb \
  -alias pisan -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Pisan Network" >/dev/null 2>&1
$BT/apksigner sign --ks pisan-web.keystore --ks-pass pass:pisanweb --key-pass pass:pisanweb --out $OUT/PisanNetwork.apk $OUT/aligned.apk
$BT/apksigner verify $OUT/PisanNetwork.apk && ls -la $OUT/PisanNetwork.apk
