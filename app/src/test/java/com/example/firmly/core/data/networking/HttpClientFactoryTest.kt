package com.example.firmly.core.data.networking

import com.example.firmly.core.appcheck.APP_CHECK_HEADER
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HttpClientFactoryTest {

    private var seen: HttpRequestData? = null

    private val engine = MockEngine { request ->
        seen = request
        respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
    }

    @Test
    fun `sends the App Check token to the backend`() = runBlocking {
        HttpClientFactory.create(engine) { "app-check-token" }.get("http://backend.test/v1/firmy")

        assertEquals("app-check-token", seen?.headers?.get(APP_CHECK_HEADER))
    }

    @Test
    fun `sends no App Check header when there is no token`() = runBlocking {
        HttpClientFactory.create(engine) { null }.get("http://backend.test/v1/firmy")

        assertNull(seen?.headers?.get(APP_CHECK_HEADER))
    }

    @Test
    fun `never sends a CEIDG Authorization header`() = runBlocking {
        HttpClientFactory.create(engine) { "app-check-token" }.get("http://backend.test/v1/firmy")

        assertFalse(seen!!.headers.contains(HttpHeaders.Authorization))
    }
}
