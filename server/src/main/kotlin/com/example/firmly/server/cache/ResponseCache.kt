package com.example.firmly.server.cache

import com.example.firmly.server.ceidg.CeidgQuery
import com.example.firmly.server.ceidg.Endpoint
import com.example.firmly.server.config.CacheConfig
import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.Expiry
import kotlin.time.Duration

/** A CEIDG answer worth keeping: 200 with a body, or 204 (no results). */
class CachedResponse(
    val endpoint: Endpoint,
    /** null = 204 No Content. */
    val body: ByteArray?,
    val storedAtMillis: Long,
)

/**
 * In-memory cache of CEIDG answers. Nothing is written to disk: the answers hold personal data
 * of sole traders, so they live only as long as needed.
 *
 * An entry is *fresh* for a short time and served without asking CEIDG. After that it is *stale*:
 * kept a while longer and served only when we cannot ask CEIDG (budget used up, CEIDG down).
 */
class ResponseCache(
    private val config: CacheConfig,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Lookup(val response: CachedResponse, val isFresh: Boolean)

    private val cache: Cache<String, CachedResponse> = Caffeine.newBuilder()
        .maximumSize(config.maxEntries)
        .ticker { clock() * 1_000_000L }
        .executor(Runnable::run)
        .expireAfter(object : Expiry<String, CachedResponse> {
            override fun expireAfterCreate(key: String, value: CachedResponse, currentTime: Long): Long =
                staleTtl(value.endpoint).inWholeNanoseconds

            override fun expireAfterUpdate(
                key: String,
                value: CachedResponse,
                currentTime: Long,
                currentDuration: Long,
            ): Long = staleTtl(value.endpoint).inWholeNanoseconds

            override fun expireAfterRead(
                key: String,
                value: CachedResponse,
                currentTime: Long,
                currentDuration: Long,
            ): Long = currentDuration
        })
        .build()

    fun get(query: CeidgQuery): Lookup? {
        val response = cache.getIfPresent(query.cacheKey) ?: return null
        val age = clock() - response.storedAtMillis
        return Lookup(response, isFresh = age < freshTtl(query.endpoint).inWholeMilliseconds)
    }

    fun put(query: CeidgQuery, body: ByteArray?): CachedResponse {
        val response = CachedResponse(query.endpoint, body, clock())
        cache.put(query.cacheKey, response)
        return response
    }

    private fun freshTtl(endpoint: Endpoint): Duration = when (endpoint) {
        Endpoint.SEARCH -> config.searchFresh
        Endpoint.DETAIL -> config.detailFresh
    }

    private fun staleTtl(endpoint: Endpoint): Duration = maxOf(
        freshTtl(endpoint),
        when (endpoint) {
            Endpoint.SEARCH -> config.searchStale
            Endpoint.DETAIL -> config.detailStale
        },
    )
}
