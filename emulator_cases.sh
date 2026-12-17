#!/bin/sh
set -u
OUT="${OUT:?set OUT to the build.sh output folder}"
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
OFFICIAL_RETROARCH="${OFFICIAL_RETROARCH:-$HOME/Downloads/cabinet_retroarch_drive/RetroArch.apk}"
T="$OUT/test"
PASS=0
FAIL=0

sh_() { "$ADB" shell "$@" 2>/dev/null | tr -d '\r'; }
top() { sh_ dumpsys activity activities | grep -m1 mResumedActivity | sed 's/.* u0 //; s/ t[0-9]*}//'; }
vol() { sh_ sm list-volumes public | awk '{print $1}'; }
stickdir() { echo "/storage/$(sh_ sm list-volumes public | awk '{print $3}')"; }
check() {
    if [ "$2" = "$3" ]; then PASS=$((PASS + 1)); echo "PASS $1"; else FAIL=$((FAIL + 1)); echo "FAIL $1: got [$2] want [$3]"; [ -n "${KEEP_GOING:-}" ] || { echo "stopped at first failure (passed $PASS)"; exit 1; }; fi
}
wait_top() {
    want=$1; i=0
    while [ $i -lt "${2:-120}" ]; do
        [ "$(top)" = "$want" ] && return 0
        sleep 2; i=$((i + 2))
    done
    return 1
}
wait_done() {
    i=0
    while [ $i -lt 180 ]; do
        sh_ rm -f /sdcard/ui.xml; sh_ uiautomator dump /sdcard/ui.xml >/dev/null
        txt=$(sh_ cat /sdcard/ui.xml)
        case "$txt" in *"All set!"*) echo ok; return 0 ;; *"Setup stopped"*) echo stopped; return 0 ;; esac
        sleep 3; i=$((i + 3))
    done
    echo timeout
}
put() { "$ADB" shell "echo $1 > '$2'"; }
append() { "$ADB" shell "echo $1 >> '$2'"; }
trunc() { "$ADB" shell "head -c 5000 '$1' > '$2'"; }
home() { sh_ input keyevent KEYCODE_HOME; }
reset_apps() {
    for p in com.retroarch org.pegasus_frontend.android com.cabinet.p2bridge com.arcade; do "$ADB" uninstall "$p" >/dev/null 2>&1; done
    sh_ rm -rf /storage/emulated/0/pegasus-frontend /storage/emulated/0/RetroArch
}
fresh_stick() {
    S=$(stickdir)
    sh_ rm -rf "$S/cabinet-kit" "$S/ROMs" "$S/RetroArch" "$S/bios" "$S/pegasus-frontend" "$S/Android/data/com.retroarch"
    "$ADB" push "$T/stick/." "$S/" >/dev/null
    [ "$(sh_ cat "$S/cabinet-kit/kit.txt")" = "$(cat "$T/stick/cabinet-kit/kit.txt")" ] || { echo "kit not on test stick"; exit 1; }
}
install_stub() {
    "$ADB" install -r "$T/arcade-stub.apk" >/dev/null
}

"$ADB" root >/dev/null; "$ADB" wait-for-device
sh_ sm set-virtual-disk false; sleep 3; sh_ sm set-virtual-disk true; sleep 5
for d in $(sh_ sm list-disks); do sh_ sm partition "$d" public; done; sleep 5
i=0; while [ $i -lt 60 ]; do [ -n "$(sh_ sm list-volumes public | grep -w mounted)" ] && [ -d "$(stickdir)/Android" ] && break; sleep 2; i=$((i + 2)); done
sleep 10
[ -n "$(sh_ sm list-volumes public | grep -w mounted)" ] || { echo "no test stick mounted"; exit 1; }

