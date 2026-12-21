#!/bin/sh
set -eu
[ $# -eq 2 ] || { echo "usage: $0 <Team Encoder SonicUpdate.state> <stick folder>" >&2; exit 1; }
[ -f "$1" ] || { echo "make_sonic_update: missing $1" >&2; exit 1; }
[ -d "$2" ] || { echo "make_sonic_update: missing $2" >&2; exit 1; }
BASE_STATE=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
STICK_DIR=$(cd "$2" && pwd)
cd "$(dirname "$0")"
ROOT=$(pwd)

SDK="${ANDROID_SDK:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-30/android.jar"
KEYS="${KEYS:-$ROOT/keys/platform}"
ARCADE_VERSION=$(cat "$STICK_DIR/cabinet-kit/arcade.version" 2>/dev/null || echo 202612192)
BASE_SHA=423ff6a4238bb8acd38aba13339a3098a2c214ba969fd4966100f0adcc685f6c
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

fail() { echo "make_sonic_update: $*" >&2; exit 1; }
for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$JAR" "$KEYS/platform.pk8" "$KEYS/platform.x509.pem" "$BASE_STATE"; do
    [ -f "$f" ] || fail "missing $f"
done
[ -d "$STICK_DIR/cabinet-kit" ] || fail "$STICK_DIR is not the kit folder (no cabinet-kit inside)"
command -v apktool >/dev/null || fail "apktool not installed"
command -v java >/dev/null || fail "java not installed"
SHA=$(shasum -a 256 "$BASE_STATE" | cut -d' ' -f1)
[ "$SHA" = "$BASE_SHA" ] || fail "$BASE_STATE is not the Team Encoder file this kit was made for (sha256 $SHA)"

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

echo "== 1UP app with kit"
dex arcade "$ROOT/arcade_kit/src"
java "$ROOT/tools/UpdateCrypt.java" decrypt "$BASE_STATE" "$WORK/base.apk"
unzip -tq "$WORK/base.apk" >/dev/null || fail "base update did not decrypt to a valid apk"
apktool d -f -s -o "$WORK/arc_dec" "$WORK/base.apk" >/dev/null
BG="$WORK/arc_dec/res/drawable-nodpi/local_sonic_bg.png"
[ -f "$BG" ] || fail "missing $BG"
cp "$BG" "$WORK/arc_dec/res/drawable-nodpi/kit_setup_bg.png"
cp "$ROOT/stick_template/pegasus-frontend/themes/oneup/assets/local_sonic_bg.png" "$BG"
[ ! -e "$WORK/arc_dec/classes2.dex" ] || fail "1UP app already has classes2.dex"
cp "$WORK/arcade/dex/classes.dex" "$WORK/arc_dec/classes2.dex"
M="$WORK/arc_dec/AndroidManifest.xml"
grep -q 'android:name="com.arcade.activity.legal.LegalActivity"' "$M" || fail "LegalActivity not in manifest"
perl -0pi -e 's#(android:name="com.arcade.activity.legal.LegalActivity".*?<intent-filter>.*?)\s*<category android:name="android.intent.category.HOME"/>\s*<category android:name="android.intent.category.DEFAULT"/>#$1#s' "$M"
if grep -q 'android.intent.category.HOME' "$M"; then fail "HOME category still present after patch"; fi
perl -0pi -e 's#(<application )#<uses-permission android:name="com.cabinet.kit.IMPORT_CORES"/>\n    $1#; s#(</application>)#    <activity android:name="com.cabinet.kit.KitHomeActivity" android:theme="\@android:style/Theme.NoDisplay" android:excludeFromRecents="true" android:screenOrientation="landscape">\n            <intent-filter>\n                <action android:name="android.intent.action.MAIN"/>\n                <category android:name="android.intent.category.HOME"/>\n                <category android:name="android.intent.category.DEFAULT"/>\n            </intent-filter>\n        </activity>\n        <activity android:name="com.cabinet.kit.KitSetupActivity" android:theme="\@style/KitTheme" android:launchMode="singleTask" android:excludeFromRecents="true" android:screenOrientation="landscape" android:configChanges="mcc|mnc|locale|keyboard|keyboardHidden|navigation|orientation|screenSize|screenLayout|uiMode"/>\n        <receiver android:name="com.cabinet.kit.MediaReceiver">\n            <intent-filter>\n                <action android:name="android.intent.action.MEDIA_MOUNTED"/>\n                <action android:name="android.intent.action.MEDIA_EJECT"/>\n                <action android:name="android.intent.action.MEDIA_UNMOUNTED"/>\n                <action android:name="android.intent.action.MEDIA_REMOVED"/>\n                <action android:name="android.intent.action.MEDIA_BAD_REMOVAL"/>\n                <data android:scheme="file"/>\n            </intent-filter>\n            <intent-filter>\n                <action android:name="android.intent.action.MY_PACKAGE_REPLACED"/>\n                <action android:name="android.intent.action.BOOT_COMPLETED"/>\n            </intent-filter>\n        </receiver>\n    $1#' "$M"
grep -q 'com.cabinet.kit.KitHomeActivity' "$M" || fail "KitHomeActivity was not added"
grep -c 'android.intent.category.HOME' "$M" | grep -qx 1 || fail "expected exactly one HOME activity"
grep -q 'com.cabinet.kit.MediaReceiver' "$M" || fail "MediaReceiver was not added"
S="$WORK/arc_dec/res/values/styles.xml"
[ -f "$S" ] || fail "missing $S"
grep -q 'name="KitTheme"' "$S" || perl -0pi -e 's#</resources>#    <style name="KitTheme" parent="\@android:style/Theme.Black.NoTitleBar.Fullscreen">\n        <item name="android:windowDisablePreview">true</item>\n    </style>\n</resources>#' "$S"
OLD_VERSION=$(sed -n 's/^  versionCode: //p' "$WORK/arc_dec/apktool.yml" | tr -d "'\"")
[ "$ARCADE_VERSION" -gt "$OLD_VERSION" ] || fail "ARCADE_VERSION $ARCADE_VERSION must be above $OLD_VERSION"
perl -pi -e "s/^  versionCode: .*/  versionCode: $ARCADE_VERSION/; s/^  versionName: (.*)/  versionName: \$1-kit/" "$WORK/arc_dec/apktool.yml"
apktool b -o "$WORK/arc_unsigned.apk" "$WORK/arc_dec" >/dev/null
sign "$WORK/arc_unsigned.apk" "$WORK/arcade-kit.apk" "$KEYS" platform
unzip -l "$WORK/arcade-kit.apk" | grep -q "kit_setup_bg.png" || fail "setup image missing"
"$BT/aapt2" dump badging "$WORK/arcade-kit.apk" | grep -q "versionCode='$ARCADE_VERSION'" || fail "version not applied"

java "$ROOT/tools/UpdateCrypt.java" encrypt "$WORK/arcade-kit.apk" "$WORK/SonicUpdate.state"
java "$ROOT/tools/UpdateCrypt.java" decrypt "$WORK/SonicUpdate.state" "$WORK/check.apk"
cmp -s "$WORK/check.apk" "$WORK/arcade-kit.apk" || fail "encrypted update does not decrypt back to the app"
mv "$WORK/SonicUpdate.state" "$STICK_DIR/SonicUpdate.state"
echo "Done: $STICK_DIR/SonicUpdate.state"
