#!/usr/bin/env python3
"""Find a tennis ball in recorded match video, frame by frame, and write detections to CSV.

Roadmap step 1: before building any Android UI, measure how often a cheap detector finds the
ball in real turf footage (day vs night, ball colour). The detector mirrors the app's
ColorMotionDetector: a yellow-green / pink colour mask ANDed with frame-to-frame motion, then the
most ball-shaped blob.

    python tools/track_offline.py match_cam3.mp4 --out cam3.csv --preview

CSV columns: frame, t_ms, u, v, radius_px, score (empty u/v when no ball was found).
"""
from __future__ import annotations

import argparse
import csv
import math
import sys
from dataclasses import dataclass

import cv2
import numpy as np

# OpenCV HSV ranges (H 0-179). Fluorescent tennis-ball yellow-green and pink taped balls.
COLOURS = {
    "yellow": ((25, 80, 120), (45, 255, 255)),
    "pink": ((150, 60, 120), (175, 255, 255)),
}


@dataclass
class Detection:
    u: float
    v: float
    radius: float
    score: float


class Detector:
    def __init__(self, colours=("yellow", "pink"), motion_threshold=18, min_area=6, max_area=2500):
        self.colours = [COLOURS[c] for c in colours]
        self.motion_threshold = motion_threshold
        self.min_area = min_area
        self.max_area = max_area
        self.prev_gray = None

    def detect(self, bgr: np.ndarray) -> Detection | None:
        gray = cv2.cvtColor(bgr, cv2.COLOR_BGR2GRAY)
        prev, self.prev_gray = self.prev_gray, gray
        if prev is None or prev.shape != gray.shape:
            return None
        motion = cv2.absdiff(gray, prev) >= self.motion_threshold
        hsv = cv2.cvtColor(bgr, cv2.COLOR_BGR2HSV)
        colour = np.zeros(gray.shape, bool)
        for lo, hi in self.colours:
            colour |= cv2.inRange(hsv, np.array(lo), np.array(hi)) > 0
        mask = (motion & colour).astype(np.uint8)
        mask = cv2.morphologyEx(mask, cv2.MORPH_CLOSE, np.ones((3, 3), np.uint8))
        n, _, stats, centroids = cv2.connectedComponentsWithStats(mask, connectivity=4)
        best = None
        for i in range(1, n):
            x, y, w, h, area = stats[i]
            if not self.min_area <= area <= self.max_area:
                continue
            aspect = min(w, h) / max(w, h)
            r = max(w, h) / 2
            fill = min(area / (math.pi * r * r), 1.0)
            score = 0.5 * aspect + 0.5 * fill
            if best is None or score > best.score:
                cx, cy = centroids[i]
                best = Detection(float(cx), float(cy), math.sqrt(area / math.pi), float(score))
        return best


def run(video: str, out: str, preview: bool = False, min_score: float = 0.4) -> dict:
    cap = cv2.VideoCapture(video)
    if not cap.isOpened():
        raise SystemExit(f"cannot open {video}")
    fps = cap.get(cv2.CAP_PROP_FPS) or 60.0
    det = Detector()
    frames = found = 0
    with open(out, "w", newline="") as f:
        w = csv.writer(f)
        w.writerow(["frame", "t_ms", "u", "v", "radius_px", "score"])
        while True:
            ok, img = cap.read()
            if not ok:
                break
            d = det.detect(img)
            if d is not None and d.score < min_score:
                d = None
            t_ms = frames * 1000.0 / fps
            if d:
                found += 1
                w.writerow([frames, f"{t_ms:.2f}", f"{d.u:.1f}", f"{d.v:.1f}", f"{d.radius:.1f}", f"{d.score:.2f}"])
                if preview:
                    cv2.circle(img, (int(d.u), int(d.v)), int(d.radius) + 6, (0, 0, 255), 2)
            else:
                w.writerow([frames, f"{t_ms:.2f}", "", "", "", ""])
            if preview:
                cv2.imshow("track", img)
                if cv2.waitKey(1) == 27:
                    break
            frames += 1
    cap.release()
    if preview:
        cv2.destroyAllWindows()
    return {"frames": frames, "found": found, "rate": found / frames if frames else 0.0}


def main(argv=None) -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("video")
    p.add_argument("--out", default="detections.csv")
    p.add_argument("--preview", action="store_true", help="show detections while running (needs a display)")
    p.add_argument("--min-score", type=float, default=0.4)
    a = p.parse_args(argv)
    s = run(a.video, a.out, a.preview, a.min_score)
    print(f"{s['found']}/{s['frames']} frames with a ball ({s['rate']:.0%}) -> {a.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
