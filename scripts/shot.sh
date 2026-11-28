#!/usr/bin/env bash
# usage: shot.sh <name> [keyevent...]   - send keys, wait, save reports/shots/<name>.png
source "$(dirname "$0")/common.sh"
name=${1:?usage: shot.sh <name> [keyevent...]}; shift
(($#)) && { tv input keyevent "$@"; sleep 2; }
mkdir -p reports/shots
tv screencap -p /sdcard/shot.png >/dev/null 2>&1
adb -s "$SERIAL" pull /sdcard/shot.png "reports/shots/$name.png" >/dev/null
tv rm /sdcard/shot.png
sips -Z 960 "reports/shots/$name.png" >/dev/null
echo "reports/shots/$name.png"
