package com.ultron.studio

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Durable owner-feedback records; these are retrieval data, never model training. */
data class StudioLearningRecord(
    val id: String = UUID.randomUUID().toString(),
    val jobId: String,
    val channelId: String,
    val topic: String,
    val eventType: String,
    val selectedHookIndex: Int,
    val createdAtEpochMillis: Long
)

fun interface StudioLearningLog {
    suspend fun append(record: StudioLearningRecord)
}

/** Test-only in-memory implementation. Android production wiring uses RoomStudioLearningLog. */
class InMemoryStudioLearningLog : StudioLearningLog {
    private val mutex = Mutex()
    private val records = mutableListOf<StudioLearningRecord>()

    override suspend fun append(record: StudioLearningRecord) = mutex.withLock {
        records += record
    }

    suspend fun all(): List<StudioLearningRecord> = mutex.withLock { records.toList() }
}
