package com.turfump.core.agents

import com.turfump.core.engine.Verdict

/** One-line reason for the review screen, built only from the engine's own evidence. */
object ReviewExplainer {
    fun explain(v: Verdict): String {
        val key = v.decisions
            .filter { it.type.name != "RUNS" }
            .sortedWith(compareByDescending<com.turfump.core.engine.Decision> { it.given }.thenBy { it.confidence })
            .firstOrNull() ?: return if (v.totalRuns > 0) "${v.totalRuns} run(s), no decision needed." else "Nothing to review."
        val verdictWord = when {
            v.wicket != null -> "Out"
            key.type.name.startsWith("NO_BALL") && key.given -> "No-ball"
            key.type.name == "WIDE" && key.given -> "Wide"
            v.deadBall -> "Dead ball"
            else -> "Not out"
        }
        val reason = key.evidence.firstOrNull() ?: key.type.label
        val conf = (key.confidence * 100).toInt()
        return "$verdictWord: ${reason.removePrefix("not out: ")} (${key.type.label}, $conf% sure)"
    }
}
