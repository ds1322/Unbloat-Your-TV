#!/usr/bin/env bash
# usage: packages.sh <manufacturer> [batch]
# Prints "<batch> <package> # reason" lines: debloat/packages.txt plus debloat/vendors/<brand>.txt for this TV.
cd "$(dirname "$0")/.."
brand=$(tr '[:upper:]' '[:lower:]' <<<"${1:-}" | tr -d '[:space:]')
case $brand in
  xiaomi|mi|redmi) brand=xiaomi ;;
  skyworth|flipkart|marq|sw) brand=skyworth ;;
esac
files=(debloat/packages.txt)
[[ -n $brand && -f debloat/vendors/$brand.txt ]] && files+=("debloat/vendors/$brand.txt")
grep -hvE '^[[:space:]]*(#|$)' "${files[@]}" | awk -v b="${2:-}" 'b == "" || $1 == b'
