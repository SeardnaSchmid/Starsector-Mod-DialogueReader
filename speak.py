#!/usr/bin/env python3
"""Read Starsector's latest utterance and interrupt playback when the page changes."""
import json
import os
import re
import subprocess
import sys
import tempfile
import time
from pathlib import Path


VOICE_DIR = Path.home() / ".local/share/starsector-dialogue-reader"
PYTHON = VOICE_DIR / "venv/bin/python"
PIPER = VOICE_DIR / "venv/bin/piper"
MODEL = VOICE_DIR / "voices/en_US-lessac-medium.onnx"
KOKORO_MODEL = VOICE_DIR / "voices/kokoro-v1.0.onnx"
KOKORO_VOICES = VOICE_DIR / "voices/voices-v1.0.bin"
KOKORO_SCRIPT = Path(__file__).resolve().with_name("kokoro_say.py")
# Narrator voice and pace. A name (af_heart, bm_george, ...) or a weighted blend (af_heart:0.7,af_bella:0.3).
# Defaults; the game sends the voice and speed chosen in the LunaLib settings menu.
KOKORO_VOICE = "am_michael:0.5,bm_george:0.5"
KOKORO_SPEED = "0.95"
VOICE_SPEC = re.compile(r"[a-z]{2}_[a-z]+(:[0-9.]+)?(,[a-z]{2}_[a-z]+(:[0-9.]+)?)*")
# Slower pacing, softer delivery and longer pauses for a relaxed Piper voice.
NARRATOR = ["--length-scale", "1.18", "--noise-scale", "0.6", "--noise-w-scale", "0.7", "--sentence-silence", "0.5"]


def engines():
    """Available engines, best first. eSpeak NG is always last."""
    found = []
    if os.access(PYTHON, os.X_OK) and KOKORO_MODEL.is_file() and KOKORO_VOICES.is_file() and KOKORO_SCRIPT.is_file():
        found.append("kokoro")
    if os.access(PIPER, os.X_OK) and MODEL.is_file() and MODEL.with_suffix(".onnx.json").is_file():
        found.append("piper")
    return found + ["espeak"]


def voice_settings(payload):
    """Voice and speed from the request, falling back to the defaults when missing or invalid."""
    voice = payload.get("voice")
    if not isinstance(voice, str) or not VOICE_SPEC.fullmatch(voice):
        voice = KOKORO_VOICE
    speed = payload.get("speed")
    if isinstance(speed, (int, float)) and not isinstance(speed, bool) and 0.5 <= speed <= 1.5:
        speed = f"{speed:.2f}"
    else:
        speed = KOKORO_SPEED
    return voice, speed


def play(text, engine, voice=(KOKORO_VOICE, KOKORO_SPEED)):
    if engine == "kokoro":
        command = [str(PYTHON), "-I", str(KOKORO_SCRIPT), str(KOKORO_MODEL), str(KOKORO_VOICES), *voice]
        audio_format = ["--raw", "--format=s16le", "--rate=24000", "--channels=1"]
    elif engine == "piper":
        command = [str(PIPER), "-m", str(MODEL), "--output-raw", *NARRATOR]
        audio_format = ["--raw", "--format=s16le", "--rate=22050", "--channels=1"]
    else:
        command = ["espeak-ng", "-b", "1", "-v", "en-us", "-s", "150", "-g", "6", "--stdin", "--stdout"]
        audio_format = ["--file-format=wav"]
    with tempfile.TemporaryFile() as source:
        source.write(text.encode("utf-8"))
        source.seek(0)
        synth = subprocess.Popen(command, stdin=source, stdout=subprocess.PIPE)
    try:
        player = subprocess.Popen(
            ["paplay", "--client-name=Starsector", "--stream-name=Dialogue Reader",
             *audio_format], stdin=synth.stdout,
        )
    except OSError:
        synth.kill()
        synth.wait()
        raise
    finally:
        synth.stdout.close()
    return synth, player


def start(text, available, voice):
    """Play with the best engine, dropping engines that cannot start."""
    while True:
        try:
            return play(text, available[0], voice)
        except OSError:
            if len(available) == 1:
                raise
            available.pop(0)


def stop(processes):
    for proc in reversed(processes):
        if proc.poll() is None:
            proc.kill()
        proc.wait()


def run(request, cursor):
    last = cursor.read_text() if cursor.exists() else ""
    processes = ()
    text = ""
    available = engines()
    idle_since = time.monotonic()
    try:
        while True:
            try:
                payload = json.loads(request.read_text())
            except (FileNotFoundError, UnicodeDecodeError, json.JSONDecodeError):
                payload = {}
            event = payload.get("id")
            if event and event != last and isinstance(payload.get("text"), str):
                stop(processes)
                processes = ()
                text = payload["text"]
                voice = voice_settings(payload)
                if text:
                    processes = start(text, available, voice)
                last = event
                cursor.write_text(event)
                idle_since = time.monotonic()
            if processes and processes[-1].poll() is not None:
                status = processes[-1].returncode
                if not status and processes[0].wait() and len(available) > 1:
                    failed = available.pop(0)
                    print(f"{failed} synthesis failed. Retrying with {available[0]}.", file=sys.stderr)
                    processes = start(text, available, voice)
                    continue
                stop(processes)
                processes = ()
                if status:
                    raise RuntimeError(f"Audio playback failed with exit status {status}")
                idle_since = time.monotonic()
            if not processes and time.monotonic() - idle_since > 1:
                return
            time.sleep(0.08)
    finally:
        stop(processes)


if __name__ == "__main__":
    run(Path(sys.argv[1]), Path(sys.argv[2]))
