package com.turfump.app.agents

import com.turfump.core.agents.Commentary
import com.turfump.core.agents.Language
import com.turfump.core.agents.OfflineRulebook
import com.turfump.core.agents.ReviewExplainer
import com.turfump.core.agents.RuleCard
import com.turfump.core.engine.Verdict
import com.turfump.core.rules.Presets
import com.turfump.core.rules.RuleConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * Talks to the cloud agent server when one is configured and reachable; otherwise uses the
 * offline agents from core. The match never waits on the network.
 */
class AgentClient(private val baseUrl: String, private val token: String? = null) {
    @Serializable private data class RulebookReq(val text: String, val preset: String)
    @Serializable data class RulebookRes(val config: RuleConfig, val card: List<String>, val source: String, val unrecognised: List<String> = emptyList())
    @Serializable private data class CommentaryReq(val verdict: Verdict, val ballNo: Int, val language: Language)
    @Serializable private data class ExplainReq(val verdict: Verdict)
    @Serializable private data class TextRes(val text: String, val source: String)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun rulebook(text: String, preset: String): RulebookRes =
        post("/v1/rulebook", json.encodeToString(RulebookReq.serializer(), RulebookReq(text, preset)))
            ?.let { runCatching { json.decodeFromString(RulebookRes.serializer(), it) }.getOrNull() }
            ?: run {
                val r = OfflineRulebook.parse(text, Presets.ALL[preset] ?: Presets.MUMBAI_BOX)
                RulebookRes(r.config, RuleCard.lines(r.config), "offline", r.unrecognised)
            }

    suspend fun commentary(v: Verdict, ballNo: Int, lang: Language): String =
        post("/v1/commentary", json.encodeToString(CommentaryReq.serializer(), CommentaryReq(v, ballNo, lang)))
            ?.let { runCatching { json.decodeFromString(TextRes.serializer(), it).text }.getOrNull() }
            ?: Commentary.line(v, ballNo, lang)

    suspend fun explain(v: Verdict): String =
        post("/v1/explain", json.encodeToString(ExplainReq.serializer(), ExplainReq(v)))
            ?.let { runCatching { json.decodeFromString(TextRes.serializer(), it).text }.getOrNull() }
            ?: ReviewExplainer.explain(v)

    private suspend fun post(path: String, body: String): String? {
        if (baseUrl.isBlank()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.connectTimeout = 2_000
                c.readTimeout = 8_000
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
                c.outputStream.use { it.write(body.toByteArray()) }
                if (c.responseCode != 200) null else c.inputStream.bufferedReader().readText()
            }.getOrNull()
        }
    }
}
