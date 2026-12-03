package com.turfump.server

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.slf4j.LoggerFactory

/**
 * Claude behind the cloud agents. Uses Claude Opus 5.5 with server-side refusal fallbacks;
 * any refusal, error or timeout returns null so the caller falls back to the offline agent.
 */
class ClaudeModel(
    private val client: AnthropicClient = AnthropicOkHttpClient.fromEnv(),
    private val model: String = "claude-opus-5-5",
) : TextModel {
    private val log = LoggerFactory.getLogger(ClaudeModel::class.java)

    override fun complete(system: String, user: String, jsonSchema: String?, effort: String): String? {
        val output = OutputConfig.builder().effort(
            when (effort) {
                "low" -> OutputConfig.Effort.LOW
                "high" -> OutputConfig.Effort.HIGH
                else -> OutputConfig.Effort.MEDIUM
            },
        )
        if (jsonSchema != null) {
            val schema = JsonOutputFormat.Schema.builder()
            (Json.parseToJsonElement(jsonSchema) as JsonObject).forEach { (k, v) -> schema.putAdditionalProperty(k, toJsonValue(v)) }
            output.format(JsonOutputFormat.builder().schema(schema.build()).build())
        }
        val params = MessageCreateParams.builder()
            .model(model)
            .maxTokens(if (jsonSchema != null) 4000L else 400L)
            .system(system)
            .addUserMessage(user)
            .outputConfig(output.build())
            .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
            .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
            .build()
        return try {
            val msg = client.messages().create(params)
            if (msg.stopReason().orElse(null) == StopReason.REFUSAL) {
                log.warn("Claude declined the request; using the offline agent")
                return null
            }
            msg.content().mapNotNull { block -> block.text().orElse(null)?.text() }.joinToString("").ifBlank { null }
        } catch (e: AnthropicServiceException) {
            log.warn("Claude API error {}: {}", e.statusCode(), e.message)
            null
        } catch (e: AnthropicIoException) {
            log.warn("Claude unreachable: {}", e.message)
            null
        }
    }

    private val mapper = com.fasterxml.jackson.databind.ObjectMapper()

    private fun toJsonValue(e: JsonElement): JsonValue = JsonValue.from(mapper.readValue(e.toString(), Any::class.java))
}
