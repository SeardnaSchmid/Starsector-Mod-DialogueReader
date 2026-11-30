#!/usr/bin/env python3
"""Read Starsector's latest utterance and interrupt playback when the page changes."""
import json
import os
import subprocess
import sys
import tempfile
import time
from pathlib import Path


VOICE_DIR = Path.home() / ".local/share/starsector-dialogue-reader"
PIPER = VOICE_DIR / "venv/bin/piper"
MODEL = VOICE_DIR / "voices/en_US-lessac-medium.onnx"
# Slower pacing, softer delivery and longer pauses for a relaxed narrator voice.
NARRATOR = ["--length-scale", "1.18", "--noise-scale", "0.6", "--noise-w-scale", "0.7", "--sentence-silence", "0.5"]


def piper_ready():
    return os.access(PIPER, os.X_OK) and MODEL.is_file() and MODEL.with_suffix(".onnx.json").is_file()


def play(text, use_piper):
    if use_piper:
        command = [str(PIPER), "-m", str(MODEL), "--output-raw", *NARRATOR]
        audio_format = ["--raw", "--format=s16le", "--rate=22050", "--channels=1"]
    else:
        command = ["espeak-ng", "-b", "1", "-v", "en-us", "-s", "150", "-g", "6", "--stdin", "--stdout"]
        audio_format = ["--file-format=wav"]
    with tempfile.TemporaryFile() as source:
        source.write(text.encode("utf-8"))
        source.seek(0)
        synth = subprocess.Popen(
            command,
            stdin=source, stdout=subprocess.PIPE,
        )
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


def stop(processes):
    for proc in reversed(processes):
        if proc.poll() is None:
            proc.kill()
        proc.wait()


def run(request, cursor):
    last = cursor.read_text() if cursor.exists() else ""
    processes = ()
    text = ""
    use_piper = piper_ready()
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
                if text:
                    try:
                        processes = play(text, use_piper)
                    except OSError:
                        if not use_piper:
                            raise
                        use_piper = False
                        processes = play(text, False)
                last = event
                cursor.write_text(event)
                idle_since = time.monotonic()
            if processes and processes[-1].poll() is not None:
                status = processes[-1].returncode
                if not status and processes[0].wait() and use_piper:
                    print("Piper synthesis failed. Retrying with eSpeak NG.", file=sys.stderr)
                    use_piper = False
                    processes = play(text, False)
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
