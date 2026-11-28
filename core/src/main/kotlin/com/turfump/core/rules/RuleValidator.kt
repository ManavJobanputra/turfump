package com.turfump.core.rules

/** Checks a config for values the engine cannot act on. Empty list = valid. */
object RuleValidator {
    private val boxPanels = setOf(Panel.BACK_NET, Panel.FRONT_NET, Panel.SIDE_NET, Panel.ROOF)
    private val openPanels = setOf(Panel.BOUNDARY_GROUND, Panel.BOUNDARY_FULL)

    fun validate(c: RuleConfig): List<String> = buildList {
        if (c.overs !in 1..50) add("overs must be 1..50, got ${c.overs}")
        if (c.players !in 2..11) add("players must be 2..11, got ${c.players}")
        if (c.reviewsPerInnings !in 0..5) add("reviews_per_innings must be 0..5")
        if (c.wide.runs !in 0..6) add("wide.runs must be 0..6")
        if (c.noBall.runs !in 0..6) add("no_ball.runs must be 0..6")
        when (c.wide.lines) {
            "painted" -> Unit
            "distance" -> if ((c.wide.distanceM ?: 0.0) <= 0.0) add("wide.distance_m must be > 0 when lines = distance")
            else -> add("wide.lines must be painted or distance")
        }
        c.noBall.maxBounces?.let { if (it < 0) add("no_ball.max_bounces must be >= 0") }

        val seen = mutableSetOf<Panel>()
        for (z in c.zones) {
            if (!seen.add(z.panel)) add("zone ${z.panel.name.lowercase()} listed twice")
            if ((z.runs == null) == (z.result == null)) add("zone ${z.panel.name.lowercase()} needs exactly one of runs or result")
            z.runs?.let { if (it !in 0..6) add("zone ${z.panel.name.lowercase()} runs must be 0..6") }
            if (c.mode == Mode.OPEN && z.panel in boxPanels) add("open mode has no ${z.panel.name.lowercase()}")
            if (c.mode == Mode.BOX && z.panel in openPanels) add("box mode has no ${z.panel.name.lowercase()}")
        }
        if (c.lbw && c.mode != Mode.OPEN) add("LBW is only supported in open turf mode")
    }

    fun requireValid(c: RuleConfig): RuleConfig {
        val errors = validate(c)
        require(errors.isEmpty()) { errors.joinToString("; ") }
        return c
    }
}
