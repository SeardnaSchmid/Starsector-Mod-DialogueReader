#!/usr/bin/env bash
set -eu
cd -- "$(dirname -- "$0")"
game=${1:-"$HOME/Games/starsector"}
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
# LunaLib is an optional dependency for the in-game settings menu.
"$game/jre_linux/bin/javac" --release 17 -cp "$game/*:$game/mods/LunaLib/jars/*" -d "$classes" src/reader/*.java
mkdir -p jars
"$game/jre_linux/bin/jar" cf jars/dialogue-reader.jar -C "$classes" .
