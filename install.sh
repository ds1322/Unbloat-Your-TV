#!/usr/bin/env bash
# Lite Home installer. Asks what it needs, shows every step, logs everything to logs/.
# usage: ./install.sh [--ip 192.168.1.20] [--look holo|glass] [--debloat none|launcher|all] [--reboot-test yes|no]
#                     [--apk file.apk] [--yes]
set -uo pipefail
cd "$(dirname "$0")"

IP="" LOOK="" DEBLOAT="" REBOOT_TEST="" APK="" YES=0
while (($#)); do
  case $1 in
    --ip) IP=$2; shift ;;
    --look) LOOK=$2; shift ;;
    --debloat) DEBLOAT=$2; shift ;;
    --reboot-test) REBOOT_TEST=$2; shift ;;
    --apk) APK=$2; shift ;;
    --yes|-y) YES=1 ;;
    -h|--help) sed -n '2,4p' "$0"; exit 0 ;;
    *) echo "unknown option: $1"; exit 2 ;;
  esac
  shift
done

mkdir -p logs
LOG="logs/install-$(date +%Y%m%d-%H%M%S).log"
PKG=dev.sks.tvlauncher
STEP=0 TOTAL=7
B=$'\e[1m' D=$'\e[2m' G=$'\e[32m' R=$'\e[31m' Y=$'\e[33m' N=$'\e[0m'

step() { STEP=$((STEP + 1)); printf '\n%s[%d/%d] %s%s\n' "$B" "$STEP" "$TOTAL" "$1" "$N" | tee -a "$LOG"; }
ok()   { printf '  %s✓%s %s\n' "$G" "$N" "$1" | tee -a "$LOG"; }
say()  { printf '  %s\n' "$1" | tee -a "$LOG"; }
warn() { printf '  %s!%s %s\n' "$Y" "$N" "$1" | tee -a "$LOG"; }
die()  { printf '  %s✗ %s%s\n\n  Full log: %s\n' "$R" "$1" "$N" "$LOG" | tee -a "$LOG"; exit 1; }

# Show a command's output live (dimmed) and keep it in the log.
run() {
  echo "\$ $*" >>"$LOG"
  "$@" 2>&1 | tee -a "$LOG" | while IFS= read -r line; do printf '  %s│ %s%s\n' "$D" "$line" "$N"; done
  return "${PIPESTATUS[0]}"
}

ask() { # ask VAR "question" [default]
  local _var=$1 _q=$2 _def=${3:-} _ans
  [[ -n ${!_var:-} ]] && return
  if ((YES)) && [[ -n $_def ]]; then printf -v "$_var" %s "$_def"; return; fi
  read -r -p "  ? $_q${_def:+ [$_def]} " _ans
  printf -v "$_var" %s "${_ans:-$_def}"
}

# Always succeeds: with pipefail, `tv … | grep -q` would otherwise fail when grep exits early (SIGPIPE).
tv() { adb -s "$IP:5555" shell "$@" </dev/null 2>/dev/null | tr -d '\r'; return 0; }
free_mb() { tv grep MemAvailable /proc/meminfo | awk '{print int($2/1024)}'; }

# Home is ours if Android resolves HOME to us and, after pressing Home, we end up in front (allow 10 s).
is_home() {
  [[ $(tv cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1) == "$PKG/.HomeActivity" ]] || return 1
  tv input keyevent KEYCODE_HOME
  for _ in 1 2 3 4 5; do
    sleep 2
    tv dumpsys activity activities | grep -m1 mResumedActivity | grep -q "$PKG/" && return 0
  done
  return 1
}

wait_boot() {
  printf '  waiting for the TV to restart '
  sleep 20
  for _ in $(seq 60); do
    adb connect "$IP:5555" >/dev/null 2>&1
    [[ $(tv getprop sys.boot_completed) == 1 ]] && { printf ' done\n'; sleep 15; return 0; }
    printf '.'; sleep 5
  done
  printf '\n'; return 1
}

restore_home() {
  warn "Lite Home didn't come up as the home screen. Putting the stock launcher back."
  run bash scripts/restore.sh $(awk '$1 == "home" {print $2}' debloat/packages.txt)
}

echo "${B}Lite Home installer${N}  ${D}(log: $LOG)${N}"

# 1 ─────────────────────────────────────────────────────────────
step "Checking your computer"
if ! command -v adb >/dev/null; then
  command -v brew >/dev/null || die "adb is missing. Install Android platform-tools: https://developer.android.com/tools/releases/platform-tools"
  run brew install --cask android-platform-tools || die "Couldn't install adb"
fi
ok "adb $(adb version | head -1 | awk '{print $NF}')"
if [[ -n $APK ]]; then
  [[ -f $APK ]] || die "APK not found: $APK"
  ok "Using prebuilt APK $APK"
elif [[ -x "$(make -s -f Makefile print-java 2>/dev/null)" && -d "$(make -s -f Makefile print-sdk 2>/dev/null)/platforms" ]]; then
  ok "Java 17 and Android SDK found"
elif command -v brew >/dev/null; then
  warn "Build tools are missing (Java 17 + Android SDK, about 1.5 GB)."
  ans=""; ask ans "Install them now with Homebrew? (y/n)" y
  [[ $ans == y* ]] || die "Need build tools, or run with --apk <file> using the APK from the GitHub Releases page."
  run make setup || die "Tool install failed"
  ok "Build tools installed"
else
  die "No build tools. Download the APK from the GitHub Releases page and run: ./install.sh --apk lite-home.apk"
fi

