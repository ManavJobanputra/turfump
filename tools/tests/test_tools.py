import os
import sys

import cv2
import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
import sync_check  # noqa: E402
import track_offline  # noqa: E402


def make_video(path, frames=40, size=(320, 180), fps=60):
    w = cv2.VideoWriter(path, cv2.VideoWriter_fourcc(*"MJPG"), fps, size)
    truth = []
    for i in range(frames):
        img = np.full((size[1], size[0], 3), (40, 120, 40), np.uint8)  # green turf (BGR)
        x, y = 20 + i * 6, 60 + int(30 * np.sin(i / 6))
        cv2.circle(img, (x, y), 5, (40, 240, 220), -1)  # yellow-green ball (BGR)
        truth.append((x, y))
        w.write(img)
    w.release()
    return truth


def test_tracker_finds_moving_ball(tmp_path):
    video = str(tmp_path / "ball.avi")
    truth = make_video(video)
    out = str(tmp_path / "det.csv")
    stats = track_offline.run(video, out)
    assert stats["frames"] == 40
    assert stats["rate"] > 0.9
    rows = [l.split(",") for l in open(out).read().splitlines()[1:]]
    errs = [abs(float(r[2]) - truth[int(r[0])][0]) for r in rows if r[2]]
    assert max(errs) < 4


def test_onset_time_finds_clap():
    rate = 48_000
    rng = np.random.default_rng(0)
    a = (rng.random(rate) - 0.5).astype(np.float32) * 0.01
    a[30_000:30_200] = 0.9
    assert abs(sync_check.onset_time(a, rate) - 30_000 / rate) < 0.001
