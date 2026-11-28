#!/usr/bin/env bash
# usage: debloat.sh <home|1|2|3>   - disable-user only (reversible), logged to debloat/applied.log
source "$(dirname "$0")/common.sh"
batch=${1:?usage: debloat.sh <home|1|2|3>}
log=debloat/applied.log
touch "$log"

# Never touched, whatever the lists say: boot, settings, Play, voice, HDMI / live TV, system updates, keyboards, the 4 apps.
protected='^(android|com\.android\.(systemui|tv\.settings|vending|bluetooth|shell|providers\..*)|com\.google\.android\.(gms|gsf|katniss|packageinstaller|permissioncontroller|webview|inputmethod\.latin|youtube\.tv|youtube\.tvmusic)|in\.startv\.hotstar|com\.mediatek\..*|com\.mstar\..*|com\.smartdevice\.livetv|com\.netflix\.ninja|com\.amazon\.amazonvideo\.livingroom|com\.spotify\.tv\.android|dev\.sks\.tvlauncher|.*\.(tvplayer|tvinput|livetv|upgrade|updater|ota)(\..*)?)$'

if [[ $batch == home && -z $(tv pm path dev.sks.tvlauncher) ]]; then
  echo "refusing: install the new launcher first (make install)" >&2; exit 1
fi

brand=$(tv getprop ro.product.manufacturer)
bash scripts/packages.sh "$brand" "$batch" | awk '{print $2}' | while read -r pkg; do
  if [[ $pkg =~ $protected ]]; then echo "skip (protected) $pkg"; continue; fi
  if tv pm disable-user --user 0 "$pkg" | grep -q 'disabled-user'; then
    echo "$pkg" >> "$log"; echo "disabled $pkg"
  else
    echo "not present $pkg"
  fi
done
sort -u -o "$log" "$log"
