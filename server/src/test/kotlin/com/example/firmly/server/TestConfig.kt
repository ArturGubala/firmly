package com.example.firmly.server

import com.example.firmly.server.config.ServerConfig

const val TEST_CEIDG_TOKEN = "test-ceidg-token-SECRET"
const val TEST_PROJECT_NUMBER = "123456789"

fun testConfig(vararg overrides: Pair<String, String>): ServerConfig =
    ServerConfig.fromEnv(
        mapOf(
            "CEIDG_TOKEN" to TEST_CEIDG_TOKEN,
            "CEIDG_BASE_URL" to "https://ceidg.test/api/ceidg/v3/",
            "APPCHECK_ENFORCE" to "false",
        ) + overrides
    )