echo "== 1 upgrade on a cabinet whose home is the game menu, like the real one"
reset_apps; fresh_stick
"$ADB" install "$T/pegasus-stub.apk" >/dev/null
"$ADB" install "$T/arcade-stub.apk" >/dev/null
sh_ cmd role add-role-holder android.app.role.HOME org.pegasus_frontend.android
sh_ am start -W -n com.arcade/com.arcade.activity.legal.LegalActivity >/dev/null
check "game menu holds home before upgrade" "$(sh_ dumpsys role | grep -A2 'android.app.role.HOME' | grep -c 'holders=org.pegasus_frontend.android')" "1"
"$ADB" install -r "$T/arcade-stub.apk" >/dev/null
check "setup finishes" "$(wait_done)" "ok"
check "cores imported" "$(sh_ ls /data/data/com.retroarch/cores | grep -c _libretro_android.so)" "$(ls "$T/stick/cabinet-kit/cores" | grep -c _libretro_android.so)"
S=$(stickdir)
check "config written" "$(sh_ grep -c "$S/Android/data/com.retroarch/files/saves" /storage/emulated/0/RetroArch/kit/retroarch.cfg)" "1"
check "core options copied" "$(sh_ ls "$S/Android/data/com.retroarch/files/config/Flycast/Flycast.opt" >/dev/null && echo yes)" "yes"
check "game dirs written" "$("$ADB" shell "cat /storage/emulated/0/Android/data/org.pegasus_frontend.android/files/pegasus-frontend/game_dirs.txt /storage/emulated/0/pegasus-frontend/game_dirs.txt 2>/dev/null" | grep -c "$S/ROMs/")" "$(ls "$T/stick/ROMs" | wc -l | tr -d ' ')"
check "home role" "$(sh_ dumpsys role | grep -A2 'android.app.role.HOME' | grep -c 'holders=com.arcade')" "1"
sh_ input keyevent KEYCODE_ENTER
wait_top org.pegasus_frontend.android/.MainActivity 20; check "button opens Pegasus" "$(top)" "org.pegasus_frontend.android/.MainActivity"

echo "== 2 unplug returns to stock, replug returns to Pegasus"
V=$(vol); sh_ sm unmount "$V"; wait_top com.arcade/.activity.legal.LegalActivity 30
check "unplug shows stock menu" "$(top)" "com.arcade/.activity.legal.LegalActivity"
sh_ sm mount "$V"; wait_top org.pegasus_frontend.android/.MainActivity 30
check "replug opens Pegasus" "$(top)" "org.pegasus_frontend.android/.MainActivity"
sh_ am force-stop com.arcade; home; wait_top org.pegasus_frontend.android/.MainActivity 30
check "home with stick opens Pegasus without setup" "$(top)" "org.pegasus_frontend.android/.MainActivity"

echo "== 3 new BIOS triggers a quick re-setup and is copied"
sh_ mkdir -p "$S/bios/dc"; put test "$S/bios/dc/dc_boot.bin"
home; check "re-setup after BIOS" "$(wait_done)" "ok"
check "bios copied" "$(sh_ cat "$S/Android/data/com.retroarch/files/system/dc/dc_boot.bin")" "test"

echo "== 4 official RetroArch replaced, old saves kept"
"$ADB" uninstall com.retroarch >/dev/null; "$ADB" install "$OFFICIAL_RETROARCH" >/dev/null
sh_ mkdir -p "$S/Android/data/com.retroarch/files/states"
sh_ rm /data/data/com.arcade/files/kit_done; sh_ am force-stop com.arcade; home
check "saves on stick block replacing RetroArch" "$(wait_done)" "stopped"
sh_ input keyevent KEYCODE_ENTER
sh_ rm /data/data/com.arcade/files/kit_failed
sh_ rm -rf "$S/Android/data/com.retroarch"
sh_ mkdir -p /storage/emulated/0/RetroArch/states/FCEUmm; put save /storage/emulated/0/RetroArch/states/FCEUmm/Game.state.auto
sh_ rm /data/data/com.arcade/files/kit_done; sh_ am force-stop com.arcade; home
check "setup over official RetroArch" "$(wait_done)" "ok"
check "old save migrated" "$(sh_ cat "$S/Android/data/com.retroarch/files/states/FCEUmm/Game.state.auto")" "save"
check "import activity present" "$(sh_ cmd package resolve-activity -c android.intent.category.DEFAULT -n com.retroarch/com.retroarch.kit.CoreImportActivity 2>/dev/null | grep -c CoreImportActivity)" "1"

