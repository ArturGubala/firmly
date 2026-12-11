package com.example.firmly.server

import com.example.firmly.server.config.ServerConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class ServerConfigTest {

    @Test
    fun `missing CEIDG token stops the server from starting`() {
        assertFailsWith<IllegalStateException> {
            ServerConfig.fromEnv(mapOf("APPCHECK_ENFORCE" to "false"))
        }
    }

    @Test
    fun `App Check is enforced by default and then needs the project number`() {
        assertFailsWith<IllegalArgumentException> {
            ServerConfig.fromEnv(mapOf("CEIDG_TOKEN" to "x"))
        }
        val config = ServerConfig.fromEnv(mapOf("CEIDG_TOKEN" to "x", "FIREBASE_PROJECT_NUMBER" to TEST_PROJECT_NUMBER))
        assertTrue(config.appCheck.enforce)
        assertEquals(TEST_PROJECT_NUMBER, config.appCheck.projectNumber)
    }

    @Test
    fun `defaults and overrides are parsed`() {
        val config = testConfig(
            "CACHE_SEARCH_FRESH" to "5m",
            "APPCHECK_APP_IDS" to "1:1:android:a, 1:1:android:b",
            "CEIDG_BASE_URL" to "https://ceidg.test/v3",
        )
        assertEquals(8080, config.port)
        assertEquals(6.hours, config.cache.detailFresh)
        assertEquals(5.minutes, config.cache.searchFresh)
        assertEquals(setOf("1:1:android:a", "1:1:android:b"), config.appCheck.allowedAppIds)
        assertEquals("https://ceidg.test/v3/", config.ceidgBaseUrl)
        assertEquals(45, config.budget.perThreeMinutes)
        assertEquals(950, config.budget.perHour)
    }

    @Test
    fun `invalid duration is rejected`() {
        assertFailsWith<IllegalStateException> { testConfig("CACHE_DETAIL_FRESH" to "six hours") }
    }

    @Test
    fun `toString never contains the token`() {
        assertFalse(testConfig().toString().contains(TEST_CEIDG_TOKEN))
    }
}
