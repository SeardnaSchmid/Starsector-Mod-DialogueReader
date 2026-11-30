#!/usr/bin/env bash
# Install Kokoro (preferred) and Piper (fallback) into a local venv with their voice files.
set -eu
voice_dir="$HOME/.local/share/starsector-dialogue-reader"
mkdir -p "$voice_dir/voices"
if [[ ! -x "$voice_dir/venv/bin/python" ]]; then
    uv venv --python 3.12 "$voice_dir/venv"
fi
uv pip install --python "$voice_dir/venv/bin/python" piper-tts==1.8.0 kokoro-onnx==0.6.1
"$voice_dir/venv/bin/python" -m piper.download_voices --download-dir "$voice_dir/voices" en_US-lessac-medium
base=https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0
for file in kokoro-v1.0.onnx voices-v1.0.bin; do
    if [[ ! -f "$voice_dir/voices/$file" ]]; then
        curl -fL -o "$voice_dir/voices/$file.part" "$base/$file"
        mv "$voice_dir/voices/$file.part" "$voice_dir/voices/$file"
    fi
done