echo "== 5 broken app file stops setup and falls back"
trunc "$S/cabinet-kit/apps/1-RetroArch.apk" "$S/cabinet-kit/apps/0-Broken.apk"
put 2 "$S/cabinet-kit/kit.txt"
sh_ am force-stop com.arcade; home
check "broken apk stops setup" "$(wait_done)" "stopped"
sh_ input keyevent KEYCODE_ENTER; wait_top com.arcade/.activity.legal.LegalActivity 20
check "button after failure opens stock menu" "$(top)" "com.arcade/.activity.legal.LegalActivity"
sh_ am force-stop com.arcade; home; sleep 4
check "failed kit is not retried on home" "$(top)" "com.arcade/.activity.legal.LegalActivity"
sh_ rm "$S/cabinet-kit/apps/0-Broken.apk"

echo "== 5b replug while the failure screen is open retries"
put 5 "$S/cabinet-kit/kit.txt"; sh_ am force-stop com.arcade; home
check "setup ok for retry base" "$(wait_done)" "ok"
sh_ input keyevent KEYCODE_ENTER
trunc "$S/cabinet-kit/apps/1-RetroArch.apk" "$S/cabinet-kit/apps/0-Broken.apk"; put 6 "$S/cabinet-kit/kit.txt"
sh_ am force-stop com.arcade; home
check "fails again" "$(wait_done)" "stopped"
sh_ rm "$S/cabinet-kit/apps/0-Broken.apk"
V=$(vol); sh_ sm unmount "$V"; sleep 3; sh_ sm mount "$V"
check "replug on failure screen reruns setup" "$(wait_done)" "ok"
sh_ input keyevent KEYCODE_ENTER

echo "== 6 missing cores folder stops setup"
sh_ mv "$S/cabinet-kit/cores" "$S/cabinet-kit/cores_off"; put 3 "$S/cabinet-kit/kit.txt"
sh_ am force-stop com.arcade; home
check "no cores stops setup" "$(wait_done)" "stopped"
sh_ mv "$S/cabinet-kit/cores_off" "$S/cabinet-kit/cores"; sh_ input keyevent KEYCODE_ENTER

echo "== 7 stick without kit is ignored"
sh_ mv "$S/cabinet-kit" "$S/kit_off"; sh_ am force-stop com.arcade; home; sleep 4
check "plain stick shows stock menu" "$(top)" "com.arcade/.activity.legal.LegalActivity"
sh_ mv "$S/kit_off" "$S/cabinet-kit"

echo "== 8 broken update file stops setup"
put different "$S/SonicUpdate.state"; put 8 "$S/cabinet-kit/kit.txt"; put 2 "$S/cabinet-kit/arcade.version"; sh_ am force-stop com.arcade; home
check "bad update file stops setup" "$(wait_done)" "stopped"
sh_ input keyevent KEYCODE_ENTER

echo "== 8b kit installs its own newer menu app and carries on"
"$ADB" push "$T/SonicUpdate-v2.state" "$S/SonicUpdate.state" >/dev/null
V=$(vol); sh_ sm unmount "$V"; sleep 3; sh_ sm mount "$V"
check "setup finishes after self update" "$(wait_done)" "ok"
check "menu app updated" "$(sh_ dumpsys package com.arcade | grep -m1 -o 'versionCode=[0-9]*')" "versionCode=2"
sh_ input keyevent KEYCODE_ENTER
sh_ am force-stop com.arcade; home; sleep 4
check "no update loop afterwards" "$(top)" "org.pegasus_frontend.android/.MainActivity"
sh_ rm "$S/SonicUpdate.state" "$S/cabinet-kit/arcade.version"

echo "== 9 second run is quick and keeps settings"
append edited /storage/emulated/0/RetroArch/kit/retroarch.cfg
put 4 "$S/cabinet-kit/kit.txt"; sh_ am force-stop com.arcade; home
check "re-setup ok" "$(wait_done)" "ok"
check "user settings kept" "$(sh_ grep -c ^edited /storage/emulated/0/RetroArch/kit/retroarch.cfg)" "1"
sh_ input keyevent KEYCODE_ENTER

echo "== 10 crashing game menu does not loop forever"
for n in 1 2 3 4 5; do sh_ am force-stop org.pegasus_frontend.android; home; sleep 2; done
check "repeated restarts fall back to stock menu" "$(top)" "com.arcade/.activity.legal.LegalActivity"

echo "passed $PASS, failed $FAIL"
[ "$FAIL" -eq 0 ]
