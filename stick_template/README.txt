SONIC CABINET KIT
=================
Adds a game menu with lots of systems. Sonic games stay.
Stick out = normal Sonic menu again.


QUICK START (6 steps)
---------------------
1. Format a USB stick as FAT32 (8 GB+). Not exFAT.
2. Copy everything from this folder to the TOP of the stick.
3. Make SonicUpdate.state (see the GitHub page) and put it at the TOP
   of the stick. Also copy SonicCab from Team Encoder's zip.
4. Put games in ROMs/<system> (list below). Eject the stick safely.
5. Cabinet OFF > plug in stick > cabinet ON > upgrade question > YES
   (joystick to YES, press BLUE).
6. Wait for "All set!" (5-10 min). Don't touch anything until then.


BUTTONS
-------
- Move: joystick
- Play: RED          Back: ORANGE
- Change system: BLUE or 1P
- Start (in game): 1P
- Quit game: 2P twice
- Back to menu from anywhere: hold 1P + 2P for 3 seconds
- Sonic games: pick "Sonic Arcade" in the menu


GAME FOLDERS
------------
  ROMs/megadrive   Mega Drive / Genesis   .md .bin .gen .smd
  ROMs/snes        Super Nintendo         .sfc .smc
  ROMs/nes         NES                    .nes .fds .unf
  ROMs/psx         PlayStation            .cue (+ its .bin) .chd .pbp .m3u
  ROMs/dreamcast   Dreamcast              .cdi .chd .gdi .m3u
  ROMs/gba         Game Boy Advance       .gba
  ROMs/gb          Game Boy / Color       .gb .gbc
  ROMs/sega32x     32X                    .32x
  ROMs/mame        Arcade (MAME)          .zip
  ROMs/fbneo       Arcade (FBNeo)         .zip .7z
- Don't delete metadata.pegasus.txt in each folder.
- Keep arcade zips zipped.
- Optional logo: ROMs/<system>/media/<game name>/logo.png


BIOS (only some systems)
------------------------
  bios/dc/dc_boot.bin   Dreamcast
  bios/scph5501.bin     PlayStation
- Exact names, lower case. Can be added any time.


WHAT YOU'LL SEE DURING SETUP
----------------------------
- "Upgrade?" question > joystick to YES > press BLUE.
  (NO = it asks again next time.)
- Loading circle, then the app closes or goes BLACK for a few seconds.
  Looks like a crash. It isn't. Wait.
- Cabinet had a game menu before (older mod)? That menu may show for
  up to a minute first. Wait. The Sonic setup screen comes next.
- Sonic screen with a checklist. Lines turn green one by one.
- Some steps say (slow). The screen can sit still for minutes. Normal.
- A black screen "Adding emulators 3/10" appears for a bit. Normal.
- "All set! Press any button." = done.

DON'T during setup:
- press buttons
- unplug the stick
- turn the power off
(If the power does go off: turn it on again with the stick in. It restarts. Safe.)


IF SOMETHING GOES WRONG
-----------------------
Yellow "!" line = just a warning. Other games still work.

Red "X" line = setup stopped. Nothing is broken.
- Press any button > normal Sonic menu.
- Fix what the red line says.
- Cabinet ON > unplug stick > plug back in > setup runs again.

No upgrade question?
- Stick is exFAT/NTFS > reformat as FAT32.
- SonicUpdate.state not at the top of the stick.
- Stick in a hub > plug straight into the cabinet.
- Cabinet already opens a game menu (older mod)? Pick "Sonic Arcade"
  there. The question shows in the Sonic menu.

Game missing?
- Wrong folder or wrong file type.

PlayStation / Dreamcast won't start?
- BIOS missing or misnamed.

Games listed twice with names starting "._" (Mac)?
- Terminal: dot_clean /Volumes/<stick name> > eject > retry.

Don't install other Player 2 apps (e.g. FighterDroid2P).
Player 2 is built in.


SAVES
-----
- Saved on the stick: Android/data/com.retroarch/files
- Snapshot every minute + when you quit a game.
- Back up that folder before formatting the stick.
- Never uninstall RetroArch from the cabinet (it deletes those saves).
- Old saves on the cabinet are copied over on first setup.
- Setup says old saves "would be deleted"? It stopped to protect them.
  - Path starts /storage/emulated/0: needs someone with adb to copy it off.
  - Any other /storage/ path: it's on the stick. On a computer: copy that
    folder somewhere safe > delete it from the stick > replug (cabinet on)
    > after "All set", copy the saves back to the same place.


CHANGE BUTTONS FOR ONE GAME
---------------------------
Edit text files on a computer:
  RetroArch/remaps/<emulator>/<game file name>.rmp   one game
  RetroArch/remaps/<emulator>/<emulator>.rmp         whole system
- Emulator folders: Genesis Plus GX, Snes9x, FCEUmm, PCSX-ReARMed, Flycast,
  mGBA, Gambatte, PicoDrive, MAME 2003-Plus, FinalBurn Neo
- Line format:  input_player1_btn_b = "0"
- Numbers: B=0 Y=1 Select=2 Start=3 Up=4 Down=5 Left=6 Right=7
           A=8 X=9 L=10 R=11 L2=12 R2=13 L3=14 R3=15  off=-1
- Examples are already in RetroArch/remaps.


UPDATING THE KIT
----------------
- Copy the new kit over the old one (keep ROMs and bios).
- Plug in. If asked to upgrade > YES. A short setup runs.
- New BIOS or games: just add them. Picked up next start.


CREDITS
-------
- Sonic menu app: Team Encoder mod (team-encoder.com/sonic) + this kit's installer
- RetroArch (GPLv3) github.com/libretro/RetroArch
- Pegasus (GPLv3) github.com/mmatyas/pegasus-frontend
- Emulator cores: libretro, own licences, some non-commercial. Don't sell this kit.
- Kit source: github.com/craftedbycindydo/sonic-cabinet-kit
