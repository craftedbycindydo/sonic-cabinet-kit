#!/bin/sh
set -eu
cd "$(dirname "$0")"
SDK="${ANDROID_SDK:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-30/android.jar"
KEYS="${KEYS:-$(pwd)/keys/platform}"
OUT="${OUT:?set OUT to the build.sh output folder}"
T="$OUT/test"
rm -rf "$T" && mkdir -p "$T"
stub() {
    name=$1; src=$2
    mkdir -p "$T/$name/classes" "$T/$name/dex"
    if [ -d "$src/res" ]; then
        "$BT/aapt2" compile --dir "$src/res" -o "$T/$name/res.zip"
        "$BT/aapt2" link --manifest "$src/AndroidManifest.xml" -I "$JAR" -o "$T/$name/base.apk" "$T/$name/res.zip"
    else
        "$BT/aapt2" link --manifest "$src/AndroidManifest.xml" -I "$JAR" -o "$T/$name/base.apk"
    fi
    shift 2
    find "$src/src" "$@" -name "*.java" | sed 's/.*/"&"/' > "$T/$name/sources.txt"
    javac --release 8 -Xlint:-options -nowarn -cp "$JAR" -d "$T/$name/classes" @"$T/$name/sources.txt"
    jar cf "$T/$name/classes.jar" -C "$T/$name/classes" .
    "$BT/d8" --release --min-api 29 --lib "$JAR" --output "$T/$name/dex" "$T/$name/classes.jar"
    cp "$T/$name/base.apk" "$T/$name/u.apk"
    (cd "$T/$name/dex" && zip -q ../u.apk classes.dex)
    "$BT/zipalign" -f 4 "$T/$name/u.apk" "$T/$name/a.apk"
    "$BT/apksigner" sign --key "$KEYS/platform.pk8" --cert "$KEYS/platform.x509.pem" --out "$T/$name.apk" "$T/$name/a.apk"
}
stub arcade-stub test_stub arcade_kit/src
stub pegasus-stub test_pegasus
mkdir -p "$T/v2src"
cp -R test_stub/. "$T/v2src/"
perl -pi -e 's/android:versionCode="1"/android:versionCode="2"/' "$T/v2src/AndroidManifest.xml"
stub arcade-stub-v2 "$T/v2src" arcade_kit/src
java tools/UpdateCrypt.java encrypt "$T/arcade-stub-v2.apk" "$T/SonicUpdate-v2.state"
mkdir -p "$T/stick"
cp -R "$OUT/stick/." "$T/stick/"
rm -f "$T/stick/SonicUpdate.state"
cp "$T/pegasus-stub.apk" "$T/stick/cabinet-kit/apps/2-Pegasus.apk"
echo "Test apps in $T"
