#!/usr/bin/env python3
"""Check how well several phones' recordings are synchronised, using a clap (or a flash).

Roadmap step 2: after recording with RecSync (or the app), clap once in view of every phone.
This finds the clap in each recording's audio (sharpest energy onset) or, with --flash, the
biggest jump in frame brightness, and prints each phone's offset from the first.

    python tools/sync_check.py cam1.mp4 cam3.mp4 cam4.mp4
    python tools/sync_check.py --flash cam1.mp4 cam3.mp4

Audio extraction needs ffmpeg on the PATH. Offsets above about 1 ms mean the 3D fusion will smear.
"""
from __future__ import annotations

import argparse
import subprocess
import sys

import cv2
import numpy as np


def onset_time(samples: np.ndarray, rate: int, hop: int = 48) -> float:
    """Time (s) of the sharpest rise in short-time energy."""
    n = len(samples) // hop
    if n < 3:
        raise ValueError("audio too short")
    frames = samples[: n * hop].reshape(n, hop).astype(np.float64)
    energy = np.sqrt((frames ** 2).mean(axis=1)) + 1e-9
    rise = energy[1:] / energy[:-1]
    i = int(np.argmax(rise)) + 1
    # Refine to the first sample above half the peak inside the onset frame.
    seg = np.abs(samples[i * hop:(i + 1) * hop])
    j = int(np.argmax(seg >= seg.max() / 2)) if seg.size else 0
    return (i * hop + j) / rate


def audio_of(video: str, rate: int = 48_000) -> np.ndarray:
    out = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", video, "-ac", "1", "-ar", str(rate), "-f", "f32le", "-"],
        check=True, capture_output=True,
    ).stdout
    return np.frombuffer(out, dtype=np.float32)


def flash_time(video: str) -> float:
    cap = cv2.VideoCapture(video)
    fps = cap.get(cv2.CAP_PROP_FPS) or 60.0
    prev = None
    best, best_i, i = -1.0, 0, 0
    while True:
        ok, img = cap.read()
        if not ok:
            break
        m = float(cv2.cvtColor(img, cv2.COLOR_BGR2GRAY).mean())
        if prev is not None and m - prev > best:
            best, best_i = m - prev, i
        prev = m
        i += 1
    cap.release()
    return best_i / fps


def main(argv=None) -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("videos", nargs="+")
    p.add_argument("--flash", action="store_true", help="use a light flash instead of a clap")
    a = p.parse_args(argv)
    times = [flash_time(v) if a.flash else onset_time(audio_of(v), 48_000) for v in a.videos]
    ref = times[0]
    for v, t in zip(a.videos, times):
        print(f"{v}: event at {t * 1000:9.2f} ms, offset {(t - ref) * 1000:+8.2f} ms")
    return 0


if __name__ == "__main__":
    sys.exit(main())
