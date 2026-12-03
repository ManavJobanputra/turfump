package com.turfump.server

import com.turfump.core.agents.Commentary
import com.turfump.core.agents.OfflineRulebook
import com.turfump.core.agents.ReviewExplainer
import com.turfump.core.agents.RuleCard
import com.turfump.core.rules.Presets
import com.turfump.core.rules.RuleJson
import com.turfump.core.rules.RuleValidator

/** Something that can turn a prompt into text, so tests can stand in for Claude. */
fun interface TextModel {
    /** Returns the model's text, or null on refusal, error or no network. */
    fun complete(system: String, user: String, jsonSchema: String?, effort: String): String?
}

/**
 * The cloud agents. Each one has an offline fallback from core, and none can change a call:
 * the rulebook agent only produces a config that both captains approve, and the commentary and
 * review agents only rephrase the engine's own verdict and evidence.
 */
class Agents(private val model: TextModel?) {
    fun rulebook(req: RulebookRequest): RulebookResponse {
        val base = Presets.ALL[req.preset] ?: Presets.MUMBAI_BOX
        val offline = OfflineRulebook.parse(req.text, base)
        val fromClaude = model?.complete(
            system = Prompts.RULEBOOK_SYSTEM,
            user = "Starting preset:\n${RuleJson.encode(base)}\n\nHouse rules from the captains:\n${req.text}",
            jsonSchema = Prompts.RULE_SCHEMA,
            effort = "medium",
        )?.let { runCatching { RuleJson.decode(it) }.getOrNull() }
            ?.takeIf { RuleValidator.validate(it).isEmpty() }
        return if (fromClaude != null) {
            RulebookResponse(fromClaude, RuleCard.lines(fromClaude), "claude")
        } else {
            RulebookResponse(offline.config, RuleCard.lines(offline.config), "offline", offline.unrecognised)
        }
    }

    fun commentary(req: CommentaryRequest): TextResponse {
        val template = Commentary.line(req.verdict, req.ballNo, req.language)
        val facts = Prompts.facts(req.verdict)
        val text = model?.complete(
            system = Prompts.COMMENTARY_SYSTEM,
            user = "Language: ${req.language.name.lowercase()}\nBatter: ${req.batter ?: "the batter"}\nFacts:\n$facts\nExample line: $template",
            jsonSchema = null,
            effort = "low",
        )?.trim()?.takeIf { it.isNotEmpty() && it.length <= 200 && Prompts.consistent(it, req.verdict) }
        return if (text != null) TextResponse(text, "claude") else TextResponse(template, "offline")
    }

    fun explain(req: ExplainRequest): TextResponse {
        val offline = ReviewExplainer.explain(req.verdict)
        val text = model?.complete(
            system = Prompts.EXPLAIN_SYSTEM,
            user = "Engine verdict and evidence:\n${Prompts.facts(req.verdict)}\nDraft: $offline",
            jsonSchema = null,
            effort = "low",
        )?.trim()?.takeIf { it.isNotEmpty() && it.length <= 160 && it.startsWith(offline.substringBefore(':')) }
        return if (text != null) TextResponse(text, "claude") else TextResponse(offline, "offline")
    }
}
