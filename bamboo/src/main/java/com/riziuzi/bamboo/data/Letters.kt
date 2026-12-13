package com.riziuzi.bamboo.data

import org.json.JSONObject

/**
 * Outbox letters: what each change will look like when it is sent to the cloud. Kept small and flat so the
 * cloud's server functions can read them as they are.
 */
object Letters {
    const val BLOCK_STARTED = "block_started"
    const val SESSION_COMPLETED = "session_completed"
    const val BLOCK_ENDED = "block_ended"
    const val BLOCK_CANCELLED = "block_cancelled"
    const val WORLD_CREATED = "world_created"

    /** The world's seed and first day, so the cloud (Phase 4) can draw the same mountain. */
    fun worldCreated(w: WorldRow, now: Long) = OutboxRow(
        clientEventId = w.worldId,
        kind = WORLD_CREATED,
        payloadJson = JSONObject()
            .put("world_id", w.worldId)
            .put("world_seed", w.worldSeed)
            .put("first_day", w.firstDay)
            .put("island_tier", w.islandTier)
            .put("species_tier", w.speciesTier)
            .put("created_at_utc", w.createdAtUtc)
            .toString(),
        createdAtUtc = now,
    )

    /** Only sent if the block's "started" letter had already left the phone before the block was cancelled. */
    fun blockCancelled(blockId: String, now: Long) = OutboxRow(
        clientEventId = "$blockId#cancel",
        kind = BLOCK_CANCELLED,
        payloadJson = JSONObject().put("client_event_id", blockId).put("cancelled_at_utc", now).toString(),
        createdAtUtc = now,
    )

    fun blockStarted(b: BlockRow, now: Long) = OutboxRow(
        clientEventId = b.clientEventId,
        kind = BLOCK_STARTED,
        payloadJson = JSONObject()
            .put("client_event_id", b.clientEventId)
            .put("block_type", b.blockType)
            .put("habit_day_date", b.habitDay)
            .put("slot_bucket", b.slotBucket)
            .put("target_sessions", b.targetSessions)
            .put("started_at_utc", b.startedAtUtc)
            .put("timezone", b.timezone)
            .put("schema_version", b.schemaVersion)
            .put("rule_version", b.ruleVersion)
            .toString(),
        createdAtUtc = now,
    )

    fun sessionCompleted(s: SessionRow, now: Long) = OutboxRow(
        clientEventId = "${s.blockId}#${s.sessionIndex}",
        kind = SESSION_COMPLETED,
        payloadJson = JSONObject()
            .put("block_client_event_id", s.blockId)
            .put("session_index", s.sessionIndex)
            .put("subject_tag", s.subjectTag ?: JSONObject.NULL)
            .put("mood", s.mood ?: JSONObject.NULL)
            .put("camera_verified", s.cameraVerified)
            .put("response_latency_ms", s.responseLatencyMs ?: JSONObject.NULL)
            .put("completed_at_utc", s.completedAtUtc)
            .put("schema_version", s.schemaVersion)
            .put("rule_version", s.ruleVersion)
            .toString(),
        createdAtUtc = now,
    )

    fun blockEnded(b: BlockRow, now: Long) = OutboxRow(
        clientEventId = "${b.clientEventId}#end",
        kind = BLOCK_ENDED,
        payloadJson = JSONObject()
            .put("client_event_id", b.clientEventId)
            .put("status", b.status)
            .put("end_reason", b.endReason ?: JSONObject.NULL)
            .put("completed_sessions", b.completedSessions)
            .put("ended_at_utc", b.endedAtUtc ?: now)
            .put("wake_delay_seconds", b.wakeDelaySeconds ?: JSONObject.NULL)
            .put("lock_breach_count", b.lockBreachCount)
            .toString(),
        createdAtUtc = now,
    )
}
