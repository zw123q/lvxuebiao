"""Synthesise the bundled royalty-free reminder chime.

Run from the project root:
    python tools/make_chime.py
Output: app/src/main/res/raw/lawstudy_chime.wav
"""

from __future__ import annotations

import math
import struct
import wave
from pathlib import Path

RATE = 44100
DURATION = 2.75
OUT = Path(__file__).resolve().parents[1] / "app/src/main/res/raw/lawstudy_chime.wav"


def bell(t: float, frequency: float, age: float, pan: float) -> tuple[float, float]:
    if age < 0:
        return 0.0, 0.0
    attack = min(1.0, age / 0.008)
    decay = math.exp(-age * 3.1)
    envelope = attack * decay
    partials = ((1.0, 1.0), (2.01, 0.32), (3.02, 0.16), (4.96, 0.07))
    value = 0.0
    for multiple, level in partials:
        value += math.sin(2.0 * math.pi * frequency * multiple * age) * level
    value *= envelope * 0.22
    left = value * math.sqrt((1.0 - pan) * 0.5)
    right = value * math.sqrt((1.0 + pan) * 0.5)
    return left, right


def main() -> None:
    notes = (
        (0.00, 880.00, -0.30),   # A5
        (0.27, 1318.51, 0.25),   # E6
        (0.54, 1760.00, 0.00),   # A6
    )
    total = int(RATE * DURATION)
    frames = bytearray()
    for index in range(total):
        t = index / RATE
        left = right = 0.0
        for start, frequency, pan in notes:
            l, r = bell(t, frequency, t - start, pan)
            left += l
            right += r
        fade = min(1.0, (DURATION - t) / 0.22)
        left = max(-0.98, min(0.98, left * fade))
        right = max(-0.98, min(0.98, right * fade))
        frames += struct.pack("<hh", int(left * 32767), int(right * 32767))

    OUT.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(OUT), "wb") as output:
        output.setnchannels(2)
        output.setsampwidth(2)
        output.setframerate(RATE)
        output.writeframes(frames)
    print(f"Wrote {OUT} ({len(frames)} bytes of PCM)")


if __name__ == "__main__":
    main()
