# Agentic layer: agents run the match around the umpire, never instead of it

"Agentic" here means LLM agents that call the app's own tools (camera control, rule config, clip cutter, scorer, share) to do the jobs a human organiser does today. They work through typed tool calls with validated outputs, and **they cannot change a decision**; they can only explain it or send it to review.

| Agent | Job | Tools it calls | Runs where |
|---|---|---|---|
| Setup agent | Walks the group through placing phones: "Phone 3, tilt down, the far crease is cut off" | Live preview checks, calibration solver, phone benchmark | On-device rules + short LLM prompts |
| Rulebook agent | Turns "one tip one hand out, net se catch not out, roof pe dead ball, 5 over" (text or voice, Hinglish) into the JSON config; shows a summary card both captains approve | Rule schema validator, presets per venue | Cloud LLM, offline preset fallback |
| Health agent | Watches battery, heat, dropped frames, clock drift; reassigns roles when a phone dies | Device stats, role manager | Hub, plain code |
| Review agent | Builds the DRS package: clips, track, bounce point, audio spike, the rule that applied, and a one-line reason ("Not out: ball touched the side net before the catch") | Clip cutter, engine replay, overlay renderer | Hub + LLM for the sentence |
| Commentary agent | Ball-by-ball text and voice in English, Hindi, Hinglish or Marathi from the event stream | Event log, TTS | Cloud when online, templates offline |
| Highlights agent | Cuts sixes, wickets and close calls into vertical reels with score overlays for WhatsApp and Instagram | Clip cutter, overlay, share sheet | Cloud or overnight on hub |
| Stats agent | Post-match insights: "You got out 3 times to one-tip catches at mid-off" | Match history store | Cloud |

## Why keep calls deterministic

An LLM can be argued with, can be fooled by a clever prompt, and gives different answers on reruns. A rules engine gives the same answer every time and can be tested, which is what makes the players trust it.

Agents make the app feel smart; the engine makes it fair.
