#!/bin/sh
set -eu
cd "$(dirname "$0")"
ROOT=$(pwd)

SDK="${ANDROID_SDK:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-30/android.jar"
KEYS="${KEYS:-$ROOT/keys/platform}"
RA_KEYS="${RA_KEYS:-$ROOT/keys}"
BASE_STATE="${BASE_STATE:-$HOME/Downloads/sonic_games/SonicUpdate17.state}"
RETROARCH_APK="${RETROARCH_APK:-$HOME/Downloads/cabinet_retroarch_drive/RetroArch.apk}"
PEGASUS_APK="${PEGASUS_APK:-$HOME/Downloads/cabinet_retroarch_drive/pegasus-fe_alpha16-82-gc3462e68_android.apk}"
P2BRIDGE_APK="${P2BRIDGE_APK:-$ROOT/p2bridge/p2bridge.apk}"
CORES_DIR="${CORES_DIR:-$HOME/Downloads/cabinet_retroarch_drive/cores}"
ARCADE_VERSION="${ARCADE_VERSION:-202612161}"
OUT="${OUT:-$ROOT/out}"
WORK="$OUT/work"

fail() { echo "build: $*" >&2; exit 1; }
for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$JAR" "$RA_KEYS/retroarch.pk8" "$RA_KEYS/retroarch.x509.pem" "$BASE_STATE" "$RETROARCH_APK" "$PEGASUS_APK" "$P2BRIDGE_APK"; do
    [ -f "$f" ] || fail "missing $f"
done
[ -d "$CORES_DIR" ] || fail "missing $CORES_DIR"
ls "$CORES_DIR"/*_libretro_android.so >/dev/null 2>&1 || fail "no cores in $CORES_DIR"
command -v apktool >/dev/null || fail "apktool not installed"
command -v java >/dev/null || fail "java not installed"

rm -rf "$OUT"
mkdir -p "$WORK"

sign() {
    "$BT/zipalign" -f -p 4 "$1" "$1.aligned"
    "$BT/apksigner" sign --key "$3/$4.pk8" --cert "$3/$4.x509.pem" --out "$2" "$1.aligned"
    "$BT/apksigner" verify "$2" >/dev/null
}

dex() {
    rm -rf "$WORK/$1" && mkdir -p "$WORK/$1/classes" "$WORK/$1/dex"
    find "$2" -name "*.java" | sed 's/.*/"&"/' > "$WORK/$1/sources.txt"
    javac --release 8 -Xlint:-options -nowarn -cp "$JAR" -d "$WORK/$1/classes" @"$WORK/$1/sources.txt"
    jar cf "$WORK/$1/classes.jar" -C "$WORK/$1/classes" .
    "$BT/d8" --release --min-api 29 --lib "$JAR" --output "$WORK/$1/dex" "$WORK/$1/classes.jar"
}

echo "== RetroArch with core import"
dex ra "$ROOT/retroarch_import/src"
apktool d -f -s -o "$WORK/ra_dec" "$RETROARCH_APK" >/dev/null
[ ! -e "$WORK/ra_dec/classes2.dex" ] || fail "RetroArch already has classes2.dex"
cp "$WORK/ra/dex/classes.dex" "$WORK/ra_dec/classes2.dex"
perl -0pi -e 's#(<application )#<permission android:name="com.cabinet.kit.IMPORT_CORES" android:protectionLevel="signature"/>\n    $1#; s#(</application>)#    <activity android:name="com.retroarch.kit.CoreImportActivity" android:exported="true" android:permission="com.cabinet.kit.IMPORT_CORES" android:screenOrientation="landscape" android:configChanges="keyboard|keyboardHidden|navigation|orientation|screenSize|screenLayout"/>\n    $1#' "$WORK/ra_dec/AndroidManifest.xml"
grep -q CoreImportActivity "$WORK/ra_dec/AndroidManifest.xml" || fail "RetroArch manifest patch failed"
apktool b -o "$WORK/ra_unsigned.apk" "$WORK/ra_dec" >/dev/null
sign "$WORK/ra_unsigned.apk" "$WORK/RetroArch-kit.apk" "$RA_KEYS" retroarch

echo "== Stick"
STICK="$OUT/stick.partial"
rm -rf "$STICK" "$OUT/stick"
mkdir -p "$STICK"
cp -R "$ROOT/stick_template/." "$STICK/"
mkdir -p "$STICK/cabinet-kit/apps" "$STICK/cabinet-kit/cores"
cp "$WORK/RetroArch-kit.apk" "$STICK/cabinet-kit/apps/1-RetroArch.apk"
cp "$PEGASUS_APK" "$STICK/cabinet-kit/apps/2-Pegasus.apk"
cp "$P2BRIDGE_APK" "$STICK/cabinet-kit/apps/3-Player2.apk"
cp "$CORES_DIR"/*_libretro_android.so "$STICK/cabinet-kit/cores/"
echo "$ARCADE_VERSION" > "$STICK/cabinet-kit/arcade.version"
KEYS="$KEYS" "$ROOT/make_sonic_update.sh" "$BASE_STATE" "$STICK"
CONTENT_HASH=$(cd "$STICK/cabinet-kit" && find apps cores config retroarch.cfg -type f | LC_ALL=C sort | while IFS= read -r f; do shasum "$f"; done | shasum | cut -c1-12)
echo "$ARCADE_VERSION-$CONTENT_HASH" > "$STICK/cabinet-kit/kit.txt"
find "$STICK" -name ".DS_Store" -delete
mv "$STICK" "$OUT/stick"
echo "Done: $OUT/stick"
