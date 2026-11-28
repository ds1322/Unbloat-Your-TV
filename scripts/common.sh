#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
[[ -s .tv-ip ]] || { echo "run: make connect TV=<ip>" >&2; exit 1; }
SERIAL="$(cat .tv-ip):5555"
tv() { adb -s "$SERIAL" shell "$@" </dev/null | tr -d '\r'; }
