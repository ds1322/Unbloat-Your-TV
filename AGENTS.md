# AGENTS.md

Lite Home: a tiny Android TV launcher plus an installer that runs from a Mac/Linux machine (or Windows via WSL) over Wi-Fi.

- **User wants to install, debloat, or undo?** Follow [skills/install-lite-home/SKILL.md](skills/install-lite-home/SKILL.md).
- **Developing?** Kotlin, plain Android Views, no AndroidX. Code in `app/src/main/kotlin/dev/sks/tvlauncher/`:
  `HomeActivity` (shared logic, menus), `HoloUi` / `GlassUi` (the two looks), `Tiles` (apps + HDMI inputs).
  `make build`, `make install`. Keep it light: the target is a 1.5 GB-RAM TV with a weak GPU. Measure with
  `adb shell dumpsys gfxinfo dev.sks.tvlauncher` before and after visual changes.
- **Debloat lists:** `debloat/packages.txt` (all TVs) + `debloat/vendors/<brand>.txt`, merged by `scripts/packages.sh`.