# 2 ─────────────────────────────────────────────────────────────
step "Connecting to your TV"
if [[ -z $IP ]]; then
  say "On the TV:"
  say "  1. Settings › Device Preferences › About › press ${B}Build${N} 7 times"
  say "  2. Settings › Device Preferences › Developer options › turn on ${B}USB debugging${N}"
  say "  3. Settings › Network & Internet › your Wi-Fi › note the ${B}IP address${N}"
  ask IP "TV IP address:"
fi
[[ $IP =~ ^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "'$IP' doesn't look like an IP address (e.g. 192.168.1.20)"
run adb connect "$IP:5555"
state=""
for i in $(seq 30); do
  state=$(adb devices | awk -v s="$IP:5555" '$1 == s {print $2}')
  [[ $state == device ]] && break
  [[ $state == unauthorized && $i == 1 ]] && say "${Y}Look at your TV: press ${B}Allow${N}${Y} (tick \"Always allow\").${N}"
  [[ -z $state ]] && adb connect "$IP:5555" >/dev/null 2>&1
  sleep 2
done
[[ $state == device ]] || die "Couldn't connect (state: ${state:-none}). Check the IP, that USB debugging is on, and that both are on the same Wi-Fi."
echo "$IP" >.tv-ip
ok "Connected to $IP"

# 3 ─────────────────────────────────────────────────────────────
step "Reading TV details"
model="$(tv getprop ro.product.manufacturer) $(tv getprop ro.product.model)"
release=$(tv getprop ro.build.version.release)
sdk=$(tv getprop ro.build.version.sdk)
ram=$(tv grep MemTotal /proc/meminfo | awk '{print int($2/1024)}')
FREE_BEFORE=$(free_mb)
say "Model:    $model"
say "Android:  $release (API $sdk)"
say "Memory:   $ram MB total, $FREE_BEFORE MB free"
((sdk >= 29)) || die "Lite Home needs Android 10 or newer."
tv pm list features | grep -q android.software.leanback || die "This doesn't look like an Android TV."
cec=$(tv dumpsys hdmi_control | grep -oE 'display_name: [^:]+ power_status: [0-9]+ physical_address: [^ ]+ port_id: [0-9]+' |
  grep -v 'port_id: -1' | sed -E 's/display_name: (.*) power_status.*port_id: ([0-9]+)/\1 on HDMI \2/' | sort -u)
if [[ -n $cec ]]; then while IFS= read -r d; do say "HDMI:     $d"; done <<<"$cec"; fi
grep -q PlayStation <<<"$cec" && ok "PS5 found — it gets its own button" ||
  say "No PS5 seen right now. Have one? Switch it on any time; the PS5 button appears by itself."
ok "TV is compatible"

# 4 ─────────────────────────────────────────────────────────────
step "Building Lite Home"
if [[ -z $APK ]]; then
  # Show real progress (downloads, compile, errors), hide Gradle's per-task noise.
  run bash -c 'make -s build 2>&1 | grep -vE "UP-TO-DATE|NO-SOURCE|SKIPPED|^> Task|^$|actionable tasks"; exit ${PIPESTATUS[0]}' || die "Build failed"
  APK=app/build/outputs/apk/release/app-release.apk
fi
ok "APK ready ($(du -h "$APK" | cut -f1))"

# 5 ─────────────────────────────────────────────────────────────
step "Installing on your TV"
run adb -s "$IP:5555" install -r "$APK" || die "Install failed"
ask LOOK "Pick a look — holo (sci-fi) or glass (calm):" holo
[[ $LOOK == glass ]] || LOOK=holo
tv am start -W -n "$PKG/.HomeActivity" --es look "$LOOK" | grep -q 'Status: ok' || die "Lite Home didn't start"
ok "Installed and opened ($LOOK look) — have a look at your TV"

# 6 ─────────────────────────────────────────────────────────────
step "Making it your home screen"
say "This turns off the TV's own launcher (the biggest memory user). Undo any time: ${B}make restore${N}"
ans=""; ask ans "Continue? (y/n)" y
[[ $ans == y* ]] || die "Stopped. Lite Home is installed; open it from the TV's app list."
run bash scripts/debloat.sh home
run adb -s "$IP:5555" shell cmd package set-home-activity "$PKG/.HomeActivity"
is_home || { restore_home; die "Home button didn't open Lite Home. Your TV is back to normal."; }
ok "Home button opens Lite Home"
ask REBOOT_TEST "Restart the TV once to double-check? (yes/no)" yes
if [[ $REBOOT_TEST == y* ]]; then
  run adb -s "$IP:5555" reboot
  wait_boot || die "TV didn't come back. Turn it on, then run: make restore"
  if ! is_home; then restore_home; die "TV didn't start into Lite Home. It's back to normal — please open an issue with this log."; fi
  ok "TV starts straight into Lite Home"
fi

# 7 ─────────────────────────────────────────────────────────────
step "Freeing up memory"
say "Optional: turn off preinstalled extras (ad screensaver, Chromecast, Play Movies, vendor demo/tracking apps)."
say "Only apps found on this TV are touched, and each one can be turned back on."
while read -r b p rest; do
  [[ $b =~ ^[123]$ && -n $(tv pm path "$p") ]] && say "  ${D}$p  ${rest#\#}${N}"
done < <(grep -vE '^[[:space:]]*(#|$)' debloat/packages.txt)
ask DEBLOAT "Turn these off? (all / none)" all
if [[ $DEBLOAT == all ]]; then
  for b in 1 2 3; do run bash scripts/debloat.sh "$b"; done
  ok "Extras turned off"
else
  say "Skipped."
fi

printf '\n%s✓ Done.%s  Restart the TV once for the full memory saving (it had %s MB free before).\n' "$G$B" "$N" "$FREE_BEFORE" | tee -a "$LOG"
say "Switch looks: Menu › Theme.    Undo everything: ${B}make restore${N}    Full log: $LOG"
