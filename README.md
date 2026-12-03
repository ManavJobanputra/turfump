# TurfUmp

**AI Umpire for Turf & Underarm Cricket** (ideation plan, 29 Nov 2026)

## TL;DR

Build an Android app that turns 5–6 ordinary phones into an umpire, scorer and DRS for box/turf and underarm cricket: four phones watch the box from fixed angles, one high-speed phone behind the bowler handles reviews, and one phone (or a TV) shows the live score.

The core bet is that box cricket is the easiest cricket to automate: a small enclosed space, a slow underarm tennis ball, fixed camera spots and a short list of house rules.

## Three design rules

1. **Computer vision decides, the AI agents explain.** Every out/not-out call comes from a deterministic rules engine fed by tracking data. LLM agents handle setup, house-rule parsing, disputes, commentary and highlights, but never make a call on their own.
2. **Every call carries a confidence score.** Low confidence goes to a quick review (DRS phone replay + captains) instead of a confident wrong answer. A wrong "OUT" kills trust faster than a missing feature.
3. **House rules are configuration, not code.** Every turf plays slightly different rules (one-tip-one-hand, net catches, roof = dead ball), so the rulebook is a JSON config that captains set before the match, in plain Hinglish if they like.

## Build order

Prove ball tracking with 2 phones on recorded matches first, then scoring assist, then full 4-camera umpiring, then DRS and the agent layer.

## Plan

| # | Section |
|---|---|
| 1 | [What the AI has to judge](docs/01-game-rules.md) |
| 2 | [Competitive landscape](docs/02-competitive-landscape.md) |
| 3 | [Hardware: where the phones go](docs/03-hardware.md) |
| 4 | [System architecture](docs/04-architecture.md) |
| 5 | [CV pipeline](docs/05-cv-pipeline.md) |
| 6 | [Decision engine](docs/06-decision-engine.md) · [example rule config](config/example-rules.json) |
| 7 | [DRS phone](docs/07-drs.md) |
| 8 | [Agentic layer](docs/08-agents.md) |
| 9 | [Scoreboard and setup UX](docs/09-ux.md) |
| 10 | [Data and model training](docs/10-data-training.md) |
| 11 | [Build roadmap](docs/11-roadmap.md) |
| 12 | [Risks and honest limits](docs/12-risks.md) |
| 13 | [Business and go-to-market](docs/13-business.md) |
| – | [Sources](docs/sources.md) |

## Code layout

| Module | What's in it |
|---|---|
| [`core/`](core) | Plain Kotlin, no Android: rule configs and presets, camera calibration and triangulation, multi-phone track fusion, bounce/net/bat detection, the deterministic decision engine with confidence scores, the scorer, clock sync, the phone↔hub protocol, role assignment, the hub pipeline, offline agents and a ball simulator. |
| [`app/`](app) | Android app (Kotlin, Jetpack Compose, CameraX, LiteRT): QR join, roles, rule card, tap-to-calibrate, camera detection, audio spikes, hub server, UDP clock sync, DRS high-speed recorder, scoreboard with reviews and overrides, and a demo mode. |
| [`server/`](server) | Optional cloud agent server (Ktor + Claude Opus 5.5): rulebook, commentary and review explanations, each with an offline fallback. It can never change a call. |
| [`tools/`](tools) | Laptop scripts for roadmap phase 1: track the ball in recorded footage and check phone sync. |
| [`config/`](config) | Example house-rule config and the three presets as JSON. |

## Build and run

Needs JDK 17 and the Android SDK (platform 35).

```bash
./gradlew :core:test :server:test          # engine, tracking and agent tests
./gradlew :app:assembleDebug               # app/build/outputs/apk/debug/app-debug.apk
```

**Try it without a turf:** install the APK, tap **Try demo**, then use the demo buttons on the scoreboard. Four virtual phones send simulated detections through the real fusion, engine and scorer.

**A real match:** put all phones on one Wi-Fi or hotspot. One phone taps **Create match** and shows a QR; the others scan it. Assign roles, set the box measurements and rules, both captains approve, then each camera phone taps the stump bases and crease ends to calibrate.

**Cloud agents (optional):**

```bash
export ANTHROPIC_API_KEY=...               # without it the server uses the offline agents
TURFUMP_SERVER_TOKEN=change-me ./gradlew :server:run
./gradlew :app:assembleDebug -Pturfump.agentServerUrl=http://<laptop-ip>:8080
```

## Status

Everything above builds and its unit tests pass, including an end-to-end hub test with simulated phones. Not yet done: testing on real phones at a real turf, a trained TrackNet model (the app falls back to colour + motion detection), a pose model, and the clip-level replay overlay on the scoreboard. Start with the [roadmap](docs/11-roadmap.md): record real matches first.
