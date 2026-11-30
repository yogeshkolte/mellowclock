#!/usr/bin/env bash
# Fails if a sound file that has shipped (spec/shipped_sounds.lock) is gone, so an app
# update can never leave an existing alarm pointing at a missing bundled sound.
set -euo pipefail
cd "$(dirname "$0")/.."
lock=spec/shipped_sounds.lock
missing=0
while IFS= read -r line; do
  line="${line%%#*}"; line="$(echo "$line" | tr -d '[:space:]')"
  [ -z "$line" ] && continue
  case "$line" in
    ios:*)
      f="${line#ios:}"
      [ -f "ios/MellowClock/Resources/Sounds/$f" ] || { echo "missing iOS sound: $f"; missing=1; } ;;
    android:*)
      r="${line#android:}"
      stem=$(python3 -c "import json,sys; e=[x for x in json.load(open('spec/sound_catalog.json')) if x['androidRaw']==sys.argv[1]]; print(e[0]['stemFile'] if e else '')" "$r")
      if [ -z "$stem" ]; then echo "no catalog entry for android raw: $r"; missing=1
      elif [ ! -f "spec/$stem" ]; then echo "missing stem for $r: spec/$stem"; missing=1; fi ;;
    *) echo "bad line in $lock: $line"; missing=1 ;;
  esac
done < "$lock"
[ "$missing" -eq 0 ] && echo "shipped sounds present"
exit "$missing"
