#!/usr/bin/env bash
set -eu
cd -- "$(dirname -- "$0")"
game=${1:-"$HOME/Games/starsector"}
classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
"$game/jre_linux/bin/javac" --release 17 -cp "$game/*" -d "$classes" src/reader/DialogueReader.java
mkdir -p jars
"$game/jre_linux/bin/jar" cf jars/dialogue-reader.jar -C "$classes" .
