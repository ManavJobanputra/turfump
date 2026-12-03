# Laptop tools

Roadmap phase 1 runs on a laptop with recorded footage, before any phone UI matters.

```bash
python3 -m venv .venv && . .venv/bin/activate
pip install -r tools/requirements.txt
```

| Script | What it does |
|---|---|
| `track_offline.py VIDEO --out det.csv [--preview]` | Finds the ball in every frame with the same colour + motion detector the app uses as a fallback, and prints the hit rate. Compare day vs night and ball colours. |
| `sync_check.py VIDEO...` | Finds a clap in each phone's recording and prints offsets. Use `--flash` for a light flash. Needs `ffmpeg`. |

Run the tests with `python -m pytest tools/tests`.

## Models for the app

The app looks for two optional files in `app/src/main/assets/`:

- `tracknet.tflite`: a TrackNet-style heatmap model (NHWC float input of 3 RGB frames, single-channel heatmap output). Fine-tune on your own turf footage, labelled with CVAT or Label Studio, then convert to TFLite.
- `movenet.tflite`: a MoveNet single-pose model (uint8 input, `[1,1,17,3]` output) for batter heights and the bowler's arm.

Without them the app falls back to the colour + motion detector and skips pose-based calls (height no-balls, underarm action), which then show as manual.
