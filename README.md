# Sonic Cabinet Kit

RetroArch + Pegasus + Player 2 on the Arcade1Up Sonic cabinet, installed from one USB stick. No adb.

- Pull the stick: normal Sonic menu is back
- Sonic games stay
- No games or BIOS included

Only tested on the Sonic cabinet.

## What you need

- USB stick, 8 GB+, FAT32
- Team Encoder's `sonic.zip` from https://team-encoder.com/sonic
- The kit zip from [Releases](../../releases)
- A Mac or Linux computer, once, to make the Sonic file

## 1. Make the Sonic file (one time)

The installer lives inside the Sonic menu app, so it has to be added to Team Encoder's file. Install once:

- Java 17+
- apktool (Mac: `brew install apktool`)
- Android build tools 34 and platform 30:
  `sdkmanager "build-tools;34.0.0" "platforms;android-30"`
  (Mac default SDK path is used. Elsewhere: `export ANDROID_SDK=/path/to/sdk`)

Then:

1. Unzip `sonic.zip` from Team Encoder
2. Unzip the kit zip into a folder, e.g. `kit`
3. Download this repo (green Code button > Download ZIP), unzip it, open Terminal in that folder
4. Run:

```
./make_sonic_update.sh /path/to/sonic/SonicUpdate.state /path/to/kit
```

It writes `SonicUpdate.state` into the kit folder. It stops if Team Encoder's file is a version the kit wasn't made for.

## 2. Stick

1. Format the stick FAT32
2. Copy everything from `kit` to the top of the stick
3. Copy `SonicCab` from Team Encoder's zip to the top of the stick
4. Put your games in `ROMs/<system>`

## 3. Cabinet

1. Cabinet off, plug in the stick, cabinet on
2. Upgrade question: YES (joystick, then blue)
3. Wait for "All set" (about 10 min). Screen may go black or freeze. Don't touch it.

Buttons, folders, BIOS names, remaps and fixes: `README.txt` in the kit zip.

## Credits

- Sonic menu app: Team Encoder (not included here)
- RetroArch (GPLv3): https://github.com/libretro/RetroArch
- Pegasus (GPLv3): https://github.com/mmatyas/pegasus-frontend
- Emulator cores: libretro, own licences, some non-commercial. Don't sell this.
- `keys/platform` is the public AOSP test key the cabinet firmware trusts
