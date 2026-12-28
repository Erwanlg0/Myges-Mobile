package com.elg.studly.adapters.secondary.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

private const val MAX_CONCURRENT_FETCHES = 5

internal class SyncRequests {
    private val slots = Semaphore(MAX_CONCURRENT_FETCHES)

    suspend fun <T> call(fetch: suspend () -> T): T = slots.withPermit { fetch() }

    suspend fun <T, R : Any> map(items: List<T>, fetch: suspend (T) -> R): List<R> =
        collect(items, fetch).requireNoNulls()

    suspend fun <T, R : Any> mapNotNull(items: List<T>, fetch: suspend (T) -> R?): List<R> =
        collect(items, fetch).filterNotNull()

    // Fixed workers bound both outstanding calls and suspended jobs for large course lists.
    private suspend fun <T, R : Any> collect(items: List<T>, fetch: suspend (T) -> R?): List<R?> = coroutineScope {
        val next = AtomicInteger()
        val results = MutableList<R?>(items.size) { null }
        List(minOf(items.size, MAX_CONCURRENT_FETCHES)) {
            async {
                while (true) {
                    val index = next.getAndIncrement()
                    if (index >= items.size) break
                    results[index] = call { fetch(items[index]) }
                }
            }
        }.awaitAll()
        results
    }
}

internal suspend fun <T> optionalRequest(fetch: suspend () -> T): T? = try {
    fetch()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}
