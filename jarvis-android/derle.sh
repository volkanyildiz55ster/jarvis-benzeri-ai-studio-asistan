#!/bin/sh
# Kullanım: SDK=/android/sdk/yolu ./derle.sh   (Java 17+, platforms/android-36 ve build-tools/36.0.0 gerekir)
set -e; cd "$(dirname "$0")"
BT="${BT:-$SDK/build-tools/36.0.0}"; JAR="${JAR:-$SDK/platforms/android-36/android.jar}"
python3 ../kaynak/android.py
if [ ! -f imza.jks ]; then   # anahtarı sakla: güncellemeler aynı anahtarla imzalanmalı, depoya eklenmemeli
  python3 -c "import secrets; print(secrets.token_hex(16))" > imza-sifresi.txt
  keytool -genkeypair -keystore imza.jks -storepass:file imza-sifresi.txt -alias jarvis -keyalg RSA -keysize 3072 -validity 10000 -dname CN=Jarvis
fi
rm -rf build; mkdir -p build/gen build/cls
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/a.apk -I "$JAR" --manifest AndroidManifest.xml -A assets --java build/gen build/res.zip
javac -nowarn -encoding UTF-8 --release 11 -cp "$JAR" -d build/cls $(find java build/gen -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output build $(find build/cls -name '*.class')
(cd build && zip -q a.apk classes.dex)
"$BT/zipalign" -f -p 4 build/a.apk build/b.apk
"$BT/apksigner" sign --ks imza.jks --ks-pass file:imza-sifresi.txt --out Jarvis.apk build/b.apk
"$BT/apksigner" verify --verbose Jarvis.apk; rm -rf build Jarvis.apk.idsig
