package com.turfump.core.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.File

class RuleConfigTest {
    private fun repoFile(path: String): File = File("../$path")

    @Test
    fun `example config from the plan parses and is valid`() {
        val c = RuleJson.decode(repoFile("config/example-rules.json").readText())
        assertEquals(Bowling.UNDERARM_COMPULSORY, c.bowling)
        assertEquals(UnderarmLine.MUST_BOUNCE_AFTER, c.noBall.underarmLine)
        assertEquals(4, c.zoneFor(Panel.BACK_NET)?.runs)
        assertEquals(ZoneResult.DEAD_BALL, c.zoneFor(Panel.ROOF)?.result)
        assertTrue(RuleValidator.validate(c).isEmpty())
    }

    @Test
    fun `preset json files match the presets in code`() {
        for ((name, preset) in Presets.ALL) {
            val fromFile = RuleJson.decode(repoFile("config/presets/$name.json").readText())
            assertEquals(preset, fromFile, name)
            assertTrue(RuleValidator.validate(preset).isEmpty(), name)
        }
    }

    @Test
    fun `round trip keeps every field`() {
        for (preset in Presets.ALL.values) assertEquals(preset, RuleJson.decode(RuleJson.encode(preset)))
    }

    @Test
    fun `unknown keys are rejected`() {
        assertThrows<Exception> { RuleJson.decode("""{"overz": 6}""") }
    }

    @Test
    fun `validator catches bad values`() {
        val bad = Presets.MUMBAI_BOX.copy(
            overs = 0,
            lbw = true,
            zones = listOf(Zone(Panel.BOUNDARY_FULL, runs = 6), Zone(Panel.ROOF), Zone(Panel.ROOF, runs = 9)),
        )
        val errors = RuleValidator.validate(bad)
        assertTrue(errors.any { "overs" in it })
        assertTrue(errors.any { "LBW" in it })
        assertTrue(errors.any { "box mode has no boundary_full" in it })
        assertTrue(errors.any { "listed twice" in it })
        assertTrue(errors.any { "exactly one of runs or result" in it })
        assertTrue(errors.any { "runs must be 0..6" in it })
    }
}
