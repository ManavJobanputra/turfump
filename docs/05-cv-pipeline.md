# CV pipeline: track the ball in 3D, the people in 2D, and fuse by timestamp

Each camera phone runs light models on-device and sends events, not video, to the hub: ball detections, body keypoints and stump state, each stamped with a synced clock. The hub fuses them into one 3D picture of the delivery.

## Per camera (on-device, 30–60 fps)

1. **Ball detection.** A TrackNet-style heatmap network that takes several consecutive frames, because a small blurry ball is easier to find from its motion than from one frame. TrackNet was built for tennis balls and shuttlecocks from phone or broadcast video, and later versions (V2–V5) improved speed and occlusion handling. Fine-tune on our own turf footage: yellow, pink and taped balls, green turf, floodlights. Keep a cheap fallback (background subtraction + colour mask) for weak phones.
2. **People.** A pose model (YOLO-pose or MediaPipe-class) gives batter waist and head height, feet vs crease, the bowler's arm angle at release, and fielders' hands for catches.
3. **Static scene.** Stumps, creases, wide lines, underarm line, net walls and roof are marked once during calibration, so each frame only checks for changes (bails off, stumps moved).
4. **Audio.** Every phone records audio on the same clock. A sharp transient near the bat, matched with a change in ball direction, is evidence of bat contact or an edge.

On-device speed is not the bottleneck on modern phones: a quantised YOLO11 detector runs in about 1–2 ms per frame on recent Snapdragon NPUs through LiteRT (Qualcomm on Hugging Face). Budget phones will be 5–20× slower, so the app benchmarks each phone at setup and gives it a role it can handle.

## On the hub (fusion)

1. **Triangulation.** With each camera's position known from calibration, 2D ball points from two or more phones at the same timestamp give a 3D point. One phone alone gives only a guess.
2. **Physics fit.** Fit the 3D points to flight segments (gravity + drag) split at bounces and impacts. A bounce is a sudden flip in vertical velocity at floor height; a net hit is a flip at a wall plane; a bat hit is a jump in direction near the bat with an audio spike.
3. **Delivery state machine.**

```
Idle → run-up → release → in flight → bounce(s) → reaches batter
     → contact or no contact → ball in play → dead ball
```

Every rule check hangs off one of these transitions.
