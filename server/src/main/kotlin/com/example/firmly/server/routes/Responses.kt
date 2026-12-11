package com.example.firmly.server.routes

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respondText

/** Error codes returned to the app as `{"error":"<code>"}`. */
object ErrorCode {
    const val BAD_REQUEST = "BAD_REQUEST"
    const val NOT_FOUND = "NOT_FOUND"
    const val UNAUTHORIZED = "UNAUTHORIZED"
    const val TOO_MANY_REQUESTS = "TOO_MANY_REQUESTS"
    const val SERVICE_UNAVAILABLE = "SERVICE_UNAVAILABLE"
    const val UPSTREAM_ERROR = "UPSTREAM_ERROR"
    const val INTERNAL = "INTERNAL"
}

suspend fun ApplicationCall.respondError(status: HttpStatusCode, code: String) {
    respondText(
        text = """{"error":"$code"}""",
        contentType = ContentType.Application.Json,
        status = status,
    )
}
