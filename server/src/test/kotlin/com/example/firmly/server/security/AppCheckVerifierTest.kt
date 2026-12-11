package com.example.firmly.server.security

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.example.firmly.server.TEST_PROJECT_NUMBER
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppCheckVerifierTest {

    private val verifier = AppCheckVerifier(TEST_PROJECT_NUMBER, emptySet(), TestAppCheckTokens.keyProvider)

    @Test
    fun `accepts a valid token`() {
        assertTrue(verifier.verify(TestAppCheckTokens.token()))
    }

    @Test
    fun `rejects tokens that are wrong in any way`() {
        val bad = mapOf(
            "other project" to TestAppCheckTokens.token(projectNumber = "999"),
            "wrong audience" to TestAppCheckTokens.token(audience = arrayOf("projects/999")),
            "expired" to TestAppCheckTokens.token(expiresInSeconds = -60),
            "unknown key id" to TestAppCheckTokens.token(keyId = "other"),
            "signed with another key" to TestAppCheckTokens.token(signingKeys = TestAppCheckTokens.newKeyPair()),
            "HS256" to JWT.create()
                .withKeyId(TestAppCheckTokens.KEY_ID)
                .withIssuer("https://firebaseappcheck.googleapis.com/$TEST_PROJECT_NUMBER")
                .withAudience("projects/$TEST_PROJECT_NUMBER")
                .withSubject(TestAppCheckTokens.APP_ID)
                .withExpiresAt(Date(System.currentTimeMillis() + 60_000))
                .sign(Algorithm.HMAC256("guess")),
            "garbage" to "not-a-jwt",
        )
        for ((case, token) in bad) {
            assertFalse(verifier.verify(token), case)
        }
    }

    @Test
    fun `app ID allow list`() {
        val strict = AppCheckVerifier(TEST_PROJECT_NUMBER, setOf(TestAppCheckTokens.APP_ID), TestAppCheckTokens.keyProvider)
        assertTrue(strict.verify(TestAppCheckTokens.token()))
        assertFalse(strict.verify(TestAppCheckTokens.token(subject = "1:$TEST_PROJECT_NUMBER:ios:other")))
    }

    @Test
    fun `protected route needs the header`() = testApplication {
        install(Authentication) { appCheck(verifier) }
        routing {
            authenticate(APP_CHECK_AUTH) {
                get("/protected") { call.respondText("ok") }
            }
        }

        assertEquals(HttpStatusCode.Unauthorized, client.get("/protected").status)
        assertEquals(
            HttpStatusCode.Unauthorized,
            client.get("/protected") { header(APP_CHECK_HEADER, "not-a-jwt") }.status,
        )
        assertEquals(
            HttpStatusCode.OK,
            client.get("/protected") { header(APP_CHECK_HEADER, TestAppCheckTokens.token()) }.status,
        )
    }
}
