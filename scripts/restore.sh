#!/usr/bin/env bash
# usage: restore.sh [package...]   - re-enable given packages, or everything in debloat/applied.log
source "$(dirname "$0")/common.sh"
log=debloat/applied.log
touch "$log"
(($#)) || set -- $(cat "$log")
(($#)) || { echo "nothing to restore"; exit 0; }

for pkg in "$@"; do
  tv pm enable --user 0 "$pkg"
  grep -vxF "$pkg" "$log" > "$log.tmp" || true
  mv "$log.tmp" "$log"
done
