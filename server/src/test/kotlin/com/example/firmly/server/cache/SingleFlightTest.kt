package com.example.firmly.server.cache

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

class SingleFlightTest {

    @Test
    fun `concurrent calls for one key run the block once`() = runBlocking {
        val singleFlight = SingleFlight<String, Int>(this)
        val runs = AtomicInteger()
        val gate = CompletableDeferred<Unit>()

        val results = coroutineScope {
            val callers = List(10) {
                async {
                    singleFlight.run("key") {
                        runs.incrementAndGet()
                        gate.await()
                        42
                    }
                }
            }
            repeat(5) { yield() }
            gate.complete(Unit)
            callers.awaitAll()
        }

        assertEquals(List(10) { 42 }, results)
        assertEquals(1, runs.get())
    }

    @Test
    fun `different keys and later calls run separately`() = runBlocking {
        val singleFlight = SingleFlight<String, Int>(this)
        val runs = AtomicInteger()

        singleFlight.run("a") { runs.incrementAndGet() }
        singleFlight.run("b") { runs.incrementAndGet() }
        singleFlight.run("a") { runs.incrementAndGet() }

        assertEquals(3, runs.get())
    }
}
