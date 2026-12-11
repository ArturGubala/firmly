package com.example.firmly.server.ceidg

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory

/** What CEIDG answered, reduced to the cases the proxy treats differently. */
sealed interface UpstreamResult {
    /** 200 with a JSON body, passed to the app unchanged. */
    class Ok(val body: ByteArray) : UpstreamResult

    /** 204: no matching entries. */
    data object NoContent : UpstreamResult

    data object NotFound : UpstreamResult

    /** CEIDG rejected the query (400). */
    data object BadRequest : UpstreamResult

    /** CEIDG's own limit was hit (429); it blocks the token for a while. */
    data object RateLimited : UpstreamResult

    /** 401/403: our token is invalid, expired or revoked. */
    data object AuthFailed : UpstreamResult

    /** Timeout, network error, 5xx, or the HTML page CEIDG serves when it is down. */
    data object Unavailable : UpstreamResult

    data class Failed(val status: Int) : UpstreamResult
}

class CeidgClient(
    private val httpClient: HttpClient,
    private val baseUrl: String,
    private val token: String,
) {
    private val log = LoggerFactory.getLogger(CeidgClient::class.java)

    suspend fun fetch(query: CeidgQuery): UpstreamResult {
        val response = try {
            httpClient.get(baseUrl + query.endpoint.upstreamPath) {
                query.params.forEach { (name, value) -> parameter(name, value) }
                header(HttpHeaders.Authorization, "Bearer $token")
                accept(ContentType.Application.Json)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("CEIDG request {} failed: {}", query, e::class.simpleName)
            return UpstreamResult.Unavailable
        }

        val status = response.status.value
        val isHtml = response.contentType()?.match(ContentType.Text.Html) == true

        return when {
            status == 204 -> UpstreamResult.NoContent
            // When CEIDG is down it answers with an HTML page, sometimes even with status 200.
            isHtml -> UpstreamResult.Unavailable
            status in 200..299 -> {
                val body = response.readRawBytes()
                if (body.isEmpty()) UpstreamResult.NoContent else UpstreamResult.Ok(body)
            }
            status == 400 -> UpstreamResult.BadRequest
            status == 401 || status == 403 -> {
                log.error("CEIDG rejected our token (HTTP {}). Check CEIDG_TOKEN.", status)
                UpstreamResult.AuthFailed
            }
            status == 404 -> UpstreamResult.NotFound
            status == 429 -> UpstreamResult.RateLimited
            status in 500..599 -> UpstreamResult.Unavailable
            else -> UpstreamResult.Failed(status)
        }
    }

    companion object {
        /** HTTP client for CEIDG. No Logging plugin on purpose: it would print the Authorization header. */
        fun httpClient(engine: HttpClientEngine = CIO.create { requestTimeout = 30_000 }): HttpClient = HttpClient(engine) {
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 5_000
                // CEIDG is slow: a search can take about 15 s.
                requestTimeoutMillis = 30_000
            }
        }
    }
}
