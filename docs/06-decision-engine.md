# Decision engine: rules as code, house rules as config, every call with a confidence

The engine is plain deterministic code (Kotlin on the hub), unit-tested on recorded deliveries. It reads the tracked delivery and the match's rule config, and returns a **call**, a **confidence** and the **evidence** behind it.

## Rule config

Captains set this before the match. See [`config/example-rules.json`](../config/example-rules.json).

## How each call is decided

| Call | Evidence the engine uses | Needs |
|---|---|---|
| Wide | 3D ball path where it crosses the batting crease vs wide lines and the batter's position at that moment | Behind-striker cam + one side cam |
| No-ball, height | Ball height at the crease (no bounce) vs waist keypoint of the batter standing upright | Side-on striker cam |
| No-ball, action | Bowler's wrist above shoulder at release = not underarm | Non-striker side cam or DRS cam |
| No-ball, underarm line | First bounce point vs the calibrated line; bounce count | Any two cams seeing the floor |
| Bowled | Ball path meets the stump volume, then bails or stumps move | Behind-striker + side-on cam |
| Caught | Bat contact, then no contact with floor, net or roof before a fielder's hand closes on it | Wide corner cam + one more |
| One-tip-one-hand | Exactly one floor bounce after bat contact, then a catch where only one hand is near the ball and the ball is not juggled | Wide corner cam + one more |
| Run out / stumped | Frame when the stumps are broken vs frame when bat or foot is grounded behind the crease, on synced clocks | Side-on cam at that end |
| Runs and extras | Net panel or zone hit, boundaries, wides and no-balls feed the scorer automatically | All cams |

## Confidence and fallbacks

- Each call gets a confidence from track quality, the number of cameras that saw the key moment, and the margin (for example, the ball was 3 cm or 30 cm outside the wide line).
- **High confidence** → the call is shown and scored at once. **Low confidence** → "Check pending" on the scoreboard and an automatic review on the DRS phone.
- If a camera drops out, the engine switches off the calls that need it and says so on screen (for example "Run-outs at bowler's end: manual"), rather than guessing.
- **Start in assist mode:** the app proposes, a human taps confirm. Move to auto mode per call type only after it beats a human umpire on recorded test matches.
