package com.example.firmly.server.ceidg

import com.example.firmly.server.cache.ResponseCache
import com.example.firmly.server.cache.SingleFlight
import com.example.firmly.server.limit.UpstreamBudget
import org.slf4j.LoggerFactory
import kotlin.time.Duration

enum class CacheStatus { HIT, MISS, STALE }

/** What the proxy answers the app, independent of HTTP. */
sealed interface ProxyResult {
    /** CEIDG data; [body] null means no results (204). */
    class Data(val body: ByteArray?, val cacheStatus: CacheStatus) : ProxyResult {
        override fun toString() = "Data(${if (body == null) "no content" else "${body.size} B"}, $cacheStatus)"
    }

    /** CEIDG cannot be asked right now (our budget or its limit) and there is nothing cached. */
    data class Busy(val retryAfter: Duration) : ProxyResult

    /** CEIDG is down and there is nothing cached. */
    data object Unavailable : ProxyResult

    /** CEIDG rejected the query. */
    data object BadQuery : ProxyResult

    data object NotFound : ProxyResult

    /** Something is wrong on our side towards CEIDG (e.g. the token). Details are only in the server log. */
    data object UpstreamError : ProxyResult
}

/**
 * Answers a query from the cache when it can, and asks CEIDG only when needed and allowed:
 * fresh cache → single flight per query → budget → CEIDG → stale cache as a fallback.
 */
class CeidgProxy(
    private val client: CeidgClient,
    private val cache: ResponseCache,
    private val budget: UpstreamBudget,
    private val singleFlight: SingleFlight<String, Outcome>,
) {
    private val log = LoggerFactory.getLogger(CeidgProxy::class.java)

    sealed interface Outcome {
        class Fetched(val body: ByteArray?, val cacheStatus: CacheStatus) : Outcome
        data class NotAllowed(val retryAfter: Duration) : Outcome
        data class Upstream(val result: UpstreamResult) : Outcome
    }

    suspend fun get(query: CeidgQuery): ProxyResult {
        val result = resolve(query)
        log.info("{} {} -> {}", query.endpoint, query.logId, result)
        return result
    }

    private suspend fun resolve(query: CeidgQuery): ProxyResult {
        cache.get(query)?.takeIf { it.isFresh }?.let { return ProxyResult.Data(it.response.body, CacheStatus.HIT) }

        return when (val outcome = singleFlight.run(query.cacheKey) { fetch(query) }) {
            is Outcome.Fetched -> ProxyResult.Data(outcome.body, outcome.cacheStatus)
            is Outcome.NotAllowed -> staleOr(query) { ProxyResult.Busy(outcome.retryAfter) }
            is Outcome.Upstream -> when (val upstream = outcome.result) {
                UpstreamResult.BadRequest -> ProxyResult.BadQuery
                UpstreamResult.NotFound -> ProxyResult.NotFound
                UpstreamResult.Unavailable -> staleOr(query) { ProxyResult.Unavailable }
                UpstreamResult.AuthFailed, is UpstreamResult.Failed -> staleOr(query) { ProxyResult.UpstreamError }
                // Ok, NoContent and RateLimited are turned into other outcomes in fetch().
                is UpstreamResult.Ok, UpstreamResult.NoContent, UpstreamResult.RateLimited ->
                    error("unexpected upstream result $upstream")
            }
        }
    }

    private suspend fun fetch(query: CeidgQuery): Outcome {
        // Another flight for this query may have just filled the cache.
        cache.get(query)?.takeIf { it.isFresh }?.let { return Outcome.Fetched(it.response.body, CacheStatus.HIT) }

        when (val decision = budget.tryAcquire()) {
            is UpstreamBudget.Decision.Denied -> {
                log.warn("CEIDG budget used up, retry in {}", decision.retryAfter)
                return Outcome.NotAllowed(decision.retryAfter)
            }
            UpstreamBudget.Decision.Granted -> Unit
        }

        return when (val result = client.fetch(query)) {
            is UpstreamResult.Ok -> Outcome.Fetched(cache.put(query, result.body).body, CacheStatus.MISS)
            UpstreamResult.NoContent -> Outcome.Fetched(cache.put(query, null).body, CacheStatus.MISS)
            UpstreamResult.RateLimited -> {
                val retryAfter = budget.onUpstreamRateLimited()
                log.warn("CEIDG answered 429, pausing calls for {}", retryAfter)
                Outcome.NotAllowed(retryAfter)
            }
            else -> Outcome.Upstream(result)
        }
    }

    private inline fun staleOr(query: CeidgQuery, otherwise: () -> ProxyResult): ProxyResult =
        cache.get(query)?.let { ProxyResult.Data(it.response.body, CacheStatus.STALE) } ?: otherwise()
}
