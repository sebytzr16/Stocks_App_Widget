package io.github.sebytzr16.stockwidget.work

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class RefreshHandoverTest {
    private val self = UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val other = UUID.fromString("00000000-0000-0000-0000-000000000002")

    private class FakeChainWork : RefreshChainWork {
        var active: Set<UUID>? = emptySet()
        var query: () -> Set<UUID>? = { active }
        var enqueue: () -> Unit = {}
        var queries = 0
        var attempts = 0

        override suspend fun activeChainIds(): Set<UUID>? {
            queries++
            return query()
        }

        override suspend fun enqueueSuccessor() {
            attempts++
            enqueue()
        }
    }

    private val work = FakeChainWork()

    private suspend fun handOver(chain: Boolean = true, usesChain: Boolean = true) =
        handOverChain(chain, self, usesChain, work)

    @Test
    fun onlyAnActiveChainWithoutASuccessorEnqueues() = runBlocking {
        assertTrue(handOver(chain = false))
        assertTrue(handOver(usesChain = false))
        assertEquals(0, work.queries)
        work.active = setOf(self, other)
        assertTrue(handOver())
        assertEquals(0, work.attempts)
        work.active = setOf(self)
        assertTrue(handOver())
        assertEquals(1, work.attempts)
    }

    @Test
    fun transientQueryAndEnqueueFailuresRecover() = runBlocking {
        work.query = {
            if (work.queries == 1) error("database unavailable")
            setOf(self)
        }
        assertTrue(handOver())
        assertEquals(2, work.queries)
        work.enqueue = { if (work.attempts == 2) error("enqueue failed") }
        assertTrue(handOver())
        assertEquals(3, work.attempts)
    }

    @Test
    fun ambiguousEnqueueFailureChecksForSuccessorBeforeRetrying() = runBlocking {
        work.enqueue = {
            work.active = setOf(other)
            error("lost acknowledgement")
        }
        assertTrue(handOver())
        assertEquals(2, work.queries)
        assertEquals(1, work.attempts)
    }

    @Test
    fun persistentFailuresRequestWorkerRetry() = runBlocking {
        work.active = null
        assertFalse(handOver())
        assertEquals(0, work.attempts)
        work.active = setOf(self)
        work.enqueue = { error("database unavailable") }
        assertFalse(handOver())
        assertEquals(2, work.attempts)
    }

    @Test
    fun cancellationDuringHandoverPropagatesBeforeReturning() = runBlocking {
        var completed = false
        var propagated = false
        launch {
            work.enqueue = { cancel() }
            try {
                finishHandover {
                    handOver().also { completed = it }
                }
            } catch (e: CancellationException) {
                propagated = true
                throw e
            }
        }.join()
        assertTrue(completed)
        assertTrue(propagated)
    }

    @Test
    fun queryAndEnqueueCancellationPropagateWithoutRetry() {
        work.query = { throw CancellationException("query") }
        assertThrows(CancellationException::class.java) { runBlocking { handOver() } }
        assertEquals(1, work.queries)
        work.query = { setOf(self) }
        work.enqueue = { throw CancellationException("enqueue") }
        assertThrows(CancellationException::class.java) { runBlocking { handOver() } }
        assertEquals(1, work.attempts)
    }
}
