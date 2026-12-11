package com.example.firmly.server.config

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Server settings, read from environment variables.
 *
 * The CEIDG token lives only here, on the server. [toString] leaves it out on purpose,
 * so the config can be logged safely.
 */
class ServerConfig(
    val port: Int,
    val ceidgToken: String,
    val ceidgBaseUrl: String,
    val appCheck: AppCheckConfig,
    val cache: CacheConfig,
    val budget: BudgetConfig,
    val perClientRequestsPerMinute: Int,
) {
    override fun toString(): String =
        "ServerConfig(port=$port, ceidgBaseUrl=$ceidgBaseUrl, appCheck=$appCheck, cache=$cache, " +
            "budget=$budget, perClientRequestsPerMinute=$perClientRequestsPerMinute)"

    companion object {
        const val DEFAULT_CEIDG_BASE_URL = "https://dane.biznes.gov.pl/api/ceidg/v3/"

        fun fromEnv(env: Map<String, String> = System.getenv()): ServerConfig {
            fun value(name: String): String? = env[name]?.trim()?.takeIf { it.isNotEmpty() }
            fun duration(name: String, default: Duration): Duration =
                value(name)?.let { raw ->
                    Duration.parseOrNull(raw) ?: error("$name has an invalid duration: '$raw' (use e.g. 15m, 6h)")
                } ?: default
            fun int(name: String, default: Int): Int =
                value(name)?.let { raw -> raw.toIntOrNull() ?: error("$name must be a number, got '$raw'") } ?: default

            val token = value("CEIDG_TOKEN") ?: error("CEIDG_TOKEN is not set")

            val enforceAppCheck = value("APPCHECK_ENFORCE")?.toBooleanStrictOrNull() ?: true
            val projectNumber = value("FIREBASE_PROJECT_NUMBER")
            if (enforceAppCheck) {
                require(projectNumber != null && projectNumber.all(Char::isDigit)) {
                    "FIREBASE_PROJECT_NUMBER must be set to the numeric Firebase project number when APPCHECK_ENFORCE is true"
                }
            }

            return ServerConfig(
                port = int("PORT", 8080),
                ceidgToken = token,
                ceidgBaseUrl = (value("CEIDG_BASE_URL") ?: DEFAULT_CEIDG_BASE_URL).let { if (it.endsWith("/")) it else "$it/" },
                appCheck = AppCheckConfig(
                    enforce = enforceAppCheck,
                    projectNumber = projectNumber,
                    allowedAppIds = value("APPCHECK_APP_IDS")
                        ?.split(",")
                        ?.map(String::trim)
                        ?.filter(String::isNotEmpty)
                        ?.toSet()
                        .orEmpty(),
                ),
                cache = CacheConfig(
                    detailFresh = duration("CACHE_DETAIL_FRESH", 6.hours),
                    detailStale = duration("CACHE_DETAIL_STALE", 48.hours),
                    searchFresh = duration("CACHE_SEARCH_FRESH", 15.minutes),
                    searchStale = duration("CACHE_SEARCH_STALE", 2.hours),
                    maxEntries = int("CACHE_MAX_ENTRIES", 20_000).toLong(),
                ),
                budget = BudgetConfig(
                    perThreeMinutes = int("CEIDG_BUDGET_PER_3_MIN", 45),
                    perHour = int("CEIDG_BUDGET_PER_HOUR", 950),
                    cooldownAfterUpstream429 = duration("CEIDG_COOLDOWN_AFTER_429", 180.seconds),
                ),
                perClientRequestsPerMinute = int("CLIENT_REQUESTS_PER_MINUTE", 30),
            )
        }
    }
}

data class AppCheckConfig(
    /** When false, requests without a valid App Check token are let through (local development only). */
    val enforce: Boolean,
    val projectNumber: String?,
    /** Firebase app IDs (`1:123:android:abc`) allowed to call the API. Empty = any app in the project. */
    val allowedAppIds: Set<String>,
)

data class CacheConfig(
    val detailFresh: Duration,
    val detailStale: Duration,
    val searchFresh: Duration,
    val searchStale: Duration,
    val maxEntries: Long,
)

/** Our own cap on calls to CEIDG, a bit below its limits (50 per 3 min, 1000 per hour). */
data class BudgetConfig(
    val perThreeMinutes: Int,
    val perHour: Int,
    val cooldownAfterUpstream429: Duration,
)
