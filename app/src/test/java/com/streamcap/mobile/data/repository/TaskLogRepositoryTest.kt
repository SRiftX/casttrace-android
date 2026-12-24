package com.streamcap.mobile.data.repository

import com.streamcap.mobile.data.database.TaskLogDao
import com.streamcap.mobile.data.database.TaskLogEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskLogRepositoryTest {
    @Test fun rateLimitKeepsChangedCausesAndSeparateSessions() = runBlocking {
        val dao = FakeTaskLogDao()
        val repository = TaskLogRepository(dao)

        assertTrue(repository.logIfDue(7, 11, "ERROR", "LIVE_CHECK_FAILED", "HTTP=200 marker=none elapsed=100ms", 300_000, 1_000))
        assertFalse(repository.logIfDue(7, 11, "ERROR", "LIVE_CHECK_FAILED", "HTTP=200 marker=none elapsed=900ms", 300_000, 2_000))
        assertTrue(repository.logIfDue(7, 11, "ERROR", "LIVE_CHECK_FAILED", "HTTP=200 marker=verification elapsed=900ms", 300_000, 2_100))
        assertTrue(repository.logIfDue(7, 12, "ERROR", "LIVE_CHECK_FAILED", "HTTP=200 marker=verification elapsed=900ms", 300_000, 2_200))

        assertEquals(listOf(1_000L, 2_100L, 2_200L), dao.entries.map { it.createdAt })
        assertEquals(listOf(11L, 11L, 12L), dao.entries.map { it.sessionId })
    }

    private class FakeTaskLogDao : TaskLogDao {
        val entries = mutableListOf<TaskLogEntity>()

        override fun observeRecordingEvents(): Flow<List<TaskLogEntity>> = flowOf(entries)

        override fun observeRecent(limit: Int, level: String?, roomId: Long?, keyOnly: Boolean): Flow<List<TaskLogEntity>> =
            flowOf(entries.takeLast(limit))

        override fun observeCount(level: String?, roomId: Long?, keyOnly: Boolean): Flow<Int> = flowOf(entries.size)

        override suspend fun recentForExport(limit: Int): List<TaskLogEntity> = entries.takeLast(limit)

        override fun observeLatestErrorForRoom(roomId: Long): Flow<TaskLogEntity?> =
            flowOf(entries.lastOrNull { it.roomId == roomId && it.level == "ERROR" })

        override suspend fun latestEvent(roomId: Long?, sessionId: Long?, eventType: String): TaskLogEntity? =
            entries.lastOrNull { it.roomId == roomId && it.sessionId == sessionId && it.eventType == eventType }

        override suspend fun insert(log: TaskLogEntity) {
            entries += log.copy(id = entries.size + 1L)
        }

        override suspend fun deleteBefore(before: Long) {
            entries.removeAll { it.createdAt < before }
        }
    }
}
