# Risks and honest limits

The biggest risk is not the AI; it is the real turf: nets in front of lenses, floodlight flicker, crowded boxes and phones getting hit by the ball.

| Risk | Why it matters | What to do |
|---|---|---|
| Occlusion in a small box | 14–16 players in a tiny space block the ball and stumps | More angles, physics-based gap filling, and "check pending" instead of guessing |
| Net mesh in front of the lens | Mesh lines confuse detectors and blur focus | Mount phones inside the net or lens through a mesh hole; lock focus; train with mesh in frame |
| Floodlight flicker | Indian mains is 50 Hz, so lights flicker at 100 Hz and cause banding | Set Camera2 anti-banding to 50 Hz; fixed exposure; test at night first, since many games are at night |
| Phone gets hit | A tennis ball at close range can crack a phone | Rugged cases, mounts behind or high on the net, keep the DRS phone out of the hitting arc |
| Mixed, cheap phones | Different cameras, lenses and speeds per match | Per-phone benchmark and role assignment; reduced modes; recommend a minimum spec |
| Heat and battery | 60 fps capture + inference for an hour heats phones | Power banks, lower resolution, throttle-aware scheduling, health agent |
| Clock sync | A 66 ms sync error visibly breaks multi-camera work (Google Research) | Software sync has reached under 250–300 µs on Android (Google, Skoltech); build on that, re-sync during breaks |
| Wrong OUT calls | One bad call in a close game and the group stops using the app | Assist mode first, confidence gating, reviews, human override |
| Patent | Cricketronics holds a US patent on AI umpire bots (USPTO) | Its claims centre on paired telescopic bots, unlike phones, but get a patent search in India too before launch (not legal advice) |
| Privacy | We record people, sometimes minors, at a private venue | Clear consent at match start, local-first storage, delete-after options; check India's DPDP Act obligations with a lawyer |
| APK sideloading | Users are wary of installing unknown APKs; updates are manual | APK for the closed beta, then Play Store for scale |

## Not promised in v1

Perfect catch decisions in a crowded box, LBW, and calls from a single phone.
