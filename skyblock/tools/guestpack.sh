#!/bin/sh
# Zips the resource pack that servers offer to players without the mod: tools/guestpack.sh out.zip
set -e
here=$(cd "$(dirname "$0")" && pwd); out=$(realpath -m "$1"); dir=$(mktemp -d)
cp -r "$here/../src/main/resources/assets" "$here/../src/main/resources/resourcepacks/skyblock_icons/." "$here/guestpack/." "$dir"
mkdir -p "$(dirname "$out")" && rm -f "$out" && cd "$dir" && find . -exec touch -t 202001010000 {} + && find . -type f | LC_ALL=C sort | zip -qX "$out" -@
rm -r "$dir"
