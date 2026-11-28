#!/usr/bin/env bash
# Read-only snapshot of what is installed and running on the TV.
source "$(dirname "$0")/common.sh"
out=reports/inventory
mkdir -p "$out"

tv getprop > "$out/getprop.txt"
tv pm list packages -s -e | sed 's/^package://' | sort > "$out/system-enabled.txt"
tv pm list packages -d | sed 's/^package://' | sort > "$out/disabled.txt"
tv pm list packages -3 | sed 's/^package://' | sort > "$out/user-apps.txt"
tv cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME > "$out/home-handlers.txt"
tv cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER > "$out/tv-apps.txt"
tv cmd package query-activities --brief -a android.intent.action.VIEW -d content://android.media.tv/passthrough/x > "$out/hdmi-handlers.txt"
tv dumpsys tv_input > "$out/tv_input.txt"
tv ps -A -o RSS,USER,NAME | sort -rn > "$out/processes.txt"
tv dumpsys meminfo > "$out/meminfo.txt"

wc -l "$out"/*.txt
