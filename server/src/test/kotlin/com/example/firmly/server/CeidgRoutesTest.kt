package com.example.firmly.server

import com.example.firmly.server.routes.CACHE_HEADER
import com.example.firmly.server.security.APP_CHECK_HEADER
import com.example.firmly.server.security.TestAppCheckTokens
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.minutes

class CeidgRoutesTest {

    private val upstreamCalls = AtomicInteger()
    private var now = 1_000_000L

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val companies = """{"firmy":[{"id":"31F87519-1C2D-4E5F-A1B2-6D5C0522FA7A","nazwa":"FIRMA"}],"count":1}"""

    private fun ApplicationTestBuilder.proxy(
        vararg env: Pair<String, String>,
        upstream: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = {
            respond(companies, HttpStatusCode.OK, json)
        },
    ) {
        val engine = MockEngine { request ->
            upstreamCalls.incrementAndGet()
            upstream(request)
        }
        application {
            module(
                testConfig(*env),
                ServerDependencies(
                    ceidgHttpClient = com.example.firmly.server.ceidg.CeidgClient.httpClient(engine),
                    appCheckKeys = TestAppCheckTokens.keyProvider,
                    clock = { now },
                ),
            )
        }
    }

    private suspend fun ApplicationTestBuilder.search(nip: String = "1234567890"): HttpResponse =
        client.get("/v1/firmy?nip=$nip&status=AKTYWNY")

    @Test
    fun `passes CEIDG JSON through and serves repeats from cache`() = testApplication {
        proxy()

        val first = search()
        assertEquals(HttpStatusCode.OK, first.status)
        assertEquals(companies, first.bodyAsText())
        assertEquals("MISS", first.headers[CACHE_HEADER])

        val second = search()
        assertEquals(companies, second.bodyAsText())
        assertEquals("HIT", second.headers[CACHE_HEADER])
        assertEquals(1, upstreamCalls.get())
    }

    @Test
    fun `invalid query never reaches CEIDG`() = testApplication {
        proxy()

        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/firmy?foo=bar").status)
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/firma").status)
        assertEquals(0, upstreamCalls.get())
    }

    @Test
    fun `no results answer 204 and are cached`() = testApplication {
        proxy { respond("", HttpStatusCode.NoContent) }

        assertEquals(HttpStatusCode.NoContent, search().status)
        assertEquals(HttpStatusCode.NoContent, search().status)
        assertEquals(1, upstreamCalls.get())
    }

    @Test
    fun `used-up budget answers 429 with Retry-After without calling CEIDG`() = testApplication {
        proxy("CEIDG_BUDGET_PER_3_MIN" to "1")

        assertEquals(HttpStatusCode.OK, search("1111111111").status)
        val busy = search("2222222222")

        assertEquals(HttpStatusCode.TooManyRequests, busy.status)
        assertEquals("180", busy.headers[HttpHeaders.RetryAfter])
        assertEquals("""{"error":"TOO_MANY_REQUESTS"}""", busy.bodyAsText())
        assertEquals(1, upstreamCalls.get())
    }

    @Test
    fun `serves stale data when CEIDG is down`() = testApplication {
        var down = false
        proxy {
            if (down) respond("", HttpStatusCode.ServiceUnavailable) else respond(companies, HttpStatusCode.OK, json)
        }

        assertEquals("MISS", search().headers[CACHE_HEADER])
        now += 20.minutes.inWholeMilliseconds
        down = true

        val stale = search()
        assertEquals(HttpStatusCode.OK, stale.status)
        assertEquals("STALE", stale.headers[CACHE_HEADER])
        assertEquals(companies, stale.bodyAsText())
    }

    @Test
    fun `HTML maintenance page becomes 503`() = testApplication {
        proxy { respond("<html>Przerwa</html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html")) }

        val response = search()
        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
        assertEquals("""{"error":"SERVICE_UNAVAILABLE"}""", response.bodyAsText())
    }

    @Test
    fun `rejected token becomes 502 and never leaks`() = testApplication {
        proxy { request ->
            respond("bad token: ${request.headers[HttpHeaders.Authorization]}", HttpStatusCode.Unauthorized)
        }

        val response = search()
        assertEquals(HttpStatusCode.BadGateway, response.status)
        val everything = response.bodyAsText() + response.headers.entries().joinToString()
        assertFalse(everything.contains(TEST_CEIDG_TOKEN))
    }

    @Test
    fun `CEIDG 429 pauses calls for the cooldown`() = testApplication {
        proxy { respond("", HttpStatusCode.TooManyRequests) }

        val first = search("1111111111")
        assertEquals(HttpStatusCode.TooManyRequests, first.status)
        assertEquals("180", first.headers[HttpHeaders.RetryAfter])

        assertEquals(HttpStatusCode.TooManyRequests, search("2222222222").status)
        assertEquals(1, upstreamCalls.get())
    }

    @Test
    fun `App Check is required when enforced`() = testApplication {
        proxy("APPCHECK_ENFORCE" to "true", "FIREBASE_PROJECT_NUMBER" to TEST_PROJECT_NUMBER)

        val anonymous = search()
        assertEquals(HttpStatusCode.Unauthorized, anonymous.status)
        assertEquals("""{"error":"UNAUTHORIZED"}""", anonymous.bodyAsText())

        val app = client.get("/v1/firmy?nip=1234567890") { header(APP_CHECK_HEADER, TestAppCheckTokens.token()) }
        assertEquals(HttpStatusCode.OK, app.status)
        assertEquals(1, upstreamCalls.get())

        assertEquals(HttpStatusCode.OK, client.get("/health").status)
    }

    @Test
    fun `one client cannot exceed its per-minute limit`() = testApplication {
        proxy("CLIENT_REQUESTS_PER_MINUTE" to "2")

        assertEquals(HttpStatusCode.OK, search().status)
        assertEquals(HttpStatusCode.OK, search().status)
        assertEquals(HttpStatusCode.TooManyRequests, search().status)
    }
}
