package com.example.firmly.server.cache

import com.example.firmly.server.ceidg.CeidgQuery
import com.example.firmly.server.ceidg.Endpoint
import com.example.firmly.server.config.CacheConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class ResponseCacheTest {

    private var now = 1_000_000L
    private val cache = ResponseCache(
        CacheConfig(
            detailFresh = 6.hours,
            detailStale = 48.hours,
            searchFresh = 15.minutes,
            searchStale = 2.hours,
            maxEntries = 100,
        ),
        clock = { now },
    )

    private val search = CeidgQuery(Endpoint.SEARCH, listOf("nip" to "1234567890"))
    private val detail = CeidgQuery(Endpoint.DETAIL, listOf("ids" to "31F87519-1C2D-4E5F-A1B2-6D5C0522FA7A"))

    @Test
    fun `search entry goes fresh, then stale, then away`() {
        cache.put(search, "body".toByteArray())

        val fresh = assertNotNull(cache.get(search))
        assertTrue(fresh.isFresh)
        assertEquals("body", fresh.response.body?.decodeToString())

        now += 20.minutes.inWholeMilliseconds
        assertFalse(assertNotNull(cache.get(search)).isFresh)

        now += 2.hours.inWholeMilliseconds
        assertNull(cache.get(search))
    }

    @Test
    fun `detail entries live longer than search entries`() {
        cache.put(search, "s".toByteArray())
        cache.put(detail, "d".toByteArray())

        now += 3.hours.inWholeMilliseconds

        assertNull(cache.get(search))
        assertTrue(assertNotNull(cache.get(detail)).isFresh)
    }

    @Test
    fun `no-content answers are cached too`() {
        cache.put(search, null)
        val lookup = assertNotNull(cache.get(search))
        assertNull(lookup.response.body)
    }

    @Test
    fun `same query in another order hits the same entry`() {
        val a = CeidgQuery(Endpoint.SEARCH, listOf("nip" to "1234567890", "page" to "1"))
        val b = CeidgQuery(Endpoint.SEARCH, listOf("page" to "1", "nip" to "1234567890"))
        cache.put(a, "x".toByteArray())
        assertNotNull(cache.get(b))
    }
}
