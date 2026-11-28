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
