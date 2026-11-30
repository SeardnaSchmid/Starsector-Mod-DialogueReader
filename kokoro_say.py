"""Synthesize stdin with Kokoro and stream 24 kHz mono s16le audio to stdout.

Usage: kokoro_say.py MODEL VOICES VOICE SPEED

VOICE is a name (af_heart) or a weighted blend (af_heart:0.6,af_bella:0.4).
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


def style(kokoro, voice):
    """Return a voice name, or the weighted average of the blended voices' styles."""
    if "," not in voice and ":" not in voice:
        return voice
    parts = [part.partition(":") for part in voice.split(",")]
    weights = [float(weight or 1) for _, _, weight in parts]
    return sum(kokoro.get_voice_style(name.strip()) * (w / sum(weights)) for (name, _, _), w in zip(parts, weights))


def main(model, voices, voice, speed):
    kokoro = Kokoro(model, voices)
    # British voices (b*) need British phonemes.
    lang = "en-gb" if voice.lstrip().startswith("b") else "en-us"
    voice = style(kokoro, voice)
    out = sys.stdout.buffer
    for sentence, pause in chunks(sys.stdin.read()):
        # Separator lines like "-----" have nothing to pronounce; a short pause stands in for them.
        samples = np.zeros(0, dtype=np.float32)
        if any(c.isalnum() for c in sentence):
            try:
                samples, _ = kokoro.create(sentence, voice=voice, speed=float(speed), lang=lang)
            except ValueError as ex:
                print(f"Skipped unspeakable text {sentence!r}: {ex}", file=sys.stderr)
        audio = np.concatenate([samples, np.zeros(int(RATE * pause), dtype=samples.dtype)])
        out.write((np.clip(audio, -1, 1) * 32767).astype("<i2").tobytes())
        out.flush()


if __name__ == "__main__":
    main(*sys.argv[1:5])
