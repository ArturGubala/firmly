package com.example.firmly.server.ceidg

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CeidgClientTest {

    private val query = CeidgQuery(Endpoint.SEARCH, listOf("nip" to "1234567890", "status" to "AKTYWNY"))

    private fun client(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        CeidgClient(
            httpClient = CeidgClient.httpClient(MockEngine(handler)),
            baseUrl = "https://ceidg.test/api/ceidg/v3/",
            token = "secret-token",
        )

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Test
    fun `sends the token, path and parameters and returns the body as is`() = runBlocking {
        var seen: HttpRequestData? = null
        val body = """{"firmy":[],"count":0}"""
        val result = client { request ->
            seen = request
            respond(body, HttpStatusCode.OK, json)
        }.fetch(query)

        val request = requireNotNull(seen)
        assertEquals("Bearer secret-token", request.headers[HttpHeaders.Authorization])
        assertEquals("/api/ceidg/v3/firmy", request.url.encodedPath)
        assertEquals("1234567890", request.url.parameters["nip"])
        assertEquals("AKTYWNY", request.url.parameters["status"])
        assertEquals(body, assertIs<UpstreamResult.Ok>(result).body.decodeToString())
    }

    @Test
    fun `maps upstream statuses`() = runBlocking {
        val cases = mapOf(
            HttpStatusCode.NoContent to UpstreamResult.NoContent,
            HttpStatusCode.BadRequest to UpstreamResult.BadRequest,
            HttpStatusCode.Unauthorized to UpstreamResult.AuthFailed,
            HttpStatusCode.Forbidden to UpstreamResult.AuthFailed,
            HttpStatusCode.NotFound to UpstreamResult.NotFound,
            HttpStatusCode.TooManyRequests to UpstreamResult.RateLimited,
            HttpStatusCode.InternalServerError to UpstreamResult.Unavailable,
            HttpStatusCode.ServiceUnavailable to UpstreamResult.Unavailable,
            HttpStatusCode.Conflict to UpstreamResult.Failed(409),
        )
        for ((status, expected) in cases) {
            val result = client { respond("", status, json) }.fetch(query)
            assertEquals(expected, result, "HTTP ${status.value}")
        }
    }

    @Test
    fun `HTML page means CEIDG is down, even with 200`() = runBlocking {
        val html = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.withParameter("charset", "utf-8").toString())
        val result = client { respond("<html>Przerwa techniczna</html>", HttpStatusCode.OK, html) }.fetch(query)
        assertEquals(UpstreamResult.Unavailable, result)
    }

    @Test
    fun `empty 200 is treated as no results`() = runBlocking {
        val result = client { respond("", HttpStatusCode.OK, json) }.fetch(query)
        assertEquals(UpstreamResult.NoContent, result)
    }

    @Test
    fun `network error means unavailable`() = runBlocking {
        val result = client { throw IOException("connection reset") }.fetch(query)
        assertEquals(UpstreamResult.Unavailable, result)
    }
}
