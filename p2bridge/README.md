# P2 Bridge

Reads player 2 from `/dev/umidokey` and injects keyboard key presses so RetroArch can bind them to its player 2.

## P2 key table

| P2 control | umidokey bit | Injected key |
|---|---|---|
| Up | 0x0004 | 1 |
| Down | 0x0008 | 2 |
| Left | 0x0002 | 3 |
| Right | 0x0001 | 4 |
| Blue (left button) | 0x4000 | 5 |
| Orange (middle button) | 0x0200 | 6 |
| Red (right button) | 0x0100 | 7 |
| White 2P start | 0x0020 | 8 |

Digits are used because RetroArch's default hotkeys take i, k, l, p, u (netplay watch, frame advance, fast-forward hold, pause, cheat toggle) and no digit is bound by default. Events use deviceId `KeyCharacterMap.VIRTUAL_KEYBOARD` and source `SOURCE_KEYBOARD`.

## Build

Needs the existing SDK at `~/Library/Android/sdk` (build-tools 34.0.0, platforms/android-30) and JDK 17. Keys are AOSP's public test platform key in `keys/`.

```
./build.sh
```

Output: `p2bridge.apk`, signed with cert SHA-256 `c8a2e9bc...51192ab8`, the same cert as the cabinet's `/system/app/uartservice`.

## Cabinet commands

```
adb install -r p2bridge.apk
adb shell am startservice -n com.cabinet.p2bridge/.BridgeService
adb shell am stopservice -n com.cabinet.p2bridge/.BridgeService
adb logcat -s P2Bridge
adb shell ps -AZ | grep p2bridge
adb uninstall com.cabinet.p2bridge
```

The service also starts on boot and from the "P2 Bridge" launcher icon. Stopping the service kills its process.

## Debug log

Every change of either mask logs `p1=0x.. p2=0x..` under tag `P2Bridge`. Press each P2 control while watching `adb logcat -s P2Bridge` to confirm the table.
