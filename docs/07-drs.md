# DRS phone: record at high speed, analyse only when someone reviews

The DRS phone sits behind the bowler, a little raised, and records 120 or 240 fps.

One Android limit shapes the design: in constrained high-speed mode (120 fps and up), frames go straight to the video encoder and cannot be read live by our code (Android CameraX group, Camera2 docs). Phone support also varies: one Samsung model that advertises 960 fps exposes only up to 240 fps to apps (Samsung forum).

## How the DRS phone works

1. Record high-speed video into a rolling buffer of short segments (for example the last 30 s), deleting older ones.
2. A captain taps **Review** on the scoreboard (or the engine auto-reviews a low-confidence call).
3. The DRS phone cuts the clip around the delivery, decodes it and runs the full tracker on it at high frame rate. This takes seconds, not milliseconds.
4. Its track is merged with the live 3D track from the other cameras, and the engine re-runs the call.
5. The scoreboard plays a slow-motion replay with the ball path drawn on it, the bounce point, the frame of bat contact (with the audio spike) and the final decision.

## Review limits

Give each team a fixed number of reviews per innings (a config value), the same way pro cricket does. That keeps games moving and makes reviews feel special.
