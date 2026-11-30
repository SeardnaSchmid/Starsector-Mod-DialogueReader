#!/usr/bin/env bash
set -eu
voice_dir="$HOME/.local/share/starsector-dialogue-reader"
mkdir -p "$voice_dir/voices"
if [[ ! -x "$voice_dir/venv/bin/python" ]]; then
    uv venv --python 3.12 "$voice_dir/venv"
fi
uv pip install --python "$voice_dir/venv/bin/python" piper-tts==1.8.0
"$voice_dir/venv/bin/python" -m piper.download_voices --download-dir "$voice_dir/voices" en_US-lessac-medium
