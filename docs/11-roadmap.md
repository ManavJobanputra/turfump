# Build roadmap: prove ball tracking before writing app screens

The riskiest question is "can phones track a taped tennis ball in a netted box at night?", so answer it first with recorded footage and a laptop, before building any Android UI. Week counts are rough estimates for a small student team; the gates matter more than the dates.

## Phases

1. **Ball tracking proof** — 2 phones, recorded matches, laptop only.
2. **Scoring assist** — app proposes runs and extras, a human confirms.
3. **Full 4-camera umpiring** — wides, no-balls, bowled, catches, run-outs.
4. **DRS and the agent layer** — high-speed reviews, rulebook, commentary, highlights.

## What to do first

- [ ] Get 3–4 phones and clamp mounts; book one turf slot just for recording
- [ ] Install RecSync on every phone, record 3 matches, and check sync with a clap or flash test
- [ ] Run a pre-trained TrackNet on the footage on a laptop; measure how often it finds the ball, day vs night
- [ ] Write the rule-config schema and 3 presets: Mumbai box, underarm, open turf
- [ ] Sketch the setup flow and scoreboard on paper and test them with our own group
