package com.elg.studly.adapters.secondary.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncRequestsTest {
    @Test
    fun concurrentBatchesShareTheLimitAndKeepInputOrder() = runTest {
        val requests = SyncRequests()
        val release = CompletableDeferred<Unit>()
        var active = 0
        var peak = 0
        suspend fun load(id: Int): Int {
            active++
            peak = maxOf(peak, active)
            if (active == 5) release.complete(Unit)
            release.await()
            kotlinx.coroutines.yield()
            active--
            return id
        }

        val ids = (0 until 1_000).toList()
        val first = async { requests.map(ids, ::load) }
        val second = async { requests.map(ids.reversed(), ::load) }
        assertEquals(ids, first.await())
        assertEquals(ids.reversed(), second.await())
        assertEquals(5, peak)
        assertEquals(0, active)
        assertEquals(emptyList<Int>(), requests.map(emptyList(), ::load))
    }

    @Test
    fun keepsOrderWhenSomeRemotePayloadsAreEmpty() = runTest {
        val result = SyncRequests().mapNotNull(listOf(3, 4, 1, 2)) { id -> id.takeIf { it % 2 == 1 } }
        assertEquals(listOf(3, 1), result)
    }
}
