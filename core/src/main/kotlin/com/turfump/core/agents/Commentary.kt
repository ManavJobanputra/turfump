package com.turfump.core.agents

import com.turfump.core.engine.Verdict
import com.turfump.core.engine.WicketKind

enum class Language { ENGLISH, HINGLISH, HINDI, MARATHI }

/**
 * Template commentary used offline (and as the prompt seed online). Picks a line by a stable
 * hash of the ball number so reruns read the same.
 */
object Commentary {
    private val en = mapOf(
        "dot" to listOf("Defended. No run.", "Beaten! Dot ball.", "Straight to the fielder, nothing doing."),
        "single" to listOf("Pushed into the gap for {r}.", "Quick running, {r} taken."),
        "four" to listOf("Crashes into the back net! {r} runs.", "Right off the middle, {r}!"),
        "six" to listOf("That's huge! {r}!", "Out of here, {r} runs!"),
        "wide" to listOf("Too wide, umpire's arms out. Wide."),
        "noball" to listOf("No-ball called!", "Overstepped the rules there, no-ball."),
        "out" to listOf("Gone! {how}.", "That's out, {how}!"),
        "dead" to listOf("Off the roof, dead ball."),
        "review" to listOf("Close one. Going upstairs to the DRS phone."),
    )
    private val hi = mapOf(
        "dot" to listOf("Dot ball, koi run nahi.", "Beat ho gaya! Dot."),
        "single" to listOf("Gap mein dala, {r} run.", "Tez daud, {r} run mil gaye."),
        "four" to listOf("Seedha back net pe! {r} run.", "Kya shot hai, {r}!"),
        "six" to listOf("Bahut bada! {r}!", "Udaa diya, {r} run!"),
        "wide" to listOf("Bahut bahar, wide!"),
        "noball" to listOf("No-ball!", "Yeh no-ball hai bhai."),
        "out" to listOf("Out! {how}.", "Gaya! {how}!"),
        "dead" to listOf("Chhat se laga, dead ball."),
        "review" to listOf("Close hai. DRS dekhte hain."),
    )

    private fun how(k: WicketKind, hinglish: Boolean) = when (k) {
        WicketKind.BOWLED -> if (hinglish) "bowled, stumps ud gaye" else "bowled him"
        WicketKind.CAUGHT -> if (hinglish) "catch pakad liya" else "caught"
        WicketKind.ONE_TIP_ONE_HAND -> if (hinglish) "one tip one hand, ek haath se" else "one tip, one hand"
        WicketKind.RUN_OUT -> if (hinglish) "run out" else "run out"
        WicketKind.STUMPED -> if (hinglish) "stumped" else "stumped"
        WicketKind.LBW -> "LBW"
        WicketKind.ZONE_OUT -> if (hinglish) "out zone mein gaya" else "into the out zone"
    }

    fun line(v: Verdict, ballNo: Int, lang: Language = Language.ENGLISH): String {
        val hinglish = lang != Language.ENGLISH
        val table = if (hinglish) hi else en
        val key = when {
            v.needsReview -> "review"
            v.deadBall -> "dead"
            v.wicket != null -> "out"
            v.extras.wides > 0 -> "wide"
            v.extras.noBalls > 0 -> "noball"
            v.batRuns >= 6 -> "six"
            v.batRuns >= 4 -> "four"
            v.totalRuns > 0 -> "single"
            else -> "dot"
        }
        val options = table.getValue(key)
        return options[Math.floorMod(ballNo * 31 + key.hashCode(), options.size)]
            .replace("{r}", v.totalRuns.toString())
            .replace("{how}", v.wicket?.let { how(it.kind, hinglish) } ?: "")
    }
}
