package com.example.firmly.server.routes

import com.example.firmly.server.ceidg.CeidgProxy
import com.example.firmly.server.ceidg.Endpoint
import com.example.firmly.server.ceidg.ProxyResult
import com.example.firmly.server.ceidg.QueryValidation
import com.example.firmly.server.ceidg.QueryValidator
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.util.toMap
import org.slf4j.LoggerFactory
import kotlin.math.ceil

private val log = LoggerFactory.getLogger("com.example.firmly.server.routes.CeidgRoutes")

const val CACHE_HEADER = "X-Cache"

/**
 * `GET /v1/firmy` and `GET /v1/firma`: same paths, parameters and JSON as CEIDG API v3,
 * so the app only swaps its base URL.
 */
fun Route.ceidgRoutes(proxy: CeidgProxy) {
    route("/v1") {
        get("/firmy") { call.handle(proxy, Endpoint.SEARCH) }
        get("/firma") { call.handle(proxy, Endpoint.DETAIL) }
    }
}

private suspend fun ApplicationCall.handle(proxy: CeidgProxy, endpoint: Endpoint) {
    val query = when (val validation = QueryValidator.validate(endpoint, request.queryParameters.toMap())) {
        is QueryValidation.Invalid -> {
            log.info("{} rejected: {}", endpoint, validation.reason)
            return respondError(HttpStatusCode.BadRequest, ErrorCode.BAD_REQUEST)
        }
        is QueryValidation.Valid -> validation.query
    }

    when (val result = proxy.get(query)) {
        is ProxyResult.Data -> {
            response.header(CACHE_HEADER, result.cacheStatus.name)
            val body = result.body
            if (body == null) {
                respond(HttpStatusCode.NoContent)
            } else {
                respondBytes(body, ContentType.Application.Json, HttpStatusCode.OK)
            }
        }
        is ProxyResult.Busy -> {
            val seconds = ceil(result.retryAfter.inWholeMilliseconds / 1000.0).toLong().coerceAtLeast(1)
            response.header(HttpHeaders.RetryAfter, seconds.toString())
            respondError(HttpStatusCode.TooManyRequests, ErrorCode.TOO_MANY_REQUESTS)
        }
        ProxyResult.Unavailable -> respondError(HttpStatusCode.ServiceUnavailable, ErrorCode.SERVICE_UNAVAILABLE)
        ProxyResult.BadQuery -> respondError(HttpStatusCode.BadRequest, ErrorCode.BAD_REQUEST)
        ProxyResult.NotFound -> respondError(HttpStatusCode.NotFound, ErrorCode.NOT_FOUND)
        ProxyResult.UpstreamError -> respondError(HttpStatusCode.BadGateway, ErrorCode.UPSTREAM_ERROR)
    }
}
