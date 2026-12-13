package com.ultron.studio

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class StudioAuditEvent(
    val id: String = UUID.randomUUID().toString(),
    val jobId: String,
    val channelId: String,
    val eventType: String,
    val details: String,
    val createdAtEpochMillis: Long
)

fun interface StudioAuditLog {
    suspend fun append(event: StudioAuditEvent)
}

/** Test-only audit implementation. Production Android wiring uses RoomStudioAuditLog. */
class InMemoryStudioAuditLog : StudioAuditLog {
    private val mutex = Mutex()
    private val events = mutableListOf<StudioAuditEvent>()

    override suspend fun append(event: StudioAuditEvent) = mutex.withLock {
        events += event
    }

    suspend fun all(): List<StudioAuditEvent> = mutex.withLock { events.toList() }
}
