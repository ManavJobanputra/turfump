package com.turfump.server

import com.turfump.core.engine.Verdict

object Prompts {
    val RULEBOOK_SYSTEM = """
        You turn a group's house rules for box cricket or underarm turf cricket into a rule config.
        Captains write in English, Hindi or Hinglish, often in shorthand ("net se catch not out", "roof pe dead ball").
        Start from the preset you are given and change only what the captains' text covers; keep every other value as it is.
        The back net is the wall behind the bowler that the batter hits straight into; the front net is behind the keeper.
        LBW can only be on in open mode. Box mode has nets and a roof; open mode has a boundary rope instead.
        If a rule is ambiguous, pick the reading most Indian box-cricket venues use. Both captains approve the result
        on a summary card before the match, so it is fine to be decisive.
    """.trimIndent()

    val COMMENTARY_SYSTEM = """
        You are a ball-by-ball commentator for a friendly box cricket match, writing one short line (under 20 words)
        for the scoreboard and text-to-speech. Write in the language asked for; for Hinglish, mix Hindi in Latin script
        with English the way friends talk at a turf. Use only the facts given: never add runs, wickets or calls that
        aren't there, and never question the decision. Reply with the line alone.
    """.trimIndent()

    val EXPLAIN_SYSTEM = """
        You write the one-line reason shown on the review screen after the umpire engine has decided.
        Rephrase the draft so a player understands it at a glance, keeping the same verdict word at the start
        (Out, Not out, Wide, No-ball or Dead ball), the same reason and the same confidence. Do not add facts.
        Reply with the line alone, under 25 words.
    """.trimIndent()

    /** Facts for the prompt, straight from the verdict. */
    fun facts(v: Verdict): String = buildString {
        appendLine("banner: ${v.banner()}")
        appendLine("runs: ${v.totalRuns} (bat ${v.batRuns}, wides ${v.extras.wides}, no-balls ${v.extras.noBalls}, byes ${v.extras.byes})")
        v.wicket?.let { appendLine("wicket: ${it.kind.name.lowercase()}") }
        if (v.deadBall) appendLine("dead ball")
        for (d in v.decisions) {
            appendLine("- ${d.type.label}: ${if (d.given) "given" else "not given"}, ${(d.confidence * 100).toInt()}% sure; ${d.evidence.joinToString("; ")}")
        }
    }

    /** Cheap guard: the line must not mention a wicket that didn't happen, or a number of runs that didn't. */
    fun consistent(line: String, v: Verdict): Boolean {
        val l = line.lowercase()
        val saysOut = Regex("\\b(out|gone|gaya|bowled|caught|stumped)\\b").containsMatchIn(l) && !l.contains("not out")
        if (saysOut != (v.wicket != null)) return false
        val numbers = Regex("\\b\\d\\b").findAll(l).map { it.value.toInt() }.toList()
        return numbers.all { it == v.totalRuns || it == v.batRuns }
    }

    private const val NULLABLE_INT = """{"type": ["integer", "null"]}"""

    /** JSON schema for RuleConfig, matching core's serial names. */
    val RULE_SCHEMA = """
    {
      "type": "object",
      "additionalProperties": false,
      "required": ["mode", "bowling", "overs", "players", "wide", "no_ball", "catches", "zones", "lbw", "reviews_per_innings", "last_man_stands"],
      "properties": {
        "mode": {"type": "string", "enum": ["box", "open"]},
        "bowling": {"type": "string", "enum": ["any", "underarm_compulsory"]},
        "overs": {"type": "integer"},
        "players": {"type": "integer"},
        "wide": {
          "type": "object", "additionalProperties": false,
          "required": ["lines", "distance_m", "above_head", "runs", "rebowl"],
          "properties": {
            "lines": {"type": "string", "enum": ["painted", "distance"]},
            "distance_m": {"type": ["number", "null"]},
            "above_head": {"type": "boolean"},
            "runs": {"type": "integer"},
            "rebowl": {"type": "boolean"}
          }
        },
        "no_ball": {
          "type": "object", "additionalProperties": false,
          "required": ["full_toss_above", "underarm_line", "max_bounces", "runs", "rebowl", "free_hit"],
          "properties": {
            "full_toss_above": {"type": "string", "enum": ["waist", "shoulder", "head"]},
            "underarm_line": {"type": "string", "enum": ["none", "must_bounce_after", "must_reach"]},
            "max_bounces": $NULLABLE_INT,
            "runs": {"type": "integer"},
            "rebowl": {"type": "boolean"},
            "free_hit": {"type": "boolean"}
          }
        },
        "catches": {
          "type": "object", "additionalProperties": false,
          "required": ["one_tip_one_hand", "off_side_net", "off_roof"],
          "properties": {
            "one_tip_one_hand": {"type": "boolean"},
            "off_side_net": {"type": "string", "enum": ["out", "not_out"]},
            "off_roof": {"type": "string", "enum": ["dead_ball", "play_on"]}
          }
        },
        "zones": {
          "type": "array",
          "items": {
            "type": "object", "additionalProperties": false,
            "required": ["panel", "runs", "result"],
            "properties": {
              "panel": {"type": "string", "enum": ["back_net", "front_net", "side_net", "roof", "boundary_ground", "boundary_full"]},
              "runs": $NULLABLE_INT,
              "result": {"type": ["string", "null"], "enum": ["dead_ball", "out", null]}
            }
          }
        },
        "lbw": {"type": "boolean"},
        "reviews_per_innings": {"type": "integer"},
        "last_man_stands": {"type": "boolean"}
      }
    }
    """.trimIndent()
}
