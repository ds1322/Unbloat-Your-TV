---
name: install-lite-home
description: Installs the Lite Home launcher on an Android TV over Wi-Fi, makes it the home screen and optionally turns off preinstalled bloat, asking the user for their TV details along the way and narrating progress. Use when the user wants to install or set up Lite Home, speed up or debloat their Android TV / Google TV, replace the TV launcher, or undo / uninstall it.
---

# Install Lite Home

The user may not be technical. Ask **one question at a time**, use plain words, and before every
step say in one line what happens next. Never paste raw logs unless asked; summarise them.

## Workflow

1. **Check the TV.** Ask for the brand/model. Lite Home needs **Android TV or Google TV, Android 10+**
   (Settings › Device Preferences › About › Android TV OS version). Anything else (Tizen, webOS, Fire OS
   below 8, Roku): stop and say it isn't supported.
2. **Developer mode.** Walk them through it, waiting for "done" after each:
   - Settings › Device Preferences › About › press **Build** 7 times
   - Settings › Device Preferences › Developer options › turn on **USB debugging**
   - Settings › Network & Internet › their Wi-Fi › read out the **IP address**
   Confirm the computer is on the same Wi-Fi.
   On **Windows**, the installer runs inside WSL with the prebuilt APK: follow `docs/windows.md`.
   On a **Mi / Xiaomi TV**, say that PatchWall support is new: if Home doesn't open Lite Home, the
   installer puts PatchWall back by itself.
3. **Choices.** Ask:
   - Look: **holo** (sci-fi starfield, 3D card ring) or **glass** (calm, big clock, macOS-style dock).
     Switchable later from Menu › Theme.
   - Free up memory by turning off preinstalled extras (ad screensaver, Chromecast, Play Movies,
     vendor demo/tracking apps)? **all** or **none**. All are reversible.
4. **Run the installer** from the repo root and stream its output:
   ```
   ./install.sh --ip <IP> --look <holo|glass> --debloat <all|none> --yes
   ```
   - It prints `[n/7] …` steps. Relay each one as it appears, with the ✓ / ! lines under it.
   - The first run downloads build tools (about 1.5 GB) and can take a while. Say so up front.
   - When it says **press Allow**, tell the user to look at their TV and accept (tick "Always allow").
5. **Wrap up.** Ask them to **restart the TV once themselves** (unplug for 10 s, or Settings › Device
   Preferences › Restart) and confirm it opens Lite Home. Then tell them what changed, how to undo
   (`make restore`), and that Menu › Theme switches the look.

## When something fails

The installer is safe to rerun. Read the newest file in `logs/` (last ~40 lines), explain the cause in
one sentence, fix it, rerun.

| Symptom | Fix |
|---|---|
| `unauthorized` | Accept the prompt on the TV. Not shown? Developer options › Revoke USB debugging authorisations, rerun. |
| Can't connect / `offline` | Same Wi-Fi? TV awake? IP changed (check again on the TV)? |
| Build tools fail on macOS | Show the Homebrew error. Outdated Command Line Tools → System Settings › Software Update. |
| No Mac/Homebrew | Use a prebuilt APK from GitHub Releases: `./install.sh --apk <file> …` |
| Wrong home screen / white screen after the restart | Run `make restore` (needs the TV reachable again: rerun `adb connect <IP>:5555` first). |

## Removing more apps (only if the user asks)

1. Run `bash scripts/inventory.sh`, then read `reports/inventory/system-enabled.txt` and
   `reports/inventory/processes.txt` (memory per app).
2. Propose candidates as a short table: app, what it does, memory. **Never** suggest: system UI,
   settings, Play Store, Google Play services, the active keyboard
   (`adb shell settings get secure default_input_method`), voice search (`katniss`), HDMI/TV input apps
   (`*tvinput*`, `*livetv*`, `com.mediatek.*`), or apps they watch on.
3. After the user confirms, append them to `debloat/packages.txt` as batch `3`
   (brand-only apps belong in `debloat/vendors/<brand>.txt`; `scripts/packages.sh <manufacturer>` shows the merged list) and run
   `make debloat BATCH=3`. `scripts/debloat.sh` has a protected list as a safety net; don't edit it to
   get around a skip.
4. Apps the user installed: uninstall (`adb uninstall <pkg>`) only on explicit request.

## Undo

- Everything: `make restore`. One app: `make restore PKG=<package>`.
- Remove Lite Home completely: `make restore`, then `adb uninstall dev.sks.tvlauncher`.

## Never

- Factory reset, uninstall system apps, or use `pm uninstall --user 0` (not reversible here).
- Share or upload `logs/` or `reports/`: they contain the TV's serial number.
