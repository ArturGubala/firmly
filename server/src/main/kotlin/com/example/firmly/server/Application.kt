package com.example.firmly.server

import com.example.firmly.server.config.ServerConfig
import com.example.firmly.server.routes.ErrorCode
import com.example.firmly.server.routes.respondError
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.calllogging.processingTimeMillis
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import org.slf4j.LoggerFactory
import org.slf4j.event.Level

private val log = LoggerFactory.getLogger("com.example.firmly.server.Application")

fun main() {
    val config = ServerConfig.fromEnv()
    log.info("Starting with {}", config)
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        module(config)
    }.start(wait = true)
}

fun Application.module(config: ServerConfig) {
    // The server runs behind Caddy, which sets X-Forwarded-For to the real client IP.
    install(XForwardedHeaders)

    install(CallLogging) {
        level = Level.INFO
        // Path only: query strings hold NIPs and names (personal data), so they never reach the logs.
        format { call ->
            "${call.request.httpMethod.value} ${call.request.path()} -> " +
                "${call.response.status()?.value} in ${call.processingTimeMillis()} ms"
        }
    }

    install(StatusPages) {
        exception<Throwable> { call, cause ->
            log.error("Unhandled error on {}", call.request.path(), cause)
            call.respondError(HttpStatusCode.InternalServerError, ErrorCode.INTERNAL)
        }
        status(HttpStatusCode.NotFound) { call, status ->
            call.respondError(status, ErrorCode.NOT_FOUND)
        }
    }

    routing {
        get("/health") {
            call.respondText("OK")
        }
    }
}
