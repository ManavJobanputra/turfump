package com.turfump.server

import com.turfump.core.agents.Language
import com.turfump.core.engine.Verdict
import com.turfump.core.rules.RuleConfig
import kotlinx.serialization.Serializable

@Serializable
data class RulebookRequest(val text: String, val preset: String = "mumbai_box")

@Serializable
data class RulebookResponse(
    val config: RuleConfig,
    val card: List<String>,
    /** "claude" or "offline". */
    val source: String,
    val unrecognised: List<String> = emptyList(),
)

@Serializable
data class CommentaryRequest(val verdict: Verdict, val ballNo: Int, val language: Language = Language.ENGLISH, val batter: String? = null)

@Serializable
data class ExplainRequest(val verdict: Verdict)

@Serializable
data class TextResponse(val text: String, val source: String)
