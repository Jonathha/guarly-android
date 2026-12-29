package com.example.data.logs

import com.example.data.database.PingDao
import com.example.data.database.PingSampleEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PingSamplerTest {
    private class FakeDao : PingDao {
        var inserts = 0
        val saved = mutableListOf<PingSampleEntity>()
        val cutoffs = mutableListOf<Long>()
        var insertFailure: RuntimeException? = null
        var pruneFailure: RuntimeException? = null
        override suspend fun insert(sample: PingSampleEntity) {
            if (++inserts == 1) insertFailure?.let { throw it }
            saved.add(sample)
        }
        override suspend fun deleteOlderThan(before: Long): Int {
            cutoffs.add(before)
            if (cutoffs.size == 1) pruneFailure?.let { throw it }
            return 0
        }
        override fun observeAll() = emptyFlow<List<PingSampleEntity>>()
    }

    private fun sample(dao: FakeDao, count: Int): CancellationException {
        var clock = 1_000_000_000L
        var measured = 0
        return assertThrows(CancellationException::class.java) {
            runBlocking {
                PingSampler(dao).sampleLoop({ clock }, { wait ->
                    assertEquals(30_000L, wait)
                    clock += wait
                }) {
                    if (++measured > count) throw CancellationException("end")
                    13
                }
            }
        }
    }

    @Test fun failedInsertDoesNotCancelNextSampleOrRetryTheLostOne() {
        val dao = FakeDao().apply { insertFailure = IllegalStateException() }
        assertEquals("end", sample(dao, 2).message)
        assertEquals(2, dao.inserts)
        assertEquals(13, dao.saved.single().rttMs)
    }

    @Test fun failedPruneRecoversAtScheduledBoundary() {
        val dao = FakeDao().apply { pruneFailure = IllegalStateException() }
        assertEquals("end", sample(dao, 120).message)
        assertEquals(120, dao.saved.size)
        val first = 1_000_000_000L - PingSampler.RETENTION_MS
        assertEquals(listOf(first, first + 119 * 30_000L), dao.cutoffs)
    }

    @Test fun cancellationFromEitherOperationAlwaysLeavesLoop() {
        val first = FakeDao().apply { pruneFailure = CancellationException("prune") }
        assertEquals("prune", sample(first, 2).message)
        assertEquals(0, first.inserts)
        val second = FakeDao().apply { insertFailure = CancellationException("insert") }
        assertEquals("insert", sample(second, 2).message)
        assertEquals(1, second.inserts)
    }
}
