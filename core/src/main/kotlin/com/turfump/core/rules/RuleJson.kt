package com.turfump.core.rules

import kotlinx.serialization.json.Json

/** JSON codec for house-rule configs. Strict about unknown keys so typos surface. */
object RuleJson {
    val json = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = false
    }

    fun decode(text: String): RuleConfig = json.decodeFromString(RuleConfig.serializer(), text)

    fun encode(config: RuleConfig): String = json.encodeToString(RuleConfig.serializer(), config)
}
