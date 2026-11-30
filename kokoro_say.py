"""Synthesize stdin with Kokoro and stream 24 kHz mono s16le audio to stdout.

Usage: kokoro_say.py MODEL VOICES VOICE SPEED
"""
import re
import sys

import numpy as np
from kokoro_onnx import Kokoro

RATE = 24000
SENTENCE_PAUSE = 0.35
PARAGRAPH_PAUSE = 0.7


def chunks(text):
    """Yield (sentence, pause) so playback starts after the first sentence."""
    for paragraph in (p.strip() for p in text.splitlines()):
        if not paragraph:
            continue
        sentences = [s for s in re.split(r'(?<=[.!?…]["”])\s+|(?<=[.!?…])\s+', paragraph) if s.strip()]
        for i, sentence in enumerate(sentences):
            yield sentence, PARAGRAPH_PAUSE if i == len(sentences) - 1 else SENTENCE_PAUSE


def main(model, voices, voice, speed):
    kokoro = Kokoro(model, voices)
    # British voices (b*) need British phonemes.
    lang = "en-gb" if voice.startswith("b") else "en-us"
    out = sys.stdout.buffer
    for sentence, pause in chunks(sys.stdin.read()):
        samples, _ = kokoro.create(sentence, voice=voice, speed=float(speed), lang=lang)
        audio = np.concatenate([samples, np.zeros(int(RATE * pause), dtype=samples.dtype)])
        out.write((np.clip(audio, -1, 1) * 32767).astype("<i2").tobytes())
        out.flush()


if __name__ == "__main__":
    main(*sys.argv[1:5])
