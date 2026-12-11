package com.example.firmly.server.limit

import com.example.firmly.server.config.BudgetConfig
import com.example.firmly.server.limit.UpstreamBudget.Decision
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class UpstreamBudgetTest {

    private var now = 1_000_000L
    private fun budget(perThreeMinutes: Int = 3, perHour: Int = 5) = UpstreamBudget(
        BudgetConfig(perThreeMinutes = perThreeMinutes, perHour = perHour, cooldownAfterUpstream429 = 180.seconds),
        clock = { now },
    )

    @Test
    fun `allows calls up to the 3-minute limit, then says how long to wait`() {
        val budget = budget()
        repeat(3) { assertEquals(Decision.Granted, budget.tryAcquire()) }

        now += 60.seconds.inWholeMilliseconds
        val denied = assertIs<Decision.Denied>(budget.tryAcquire())
        assertEquals(2.minutes, denied.retryAfter)

        now += 2.minutes.inWholeMilliseconds
        assertEquals(Decision.Granted, budget.tryAcquire())
    }

    @Test
    fun `hourly limit applies across 3-minute windows`() {
        val budget = budget(perThreeMinutes = 3, perHour = 5)
        repeat(3) { assertEquals(Decision.Granted, budget.tryAcquire()) }
        now += 3.minutes.inWholeMilliseconds
        repeat(2) { assertEquals(Decision.Granted, budget.tryAcquire()) }

        val denied = assertIs<Decision.Denied>(budget.tryAcquire())
        assertEquals(57.minutes, denied.retryAfter)

        now += 57.minutes.inWholeMilliseconds
        assertEquals(Decision.Granted, budget.tryAcquire())
    }

    @Test
    fun `upstream 429 blocks calls for the cooldown`() {
        val budget = budget()
        budget.onUpstreamRateLimited()

        assertEquals(180.seconds, assertIs<Decision.Denied>(budget.tryAcquire()).retryAfter)

        now += 180.seconds.inWholeMilliseconds
        assertEquals(Decision.Granted, budget.tryAcquire())
    }

    @Test
    fun `denied calls do not use up the budget`() {
        val budget = budget(perThreeMinutes = 1, perHour = 10)
        assertEquals(Decision.Granted, budget.tryAcquire())
        repeat(5) { assertIs<Decision.Denied>(budget.tryAcquire()) }

        now += 3.minutes.inWholeMilliseconds
        assertEquals(Decision.Granted, budget.tryAcquire())
    }
}
