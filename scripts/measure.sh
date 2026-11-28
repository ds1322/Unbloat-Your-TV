#!/usr/bin/env bash
# usage: measure.sh <baseline|after> [--reboot]   -> reports/<label>.md
source "$(dirname "$0")/common.sh"
label=${1:?usage: measure.sh <baseline|after> [--reboot]}
apps=(youtube:com.google.android.youtube.tv netflix:com.netflix.ninja
      prime:com.amazon.amazonvideo.livingroom spotify:com.spotify.tv.android)

if [[ ${2:-} == --reboot ]]; then
  echo "rebooting, then 2 min idle..."
  adb -s "$SERIAL" reboot || true
  sleep 20
  until adb connect "$SERIAL" | grep -q connected && [[ $(tv getprop sys.boot_completed 2>/dev/null) == 1 ]]; do sleep 5; done
  sleep 120
fi

kb() { tv grep "$1" /proc/meminfo | awk '{print $2}'; }
avail=$(kb MemAvailable); total=$(kb MemTotal)
procs=$(tv ps -A | wc -l)

# Cold start: force-stop, launch, read TotalTime (ms); average of 3.
cold_start() {
  local act sum=0 n=0 t
  act=$(tv cmd package resolve-activity --brief -c android.intent.category.LEANBACK_LAUNCHER "$1" | tail -1)
  [[ $act == */* ]] || { echo "n/a"; return; }
  for _ in 1 2 3; do
    tv am force-stop "$1"; sleep 2
    t=$(tv am start -W -n "$act" | awk '/TotalTime/{print $2}')
    tv input keyevent KEYCODE_HOME; sleep 4
    [[ -n $t ]] && { sum=$((sum + t)); n=$((n + 1)); }
  done
  ((n)) && echo $((sum / n)) || echo "n/a"
}

tv am start -a android.settings.SETTINGS >/dev/null; sleep 3
# HOT launches report TotalTime 0; WaitTime is the real switch time.
home_ms=$(tv am start -W -a android.intent.action.MAIN -c android.intent.category.HOME | awk '/WaitTime/{print $2}')

{
  echo "# $label - $(date '+%Y-%m-%d %H:%M')"
  echo
  echo "| Metric | Value |"
  echo "|---|---|"
  echo "| MemAvailable | $((avail / 1024)) MB of $((total / 1024)) MB |"
  echo "| Processes | $procs |"
  echo "| Home launch | ${home_ms:-n/a} ms |"
  for a in "${apps[@]}"; do
    echo "| ${a%%:*} cold start | $(cold_start "${a#*:}") ms |"
  done
  echo
  echo "## Top 15 processes by RSS (KB)"
  echo '```'
  tv ps -A -o RSS,NAME | sort -rn | head -15
  echo '```'
} | tee "reports/$label.md"
