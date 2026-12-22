# Sonic Cabinet Kit

RetroArch + Pegasus + Player 2 on the Arcade1Up Sonic cabinet, installed from one USB stick. No adb.

- Pull the stick: normal Sonic menu is back
- Sonic games stay
- No games or BIOS included

Only tested on the Sonic cabinet.

Questions or help: [Telegram group](https://t.me/+SG1nSfdd3CMzMzVh)

## Install

1. Download `sonic-cabinet-kit.zip` from the latest [Release](../../releases/latest) and unzip it
2. Format a USB stick FAT32 (8 GB+, not exFAT)
3. Copy everything from the unzipped folder to the top of the stick
4. Have Team Encoder's `SonicCab` folder? Copy it to the top of the stick too
5. Put your games in `ROMs/<system>`
6. Cabinet off, plug in the stick, cabinet on
7. Upgrade question: YES (joystick, then blue)
8. Wait for "All set" (about 10 min). Screen may go black or freeze. Don't touch it.

## Update from 1.0, 1.1 or 1.2

New in 1.3: RED plays and BLUE or 1P changes system in the menu, 2P is only Player 2's start/coin (quit with 1P + 2P held 3 sec, or from the hold-1P menu), the Android apps tab is hidden, and a failed update no longer loops.

New in 1.2: Master System and Atari 2600 tabs, the game menu now opens after every restart, and holding 1P for 2 seconds in a game opens a menu to resume or restart it. The game menu also has a new Sonic look.

Games, saves, BIOS and button changes stay. Don't copy the whole kit over your stick (on a Mac, "Replace" on a folder deletes what's in it). From the zip's `update` folder copy:

1. `SonicUpdate.state` to the top of the stick (Replace)
2. The 2 files in `cores` into `cabinet-kit/cores`
3. `kit.txt`, `arcade.version` and `retroarch.cfg` into `cabinet-kit` (Replace)
4. The 3 folders in `ROMs` into `ROMs`
5. `theme.qml` into `pegasus-frontend/themes/oneup` (Replace)

Cabinet off, plug in the stick, cabinet on. A short setup runs by itself.

Buttons, folders, BIOS names, remaps and fixes: `README.txt` in the kit zip.

## Credits

- Sonic menu app: Team Encoder (their mod21 file, installer added)
- RetroArch (GPLv3): https://github.com/libretro/RetroArch
- Pegasus (GPLv3): https://github.com/mmatyas/pegasus-frontend
- Emulator cores: libretro, own licences, some non-commercial. Don't sell this.
- `keys/platform` is the public AOSP test key the cabinet firmware trusts
