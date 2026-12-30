#!/bin/sh
# Puts together the server that people only have to unzip and start: tools/serverzip.sh mod.jar out.zip
set -e
here=$(cd "$(dirname "$0")/.." && pwd); jar=$(realpath "$1"); out=$(realpath -m "$2"); tmp=$(mktemp -d); dir="$tmp/solo-skyblock-server"
get() { sed -n "s/^$1=//p" "$here/gradle.properties"; }
mkdir -p "$dir/mods" "$(dirname "$out")"
cp "$here"/server/* "$dir"; cp "$jar" "$dir/mods"
api=$(get fabric_version)
curl -fsSL -o "$dir/mods/fabric-api-$api.jar" "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/$(echo "$api" | sed 's/+/%2B/')/fabric-api-$(echo "$api" | sed 's/+/%2B/').jar"
curl -fsSL -o "$dir/fabric-server.jar" "https://meta.fabricmc.net/v2/versions/loader/$(get minecraft_version)/$(get loader_version)/$(get installer_version)/server/jar"
rm -f "$out" && cd "$tmp" && zip -qr "$out" solo-skyblock-server
rm -r "$tmp"
