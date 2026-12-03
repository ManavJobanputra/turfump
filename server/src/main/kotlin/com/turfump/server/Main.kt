package com.turfump.server

import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json

/** Cloud agent server the phones call when online. The match itself never depends on it. */
fun Application.turfumpApi(agents: Agents, token: String?) {
    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }

    suspend fun ApplicationCall.authorised(): Boolean {
        if (token.isNullOrEmpty()) return true
        if (request.headers["Authorization"] == "Bearer $token") return true
        respond(HttpStatusCode.Unauthorized, TextResponse("missing or wrong token", "server"))
        return false
    }

    routing {
        get("/health") { call.respondText("ok") }
        post("/v1/rulebook") {
            if (!call.authorised()) return@post
            call.respond(agents.rulebook(call.receive<RulebookRequest>()))
        }
        post("/v1/commentary") {
            if (!call.authorised()) return@post
            call.respond(agents.commentary(call.receive<CommentaryRequest>()))
        }
        post("/v1/explain") {
            if (!call.authorised()) return@post
            call.respond(agents.explain(call.receive<ExplainRequest>()))
        }
    }
}

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val token = System.getenv("TURFUMP_SERVER_TOKEN")
    // Without credentials the server still runs, using the offline agents only.
    val model = runCatching { ClaudeModel() }.getOrNull()
    embeddedServer(Netty, port = port) { turfumpApi(Agents(model), token) }.start(wait = true)
}
