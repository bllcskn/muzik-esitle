#!/usr/bin/env bash
# Kullanım: ANDROID_HOME=/yol/sdk ./build.sh   ->  MuzikEsitle.apk
# Gerekenler: JDK 17+, SDK platformu 33+, build-tools 33+
set -euo pipefail
cd "$(dirname "$0")"
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
JAR=$(ls "$ANDROID_HOME"/platforms/android-*/android.jar | sort -V | tail -1)
OUT=build; rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java "$OUT/gen" -o "$OUT/base.apk" "$OUT/res.zip"
javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$BT/core-lambda-stubs.jar:$JAR" -d "$OUT/classes" \
  $(find src "$OUT/gen" -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
(cd "$OUT/dex" && zip -q ../base.apk classes.dex)
"$BT/zipalign" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

# Yayın anahtarı depoda durmaz (GitHub Secrets: IMZA). Yoksa yalnızca deneme için bir anahtar üretilir.
PASS=${IMZA_SIFRE:-yalnizca-deneme}
if [ ! -f imza.jks ]; then
  keytool -genkeypair -keystore imza.jks -storepass "$PASS" -alias app -keyalg EC -groupname secp256r1 \
    -validity 20000 -dname "CN=Deneme"
fi
PASS="$PASS" "$BT/apksigner" sign --ks imza.jks --ks-pass env:PASS --out MuzikEsitle.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs MuzikEsitle.apk
