# System architecture: one hub phone, everything local, cloud only for extras

The match must work with zero internet, because turf Wi-Fi is unreliable. All phones join one local network; the strongest phone becomes the hub and makes every call.

- **Clock sync is the foundation.** Multi-camera 3D only works if every frame's timestamp is on one clock. Google Research's open-source libsoftwaresync reached under 250 µs across Android phones over Wi-Fi, and Skoltech's RecSync app reported under 300 µs, tested on 47 devices. Build on these instead of inventing our own.
- **Send events, not video.** A ball detection is a few bytes; 4 live 1080p streams would choke a phone hotspot. Video stays in each phone's ring buffer and is pulled only for reviews and highlights.
- **Tech stack:**
  - Kotlin + CameraX/Camera2 for capture
  - LiteRT (TensorFlow Lite) with NPU/GPU delegates for models
  - A small Kotlin or C++ core for fusion and rules
  - Jetpack Compose for UI
  - Local sockets (or WebRTC data channels) between phones
  - A backend such as Firebase or Supabase for accounts, sharing and the cloud agents
- **Calibration math:** each camera's position comes from known points (stump bases, crease ends) using a standard PnP solve (OpenCV's `solvePnP`); lens data comes from the phone's camera metadata or a one-time checkerboard.
