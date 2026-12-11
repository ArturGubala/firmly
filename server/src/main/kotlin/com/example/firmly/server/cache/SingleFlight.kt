package com.example.firmly.server.cache

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import java.util.concurrent.ConcurrentHashMap

/**
 * Runs one [block] per key at a time: callers asking for the same key while it runs
 * wait for that run instead of starting their own. Ten users opening the same company
 * at once cost one CEIDG call, not ten.
 *
 * The work runs in [scope], not in the caller's coroutine, so one caller disconnecting
 * does not cancel it for the others (and the answer still lands in the cache).
 */
class SingleFlight<K : Any, V>(private val scope: CoroutineScope) {

    private val inFlight = ConcurrentHashMap<K, Deferred<V>>()

    suspend fun run(key: K, block: suspend () -> V): V {
        val deferred = inFlight.computeIfAbsent(key) {
            scope.async(start = CoroutineStart.LAZY) { block() }.also { created ->
                created.invokeOnCompletion { inFlight.remove(key, created) }
            }
        }
        deferred.start()
        return deferred.await()
    }
}
