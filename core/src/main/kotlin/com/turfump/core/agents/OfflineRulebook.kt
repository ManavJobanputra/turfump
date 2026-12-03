package com.turfump.core.agents

import com.turfump.core.rules.Bowling
import com.turfump.core.rules.HeightRef
import com.turfump.core.rules.Mode
import com.turfump.core.rules.NetCatch
import com.turfump.core.rules.Panel
import com.turfump.core.rules.Presets
import com.turfump.core.rules.RoofOutcome
import com.turfump.core.rules.RuleConfig
import com.turfump.core.rules.UnderarmLine
import com.turfump.core.rules.Zone
import com.turfump.core.rules.ZoneResult

/**
 * Keyword parser for house rules typed or spoken in English or Hinglish, used when there is
 * no internet. It only edits a preset; anything it doesn't recognise is listed so captains can
 * fix it on the rule card. The cloud rulebook agent handles free-form text better.
 */
object OfflineRulebook {
    data class Result(val config: RuleConfig, val applied: List<String>, val unrecognised: List<String>)

    private fun Regex.groups(s: String) = this.find(s)?.groupValues

    fun parse(text: String, base: RuleConfig = Presets.MUMBAI_BOX): Result {
        var c = base
        val applied = mutableListOf<String>()
        val unknown = mutableListOf<String>()
        val clauses = text.lowercase().split(Regex("[,;.\\n]|\\band\\b|\\baur\\b")).map { it.trim() }.filter { it.isNotEmpty() }
        for (cl in clauses) {
            var hit = false
            fun on(cond: Boolean, f: () -> Unit) {
                if (cond) { hit = true; f() }
            }
            fun onMatch(re: String, f: (List<String>) -> Unit) {
                Regex(re).groups(cl)?.let { g -> hit = true; f(g) }
            }
            fun has(re: String) = Regex(re).containsMatchIn(cl)

            onMatch("(\\d+)\\s*(over|overs|ovr)") { c = c.copy(overs = it[1].toInt()) }
            onMatch("(\\d+)\\s*(player|players|khiladi|aadmi|log|a side)") { c = c.copy(players = it[1].toInt()) }
            on(has("one tip one hand|1 tip 1 hand|ek tip ek haath|one-tip")) {
                val off = has("\\bno\\b|nahi|nahin|not allowed|band") && !cl.contains("not out")
                c = c.copy(catches = c.catches.copy(oneTipOneHand = !off))
            }
            on(has("net|jaali") && has("catch|kaich")) {
                val out = !has("not out|no out|out nahi|nahi out|not-out") && has("\\bout\\b")
                c = c.copy(catches = c.catches.copy(offSideNet = if (out) NetCatch.OUT else NetCatch.NOT_OUT))
            }
            on(has("roof|chhat|chat\\b|upar")) {
                val dead = has("dead|no run|out nahi|kuch nahi")
                c = c.copy(catches = c.catches.copy(offRoof = if (dead) RoofOutcome.DEAD_BALL else RoofOutcome.PLAY_ON))
                if (c.mode == Mode.BOX) {
                    c = c.copy(zones = c.zones.filter { it.panel != Panel.ROOF } + if (dead) listOf(Zone(Panel.ROOF, result = ZoneResult.DEAD_BALL)) else emptyList())
                }
            }
            on(has("underarm|under arm|neeche se") && has("compulsory|only|zaroori|\\bhi\\b|must")) { c = c.copy(bowling = Bowling.UNDERARM_COMPULSORY) }
            on(has("overarm allowed|overarm chalega|any bowling")) { c = c.copy(bowling = Bowling.ANY) }
            on(cl.contains("line") && has("bounce|tappa|tip") && has("after|ke baad|aage")) {
                c = c.copy(noBall = c.noBall.copy(underarmLine = UnderarmLine.MUST_BOUNCE_AFTER))
            }
            onMatch("(\\d+)\\s*(bounce|tappa|tip)s?\\s*(max|tak|allowed)") { c = c.copy(noBall = c.noBall.copy(maxBounces = it[1].toInt())) }
            on(has("waist|kamar")) { c = c.copy(noBall = c.noBall.copy(fullTossAbove = HeightRef.WAIST)) }
            on(has("shoulder|kandha")) { c = c.copy(noBall = c.noBall.copy(fullTossAbove = HeightRef.SHOULDER)) }
            on(cl.contains("free hit")) { c = c.copy(noBall = c.noBall.copy(freeHit = !has("no free hit|free hit nahi"))) }
            onMatch("(back|piche|peeche|seedha|straight)\\s*(net|wall|jaali)?[^\\d]*(\\d)") { m ->
                if (c.mode == Mode.BOX) c = c.copy(zones = c.zones.filter { it.panel != Panel.BACK_NET } + Zone(Panel.BACK_NET, runs = m[3].toInt()))
            }
            onMatch("side\\s*(net|wall|jaali)?[^\\d]*(\\d)") { m ->
                if (c.mode == Mode.BOX) c = c.copy(zones = c.zones.filter { it.panel != Panel.SIDE_NET } + Zone(Panel.SIDE_NET, runs = m[2].toInt()))
            }
            onMatch("(\\d)\\s*review") { c = c.copy(reviewsPerInnings = it[1].toInt()) }
            on(has("last man (stands|batting)|akela khelega")) { c = c.copy(lastManStands = true) }
            on(has("\\blbw\\b")) { c = c.copy(lbw = !has("no lbw|lbw nahi|without lbw") && c.mode == Mode.OPEN) }
            if (hit) applied += cl else unknown += cl
        }
        return Result(c, applied, unknown)
    }
}
