# What the AI has to judge: how Indian box and underarm cricket actually work

There is no single rulebook. Box cricket started in Mumbai in the early 1980s and every venue and organiser adds its own twists, so the app must ship with presets and let captains edit them (Turftown).

## The playing space

- Box cricket = an enclosed arena with rebound nets, even when the floor is turf. "Turf cricket" can also mean an open mini-ground with no nets (Playo). The app needs both a **Box mode** (nets, roof) and an **Open turf mode** (boundary rope).
- Sizes vary a lot: Playo quotes 40×25 ft indoor up to 50×30 ft outdoor (Playo); a turf builder lists 60–100 ft long, 30–60 ft wide, with 20–25 ft net height (Aajjo listing). The pitch is often shortened from the 22-yard standard (Turftown). So calibration must measure each box, never assume one size.
- Teams are usually 6–8 players (Playo), with short innings such as 5 or 6 overs.
- The ball is a tennis ball (often taped). Underarm bowling is common and sometimes compulsory, for example when women play in mixed teams (Decathlon).

## Calls the app must make

Each one becomes a configurable rule.

| Call | Typical turf / underarm variant | Hardest part for the camera |
|---|---|---|
| Wide | Ball outside painted wide lines or a set distance from the batter; above head height | Batter's stance changes; needs the batter's position at the moment the ball passes |
| No-ball (height) | Full toss above waist | Waist height from pose, at the crease |
| No-ball (action) | Overarm or side-arm release when underarm is compulsory | Arm angle at release from pose |
| No-ball (underarm line) | Ball must not bounce before / must bounce after an "underarm line", or stops before reaching it (example rulebook) | Exact bounce point on the floor |
| Bowled | Stumps hit, bails/stumps disturbed | Ball vs stump contact under occlusion by the batter and keeper |
| Caught | Normal catch; catches off the net often decided before the match, "not out" is more common (turf rules example) | Did the ball touch net, roof or ground first? |
| One-tip-one-hand | One bounce then a clean one-handed catch is out; no juggling, no second hand (Playo, Sportskeeda) | Counting bounces and counting hands on the ball |
| Roof hit | Usually a dead ball, no runs, no dismissal (Playspots) | Detect contact with the roof net |
| Net / zone runs | Runs depend on which net panel the ball hits; some venues paint scoring zones (Turftown) | Map each impact point to a zone |
| Run out / stumped | Usual laws | Bat or foot grounded vs stumps broken, frame by frame |
| LBW | Usually not played in box cricket (Playo) | Only needed in Open turf mode |

## Why underarm helps

Underarm deliveries are slow, which helps tracking a lot. At an assumed 60 km/h (16.7 m/s) the ball moves about 28 cm between frames at 60 fps, and a 6.5 cm tennis ball across a 15 m wide 1080p view is about 8–9 pixels wide. That is small but trackable, as tennis and badminton ball trackers show (see [CV pipeline](05-cv-pipeline.md)).
