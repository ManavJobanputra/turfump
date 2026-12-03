package com.turfump.server

import com.turfump.core.engine.Extras
import com.turfump.core.engine.Verdict
import com.turfump.core.rules.Presets
import com.turfump.core.rules.RuleJson
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ServerTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val four = Verdict(emptyList(), 4, Extras(), null, true, false, false, emptyList())

    private fun app(model: TextModel?, token: String? = null, block: suspend io.ktor.server.testing.ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application { turfumpApi(Agents(model), token) }
            block()
        }

    @Test
    fun `rulebook uses Claude's config when it is valid`() = app({ _, _, schema, _ ->
        assertTrue(schema != null)
        RuleJson.encode(Presets.UNDERARM.copy(overs = 5))
    }) {
        val res = client.post("/v1/rulebook") { contentType(ContentType.Application.Json); setBody("""{"text":"5 over underarm only"}""") }
        val body = json.decodeFromString(RulebookResponse.serializer(), res.bodyAsText())
        assertEquals("claude", body.source)
        assertEquals(5, body.config.overs)
    }

    @Test
    fun `rulebook falls back offline when Claude returns an invalid config`() = app({ _, _, _, _ ->
        RuleJson.encode(Presets.MUMBAI_BOX.copy(overs = 0))
    }) {
        val res = client.post("/v1/rulebook") { contentType(ContentType.Application.Json); setBody("""{"text":"5 over, roof pe dead ball"}""") }
        val body = json.decodeFromString(RulebookResponse.serializer(), res.bodyAsText())
        assertEquals("offline", body.source)
        assertEquals(5, body.config.overs)
    }

    @Test
    fun `commentary that invents a wicket is rejected`() = app({ _, _, _, _ -> "He's OUT! What a catch!" }) {
        val req = json.encodeToString(CommentaryRequest.serializer(), CommentaryRequest(four, 3))
        val res = client.post("/v1/commentary") { contentType(ContentType.Application.Json); setBody(req) }
        val body = json.decodeFromString(TextResponse.serializer(), res.bodyAsText())
        assertEquals("offline", body.source)
        assertTrue(body.text.contains("4"))
    }

    @Test
    fun `faithful commentary is used`() = app({ _, _, _, _ -> "Seedha back net pe, 4 run!" }) {
        val req = json.encodeToString(CommentaryRequest.serializer(), CommentaryRequest(four, 3))
        val body = json.decodeFromString(TextResponse.serializer(), client.post("/v1/commentary") { contentType(ContentType.Application.Json); setBody(req) }.bodyAsText())
        assertEquals("claude", body.source)
    }

    @Test
    fun `no model means offline everywhere`() = app(null) {
        val req = json.encodeToString(ExplainRequest.serializer(), ExplainRequest(four))
        val body = json.decodeFromString(TextResponse.serializer(), client.post("/v1/explain") { contentType(ContentType.Application.Json); setBody(req) }.bodyAsText())
        assertEquals("offline", body.source)
    }

    @Test
    fun `token is enforced when set`() = app(null, token = "s3cret") {
        val body = """{"text":"5 over"}"""
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/rulebook") { contentType(ContentType.Application.Json); setBody(body) }.status)
        assertEquals(HttpStatusCode.OK, client.post("/v1/rulebook") { contentType(ContentType.Application.Json); header("Authorization", "Bearer s3cret"); setBody(body) }.status)
    }
}
