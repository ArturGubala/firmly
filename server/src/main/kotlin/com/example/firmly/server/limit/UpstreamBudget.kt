package com.example.firmly.server.limit

import com.example.firmly.server.config.BudgetConfig
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Our own count of calls to CEIDG, shared by all app users because they all use one token.
 *
 * CEIDG allows 50 calls per 3 minutes and 1000 per hour, and blocks the token for 180 s
 * when either is exceeded. We stop a little earlier ([BudgetConfig]) so the block never happens,
 * and if CEIDG still answers 429 we hold off for the cooldown.
 *
 * In-memory, so the server must run as a single instance (it does: one container on the VPS).
 */
class UpstreamBudget(
    private val config: BudgetConfig,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    sealed interface Decision {
        data object Granted : Decision
        data class Denied(val retryAfter: Duration) : Decision
    }

    private val shortWindow = 3.minutes.inWholeMilliseconds
    private val longWindow = 1.hours.inWholeMilliseconds

    private val calls = ArrayDeque<Long>()
    private var blockedUntil = 0L

    @Synchronized
    fun tryAcquire(): Decision {
        val now = clock()
        if (now < blockedUntil) return denied(blockedUntil - now)

        while (calls.isNotEmpty() && calls.first() <= now - longWindow) calls.removeFirst()

        if (calls.size >= config.perHour) {
            return denied(calls.first() + longWindow - now)
        }

        val inShortWindow = calls.count { it > now - shortWindow }
        if (inShortWindow >= config.perThreeMinutes) {
            val oldestInShortWindow = calls.first { it > now - shortWindow }
            return denied(oldestInShortWindow + shortWindow - now)
        }

        calls.addLast(now)
        return Decision.Granted
    }

    /**
     * CEIDG answered 429 anyway (e.g. the token is also used elsewhere): stop calling it for a while.
     * Returns how long until calls are allowed again.
     */
    @Synchronized
    fun onUpstreamRateLimited(): Duration {
        val now = clock()
        blockedUntil = maxOf(blockedUntil, now + config.cooldownAfterUpstream429.inWholeMilliseconds)
        return (blockedUntil - now).milliseconds
    }

    private fun denied(waitMillis: Long): Decision.Denied =
        Decision.Denied(maxOf(waitMillis.milliseconds, 1.seconds))
}
