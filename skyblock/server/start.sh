#!/bin/sh
# Starts the Solo Skyblock server on Linux or a Mac: sh start.sh
cd "$(dirname "$0")" || exit 1
# How much memory the server may use. The computer needs a few GB more than this. 3G is enough for a few friends.
MEMORY=16G

java=java
# Fabric for 1.21.1 doesn't run on every newer Java, so only 21 will do.
if ! java -version 2>&1 | grep -q 'version "21'; then
    java=$(find java -name java -path '*/bin/java' 2>/dev/null | head -1)
    if [ -z "$java" ]; then
        echo "Getting Java 21 (about 45 MB, only the first time)..."
        case $(uname -s) in Darwin) os=mac;; *) os=linux;; esac
        case $(uname -m) in arm64|aarch64) arch=aarch64;; *) arch=x64;; esac
        mkdir -p java
        curl -fL "https://api.adoptium.net/v3/binary/latest/21/ga/$os/$arch/jre/hotspot/normal/eclipse" | tar -xz -C java
        java=$(find java -name java -path '*/bin/java' | head -1)
        [ -n "$java" ] || { echo "Java could not be downloaded. Check your internet connection and try again."; exit 1; }
    fi
fi

if ! grep -qs '^eula=true' eula.txt; then
    echo "Minecraft servers need you to agree to the Minecraft EULA: https://aka.ms/MinecraftEULA"
    printf 'Type yes if you agree: '
    read -r answer
    [ "$answer" = yes ] || exit 1
    echo eula=true > eula.txt
fi

echo 'Starting. It is ready when it says "Done". Join with the address: localhost'
echo "To stop it, type stop and press Enter."
exec "$java" -Xms1G -Xmx$MEMORY -jar fabric-server.jar nogui
