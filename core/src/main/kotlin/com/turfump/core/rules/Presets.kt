package com.turfump.core.rules

/** Starting points captains edit before the toss. Mirrors the JSON files in config/presets. */
object Presets {
    val MUMBAI_BOX = RuleConfig(
        mode = Mode.BOX,
        bowling = Bowling.ANY,
        overs = 6,
        players = 8,
        wide = WideRule(lines = "painted", aboveHead = true, runs = 1, rebowl = true),
        noBall = NoBallRule(fullTossAbove = HeightRef.WAIST, runs = 1, rebowl = true),
        catches = CatchRule(oneTipOneHand = true, offSideNet = NetCatch.NOT_OUT, offRoof = RoofOutcome.DEAD_BALL),
        zones = listOf(
            Zone(Panel.BACK_NET, runs = 4),
            Zone(Panel.SIDE_NET, runs = 2),
            Zone(Panel.ROOF, result = ZoneResult.DEAD_BALL),
        ),
    )

    val UNDERARM = RuleConfig(
        mode = Mode.BOX,
        bowling = Bowling.UNDERARM_COMPULSORY,
        overs = 6,
        players = 7,
        wide = WideRule(lines = "painted", aboveHead = true, runs = 1, rebowl = true),
        noBall = NoBallRule(fullTossAbove = HeightRef.WAIST, underarmLine = UnderarmLine.MUST_BOUNCE_AFTER, maxBounces = 2),
        catches = CatchRule(oneTipOneHand = true, offSideNet = NetCatch.NOT_OUT, offRoof = RoofOutcome.DEAD_BALL),
        zones = listOf(
            Zone(Panel.BACK_NET, runs = 4),
            Zone(Panel.ROOF, result = ZoneResult.DEAD_BALL),
        ),
    )

    val OPEN_TURF = RuleConfig(
        mode = Mode.OPEN,
        bowling = Bowling.ANY,
        overs = 6,
        players = 7,
        wide = WideRule(lines = "painted", aboveHead = true, runs = 1, rebowl = true),
        noBall = NoBallRule(fullTossAbove = HeightRef.WAIST, runs = 1, rebowl = true, freeHit = true),
        catches = CatchRule(oneTipOneHand = false, offSideNet = NetCatch.NOT_OUT, offRoof = RoofOutcome.PLAY_ON),
        zones = listOf(
            Zone(Panel.BOUNDARY_GROUND, runs = 4),
            Zone(Panel.BOUNDARY_FULL, runs = 6),
        ),
    )

    val ALL: Map<String, RuleConfig> = linkedMapOf(
        "mumbai_box" to MUMBAI_BOX,
        "underarm" to UNDERARM,
        "open_turf" to OPEN_TURF,
    )
}
