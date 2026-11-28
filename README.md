# Lite Home

A 150 KB home screen for Android TV. No ads, no recommendations, no lag, and a one-press PS5 button.

<p><img src="docs/holo-ring.png" width="49%"> <img src="docs/liquid-glass.png" width="49%"></p>

On a budget Android TV (Android 10, 1.7 GB RAM) the stock launcher used **~300 MB**; Lite Home uses **~37 MB**.
Apps opened **26–43% faster**. Numbers: [before](docs/benchmarks/baseline.md) · [after](docs/benchmarks/after.md).

## Install

You need an **Android TV / Google TV (Android 10+)** and a **Mac, Linux or Windows** computer on the same Wi-Fi.
On Windows, follow [docs/windows.md](docs/windows.md) (uses WSL and the prebuilt APK).

**Easiest: ask an AI.** Clone this repo, open it in an AI coding agent (GitHub Copilot, Claude Code,
Cursor, Codex) and say:

> Install Lite Home on my TV

It asks for your TV details and IP, shows each step as it runs, and turns nothing off without asking.

**Or run it yourself:**

```sh
git clone https://github.com/imsks/Unbloat-Your-TV && cd Unbloat-Your-TV
./install.sh
```

```
[2/7] Connecting to your TV
  │ connected to 192.168.1.20:5555
  ✓ Connected to 192.168.1.20
[3/7] Reading TV details
  Model:    skyworth FlipkartTV
  Android:  10 (API 29)
  ✓ PS5 found — it gets its own button
```

Every run is saved in `logs/`.

## Which TVs

Any Android TV / Google TV gets the common list (stock launcher + Google extras, `debloat/packages.txt`).
Brand-specific apps are added on top from `debloat/vendors/<brand>.txt`, picked by the TV's manufacturer:

| Brand | Status |
|---|---|
| Skyworth (Flipkart, MarQ, Motorola, Thomson) | Tested |
| Xiaomi / Mi / Redmi (PatchWall) | New, not yet tested on a real TV |

Have another brand? Run `make inventory`, then send a PR with a `debloat/vendors/<brand>.txt` and
the memory each app used (from `reports/inventory/processes.txt`). Don't commit `reports/` itself:
it holds your TV's serial number.

## Use it

- **Left / Right** move between apps. **OK** opens. **Hold OK** to move or remove an app.
- **PS5** switches straight to your console (found over HDMI-CEC).
- **Menu** has All apps, Settings and **Theme** (Holo Ring ⇄ Liquid Glass).

## Undo

```sh
make restore                          # bring back everything that was turned off
adb uninstall dev.sks.tvlauncher      # remove Lite Home
```

A **factory reset** also turns every disabled app back on and brings back the stock home screen.
Run `./install.sh` again afterwards if you want Lite Home back.

Blank or white screen after a restart? Connect again (`adb connect <TV-IP>:5555`) and run `make restore`.

MIT licensed. PRs welcome.
