#!/bin/sh
set -e
cd "$(dirname "$0")"
SDK="$HOME/Library/Android/sdk"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-30/android.jar"
KEYS="${KEYS:-../keys/platform}"
rm -rf build && mkdir -p build/classes build/dex
"$BT/aapt2" link --manifest AndroidManifest.xml -I "$JAR" -o build/base.apk
javac --release 8 -cp "$JAR" -d build/classes src/com/cabinet/p2bridge/*.java
"$BT/d8" --release --min-api 29 --lib "$JAR" --output build/dex build/classes/com/cabinet/p2bridge/*.class
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
"$BT/apksigner" sign --key "$KEYS/platform.pk8" --cert "$KEYS/platform.x509.pem" --out p2bridge.apk build/aligned.apk
"$BT/apksigner" verify --print-certs p2bridge.apk
