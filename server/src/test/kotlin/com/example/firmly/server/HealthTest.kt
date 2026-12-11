package com.example.firmly.server

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class HealthTest {

    @Test
    fun `health endpoint answers OK`() = testApplication {
        application { module(testConfig()) }

        val response = client.get("/health")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("OK", response.bodyAsText())
    }

    @Test
    fun `unknown path returns JSON 404`() = testApplication {
        application { module(testConfig()) }

        val response = client.get("/nope")

        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals("""{"error":"NOT_FOUND"}""", response.bodyAsText())
    }
}
