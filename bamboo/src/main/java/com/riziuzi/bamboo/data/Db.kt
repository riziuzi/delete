package com.riziuzi.bamboo.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// The phone database (Room). Table names follow the handbook (Ch 10 Layer A, Ch 12) and the review's phone ER model.
// Every synced record carries a phone-made UUID, UTC times + the time zone, the habit day, and schema/rule versions,
// so the cloud can be added later without changing these tables.

/** A planned block for a day (the cloud copy will be expected_schedule_windows). Filled by the day planner. */
@Entity(tableName = "local_schedule_queue")
data class PlannedBlock(
    @PrimaryKey val id: String,
    val blockType: String,
    val habitDay: String,
    val slotBucket: String,
    val plannedStartUtc: Long,
    val plannedEndUtc: Long,
    val targetSessions: Int,
    val timezone: String,
    val createdAtUtc: Long,
    val uploaded: Boolean = false,
)

/**
 * One block in the student's daily plan (the Schedule screen, handbook Ch 1 and 2). The plan repeats every day;
 * each day's copy becomes a [PlannedBlock] when its time comes.
 */
@Entity(tableName = "day_plan")
data class PlanItem(
    @PrimaryKey val id: String,
    val blockType: String,
    /** Start, in minutes after local midnight. */
    val startMinute: Int,
    /** Focus: the length. Sleep and naps: the time until the wake-up alarm. */
    val minutes: Int,
    val nap: Boolean,
    val createdAtUtc: Long,
    /** Focus: the subject (a tag's name) this block is for, if one was picked. */
    val subject: String? = null,
    /** Focus: the plant this block grows (a place in PlantSpecies.all), assigned at random when it is added. */
    @ColumnInfo(defaultValue = "0") val plant: Int = 0,
    /** The days of the week it runs on, one bit each: 1 is Monday, 64 is Sunday. */
    @ColumnInfo(defaultValue = "127") val days: Int = 127,
    /** Focus: the break before this block in its session, in minutes. -1: it stands alone, also right after another one. */
    @ColumnInfo(defaultValue = "0") val brk: Int = 0,
    /** Focus: the name given to the session that begins with this block; without one it is called like the block. */
    val sname: String? = null,
    /** Focus: the minutes between two check-ins of this block. 0: as chosen in Settings. */
    @ColumnInfo(defaultValue = "0") val gap: Int = 0,
) {
    fun runsOn(day: java.time.LocalDate): Boolean = days and (1 shl (day.dayOfWeek.value - 1)) != 0
}

/**
 * A subject tag (handbook Ch 18.6). Check-in answers are filed under a tag's [name]; [color] is a palette index.
 * Archived tags leave the picker but old sessions keep their tag.
 */
@Entity(tableName = "tags")
data class TagRow(
    @PrimaryKey val id: String,
    val name: String,
    val color: Int,
    val archived: Boolean,
    val sortOrder: Int,
    val createdAtUtc: Long,
)

/** One block that ran (focus or sleep-wake). [clientEventId] is the id made on the phone when it started. */
@Entity(tableName = "schedule_blocks")
data class BlockRow(
    @PrimaryKey val clientEventId: String,
    val queueId: String?,
    val blockType: String,
    val habitDay: String,
    val slotBucket: String,
    val plannedMinutes: Int,
    val targetSessions: Int,
    val completedSessions: Int,
    val status: String,
    val endReason: String?,
    val startedAtUtc: Long,
    val endedAtUtc: Long?,
    val timezone: String,
    val sessionMs: Long,
    val wakeDelaySeconds: Int? = null,
    val lockBreachCount: Int = 0,
    val schemaVersion: Int,
    val ruleVersion: Int,
    val syncState: String = SyncState.PENDING,
    /** Focus: the plant this block grows (a place in PlantSpecies.all). One block, one plant. */
    @ColumnInfo(defaultValue = "0") val plant: Int = 0,
    /** Focus: the session title the student typed ("Chapter 4"), if any. */
    val title: String? = null,
    /**
     * Round 14 (plan A): the day's copy of a planned block this run was for, "plan item id @ day" (as
     * [PlannedBlock.id]), however it started: by itself on time ([queueId] is the same then), pulled early by hand,
     * or late (a grey lantern pulled down hours after). One planned copy can have more than one run; null for a run
     * that wasn't in the plan. When it was done is the run's own start and end, next to the plan's time.
     */
    val planRef: String? = null,
    /** Focus: how long the student had studied since the last check-in when they stopped it. -1: not kept (older blocks). */
    @ColumnInfo(defaultValue = "-1") val partMs: Long = -1L,
    /** Focus: the subject it was started with. */
    val subject: String? = null,
    /** Focus: the minutes between two check-ins. 0: a block from before rule version 4, asked every 30 minutes. */
    @ColumnInfo(defaultValue = "0") val gap: Int = 0,
    /** Focus: the minutes of its counted check-ins. -1: an older block, where the lengths of its pieces tell it. */
    @ColumnInfo(defaultValue = "-1") val kept: Int = -1,
)

/**
 * Round 14 (plan A): a change to one day's copy of the plan, for that day only: [SKIP] (swiped off the arc today),
 * [TAKEN] (done by hand today, so it doesn't start again by itself) or [KEEP] (removed from the plan today after it
 * was done, so today's sky keeps it). The plan ([PlanItem]) is every day's; these rows are only their day's, and
 * nothing in the past is ever rewritten.
 */
@Entity(tableName = "plan_day_changes", primaryKeys = ["planRef", "kind"])
data class DayChange(
    /** "plan item id @ day", as [BlockRow.planRef]. */
    val planRef: String,
    val kind: String,
    val itemId: String,
    val day: String,
    val createdAtUtc: Long,
) {
    companion object {
        const val SKIP = "SKIP"
        const val TAKEN = "TAKEN"
        const val KEEP = "KEEP"
    }
}

/** How many half hours of one subject are finished. */
data class SubjectHalves(val name: String, val n: Int)

/** One finished 30-minute session; unique by (block, session number) like the cloud table. */
@Entity(tableName = "focus_sessions", primaryKeys = ["blockId", "sessionIndex"])
data class SessionRow(
    val blockId: String,
    val sessionIndex: Int,
    val subjectTag: String?,
    val heardText: String?,
    val cameraVerified: Boolean = false,
    val responseLatencyMs: Int?,
    /** Mood heard in the answer (Utho's scale): 0 great, 1 good, 2 okay, 3 tired, 4 bad. Null if none was said. */
    val mood: Int? = null,
    /** The student tapped or fixed the subject, so it can teach the subject guesser. */
    @ColumnInfo(defaultValue = "0") val subjectConfirmed: Boolean = false,
    val coinsAwarded: Int,
    val completedAtUtc: Long,
    val schemaVersion: Int,
    val ruleVersion: Int,
    val syncState: String = SyncState.PENDING,
    /** The minutes this check-in counts for. 0: an older one, where its place in the block tells it. */
    @ColumnInfo(defaultValue = "0") val minutes: Int = 0,
    /** Nobody was asked, so it earned half the coins. */
    @ColumnInfo(defaultValue = "0") val half: Boolean = false,
)

/**
 * The student's world (handbook Ch 4, 6, 8): the seed that draws the same mountain every time, the day of its
 * first plot, its tiers, and its save point ([checkpoint], the plots of days that can no longer change).
 * One active world for now; co-op worlds (Ch 12) will add members later.
 */
@Entity(tableName = "world")
data class WorldRow(
    @PrimaryKey val worldId: String,
    val worldSeed: Long,
    /** ACTIVE, or DESTROYED once a new world replaces it (Ch 4). */
    val status: String,
    /** The habit day of plot 1. */
    val firstDay: String,
    val islandTier: Int,
    val speciesTier: Int,
    val checkpoint: String,
    val checkpointAtUtc: Long,
    val createdAtUtc: Long,
)

/** A finished session with its block's habit day: what a plot on the mountain is made from. */
data class DaySession(
    val habitDay: String,
    val blockId: String,
    val sessionIndex: Int,
    val completedAtUtc: Long,
    val cameraVerified: Boolean,
)

/** The block running right now (one row at most). */
@Entity(tableName = "local_active_sessions")
data class ActiveRow(
    @PrimaryKey val slot: Int = 1,
    val blockId: String,
    val sessionIndex: Int,
    val sessionEndsAtUtc: Long,
    val awaitingVoiceReply: Boolean,
    val askedAtUtc: Long? = null,
)

/** Alarms set with Android (so they can be cancelled or restored). */
@Entity(tableName = "local_alarm_state")
data class AlarmRow(
    @PrimaryKey val requestCode: Int,
    val blockId: String?,
    val queueId: String?,
    val fireAtUtc: Long,
    val kind: String,
)

/**
 * One day of a world's weather (handbook Ch 5 and 14, climate_ledger): the day's sun, rain and cool scores (null
 * when nothing was planned for that habit), the weather they brought, and how far each disaster had grown after
 * it. Only settled days are kept here (the save point of the weather); the last two days are worked out live.
 * Shown as the phone's own view until the server confirms it ([confirmed], after the cloud is added).
 */
@Entity(tableName = "daily_climate_log", primaryKeys = ["worldId", "habitDay"])
data class ClimateRow(
    val worldId: String,
    val habitDay: String,
    val sunVal: Double?,
    val rainVal: Double?,
    val coolVal: Double?,
    /** The weather for sun, rain and cool, e.g. "SUNNY,DROUGHT,COOL_NIGHT" (climate_outcome). */
    val outcome: String,
    /** Disaster levels after this day: cold, dry, heat (0 to 3). */
    val stress: String,
    /** What the day was worked out from (wake-ups, sessions, nights), for the notes under the weather. */
    val facts: String,
    /** A short sum of the records up to this day; when it changes, the days are worked out again. */
    val basis: String,
    val ruleVersion: Int,
    val evaluatedAtUtc: Long,
    val confirmed: Boolean = false,
)

/** A coin change. [confirmed] becomes true once the server agrees (after the cloud is added). */
@Entity(tableName = "coin_entries")
data class CoinRow(
    @PrimaryKey val id: String,
    val amount: Int,
    val reason: String,
    val refId: String?,
    val habitDay: String,
    val createdAtUtc: Long,
    val ruleVersion: Int,
    val confirmed: Boolean = false,
)

/** Changes waiting to be sent to the cloud. Filled from day one; nothing is sent until the cloud exists. */
@Entity(tableName = "outbox_sync_queue")
data class OutboxRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientEventId: String,
    val kind: String,
    val payloadJson: String,
    val attempts: Int = 0,
    val nextRetryAtUtc: Long = 0,
    val createdAtUtc: Long,
)

object SyncState {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
}

/** Focus minutes and sessions for one day, for the Stats screen. */
data class DayTotal(val habitDay: String, val sessions: Int, val blocks: Int)

@Dao
abstract class BambooDao {
    // Blocks
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertBlock(b: BlockRow): Long

    @Update
    abstract suspend fun updateBlock(b: BlockRow)

    @Query("SELECT * FROM schedule_blocks WHERE clientEventId = :id")
    abstract suspend fun block(id: String): BlockRow?

    @Query("SELECT * FROM schedule_blocks WHERE clientEventId = :id")
    abstract fun blockFlow(id: String): Flow<BlockRow?>

    @Query("SELECT * FROM schedule_blocks WHERE status = 'IN_PROGRESS' ORDER BY startedAtUtc DESC LIMIT 1")
    abstract suspend fun runningBlock(): BlockRow?

    @Query("SELECT * FROM schedule_blocks WHERE status = 'IN_PROGRESS' AND blockType = :type ORDER BY startedAtUtc DESC LIMIT 1")
    abstract suspend fun runningBlockOf(type: String): BlockRow?

    @Query("SELECT * FROM schedule_blocks WHERE habitDay = :day ORDER BY startedAtUtc")
    abstract fun blocksOn(day: String): Flow<List<BlockRow>>

    /** The latest run for a day's copy of a planned block ("item @ day"), if it ran at all. */
    @Query("SELECT * FROM schedule_blocks WHERE planRef = :ref AND status != 'MISSED' ORDER BY startedAtUtc DESC LIMIT 1")
    abstract suspend fun runForPlan(ref: String): BlockRow?

    /** Every run for a day's copy of a planned block, in order: one that was continued has more than one. */
    @Query("SELECT * FROM schedule_blocks WHERE planRef = :ref ORDER BY startedAtUtc")
    abstract suspend fun runsForPlan(ref: String): List<BlockRow>

    /** Links an older run to the planned copy it was for (only if it has no link yet). */
    @Query("UPDATE schedule_blocks SET planRef = :ref WHERE clientEventId = :id AND planRef IS NULL")
    abstract suspend fun linkPlan(id: String, ref: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putDayChange(c: DayChange)

    @Query("DELETE FROM plan_day_changes WHERE planRef = :ref AND kind = :kind")
    abstract suspend fun dropDayChange(ref: String, kind: String)

    @Query("SELECT * FROM plan_day_changes WHERE day = :day")
    abstract suspend fun dayChanges(day: String): List<DayChange>

    @Query("SELECT * FROM plan_day_changes WHERE day >= :fromDay AND day <= :toDay")
    abstract suspend fun dayChangesBetween(fromDay: String, toDay: String): List<DayChange>

    @Query("SELECT * FROM schedule_blocks WHERE habitDay >= :fromDay ORDER BY startedAtUtc")
    abstract fun blocksSince(fromDay: String): Flow<List<BlockRow>>

    /** The running block if there is one, else the one that ended last. */
    @Query("SELECT * FROM schedule_blocks ORDER BY (status = 'IN_PROGRESS') DESC, COALESCE(endedAtUtc, startedAtUtc) DESC LIMIT 1")
    abstract fun latestBlock(): Flow<BlockRow?>

    // Sessions
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertSession(s: SessionRow): Long

    @Query("SELECT * FROM focus_sessions WHERE blockId = :blockId ORDER BY sessionIndex")
    abstract suspend fun sessionsOf(blockId: String): List<SessionRow>

    @Query("SELECT * FROM focus_sessions WHERE blockId = :blockId ORDER BY sessionIndex")
    abstract fun sessionsOfFlow(blockId: String): Flow<List<SessionRow>>

    @Query(
        "SELECT s.* FROM focus_sessions s JOIN schedule_blocks b ON b.clientEventId = s.blockId " +
            "WHERE b.habitDay >= :fromDay ORDER BY s.completedAtUtc"
    )
    abstract fun sessionsSince(fromDay: String): Flow<List<SessionRow>>

    /** All finished half hours of every subject, since the first day. */
    @Query("SELECT subjectTag AS name, COUNT(*) AS n FROM focus_sessions WHERE subjectTag IS NOT NULL GROUP BY subjectTag")
    abstract suspend fun halvesBySubject(): List<SubjectHalves>

    /** Answers whose subject the student confirmed or fixed, newest first (they teach the subject guesser). */
    @Query("SELECT * FROM focus_sessions WHERE subjectConfirmed = 1 AND subjectTag IS NOT NULL ORDER BY completedAtUtc DESC LIMIT 600")
    abstract suspend fun confirmedSessions(): List<SessionRow>

    // The running block
    @Upsert
    abstract suspend fun setActive(a: ActiveRow)

    @Query("SELECT * FROM local_active_sessions WHERE slot = 1")
    abstract suspend fun active(): ActiveRow?

    @Query("SELECT * FROM local_active_sessions WHERE slot = 1")
    abstract fun activeFlow(): Flow<ActiveRow?>

    @Query("DELETE FROM local_active_sessions")
    abstract suspend fun clearActive()

    // Alarms
    @Upsert
    abstract suspend fun putAlarm(a: AlarmRow)

    @Query("DELETE FROM local_alarm_state WHERE requestCode = :code")
    abstract suspend fun dropAlarm(code: Int)

    // Coins
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertCoin(c: CoinRow): Long

    @Query("SELECT COALESCE(SUM(amount), 0) FROM coin_entries")
    abstract fun coinBalance(): Flow<Int>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM coin_entries")
    abstract suspend fun coinsNow(): Int

    /** Focus blocks finished in full (the first one earns the Fiddlehead Fern). */
    @Query("SELECT COUNT(*) FROM schedule_blocks WHERE blockType = 'FOCUS' AND status = 'COMPLETED'")
    abstract suspend fun completedFocusCount(): Int

    @Query("SELECT * FROM coin_entries ORDER BY createdAtUtc DESC LIMIT :limit")
    abstract fun recentCoins(limit: Int): Flow<List<CoinRow>>

    // Outbox
    @Insert
    abstract suspend fun enqueue(o: OutboxRow): Long

    @Query("SELECT COUNT(*) FROM outbox_sync_queue")
    abstract suspend fun outboxCount(): Int

    @Query("SELECT * FROM outbox_sync_queue ORDER BY id")
    abstract suspend fun outbox(): List<OutboxRow>

    // Planner
    @Upsert
    abstract suspend fun putPlanned(p: PlannedBlock)

    @Query("SELECT * FROM local_schedule_queue WHERE habitDay = :day ORDER BY plannedStartUtc")
    abstract fun plannedOn(day: String): Flow<List<PlannedBlock>>

    @Query("SELECT * FROM local_schedule_queue WHERE id = :id")
    abstract suspend fun planned(id: String): PlannedBlock?

    // ---- the daily plan (Schedule screen) ----
    @Query("SELECT * FROM day_plan ORDER BY startMinute")
    abstract fun planFlow(): Flow<List<PlanItem>>

    @Query("SELECT * FROM day_plan ORDER BY startMinute")
    abstract suspend fun plan(): List<PlanItem>

    @Query("SELECT * FROM day_plan WHERE id = :id")
    abstract suspend fun planItem(id: String): PlanItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putPlanItem(p: PlanItem)

    @Query("DELETE FROM day_plan WHERE id = :id")
    abstract suspend fun dropPlanItem(id: String)

    // ---- subject tags (Tags sheet) ----
    @Query("SELECT * FROM tags WHERE archived = 0 ORDER BY sortOrder, createdAtUtc")
    abstract fun tagsFlow(): Flow<List<TagRow>>

    @Query("SELECT * FROM tags WHERE archived = 0 ORDER BY sortOrder, createdAtUtc")
    abstract suspend fun activeTags(): List<TagRow>

    @Query("SELECT * FROM tags")
    abstract suspend fun allTags(): List<TagRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putTag(t: TagRow)

    /** A renamed tag keeps its history: old sessions move to the new name. */
    @Query("UPDATE focus_sessions SET subjectTag = :newName WHERE subjectTag = :oldName")
    abstract suspend fun renameSessionsTag(oldName: String, newName: String)

    @Query("DELETE FROM schedule_blocks WHERE clientEventId = :id")
    abstract suspend fun deleteBlock(id: String)

    @Query("DELETE FROM outbox_sync_queue WHERE clientEventId = :id AND kind = :kind")
    abstract suspend fun dropLetter(id: String, kind: String): Int

    /** Test blocks that are over: by their mark, and those of older versions by their name and their short half hour. */
    @Query("SELECT clientEventId FROM schedule_blocks WHERE status != 'IN_PROGRESS' AND (clientEventId LIKE 'tried-%' OR (title = '1-minute test' AND sessionMs < 1800000))")
    abstract suspend fun finishedTests(): List<String>

    /** Somebody is in the photo of this check-in. The answer may have been saved a moment before. */
    @Query("UPDATE focus_sessions SET cameraVerified = 1 WHERE blockId = :id AND sessionIndex = :index")
    abstract suspend fun markSeen(id: String, index: Int)

    @Query("DELETE FROM focus_sessions WHERE blockId = :id")
    abstract suspend fun dropSessionsOf(id: String)

    @Query("DELETE FROM coin_entries WHERE refId LIKE :id || '#%'")
    abstract suspend fun dropCoinsOf(id: String)

    /** The one-minute test block (side panel › Test) once its result is closed: it, its check-in and its coins go. */
    @Transaction
    open suspend fun dropTestBlock(id: String) {
        dropSessionsOf(id)
        dropCoinsOf(id)
        deleteBlock(id)
    }

    /**
     * A block cancelled in its grace seconds: the block, its running state and its waiting "started" letter go,
     * all at once. If that letter was already sent, a "cancelled" letter tells the cloud instead.
     */
    @Transaction
    open suspend fun discardBlock(id: String, now: Long) {
        deleteBlock(id)
        clearActive()
        if (dropLetter(id, Letters.BLOCK_STARTED) == 0) enqueue(Letters.blockCancelled(id, now))
    }

    // ---- the world (Terraced Mountain) ----
    @Query("SELECT * FROM world WHERE status = 'ACTIVE' ORDER BY createdAtUtc DESC LIMIT 1")
    abstract suspend fun activeWorld(): WorldRow?

    @Query("SELECT * FROM world WHERE status = 'ACTIVE' ORDER BY createdAtUtc DESC LIMIT 1")
    abstract fun activeWorldFlow(): Flow<WorldRow?>

    @Upsert
    abstract suspend fun putWorld(w: WorldRow)

    @Query("UPDATE world SET status = 'DESTROYED' WHERE status = 'ACTIVE'")
    abstract suspend fun retireWorlds()

    @Query("SELECT MIN(habitDay) FROM schedule_blocks")
    abstract suspend fun firstHabitDay(): String?

    @Query(
        "SELECT b.habitDay AS habitDay, s.blockId AS blockId, s.sessionIndex AS sessionIndex, " +
            "s.completedAtUtc AS completedAtUtc, s.cameraVerified AS cameraVerified " +
            "FROM focus_sessions s JOIN schedule_blocks b ON b.clientEventId = s.blockId " +
            "WHERE b.habitDay >= :fromDay AND b.habitDay <= :toDay ORDER BY s.completedAtUtc"
    )
    abstract suspend fun daySessions(fromDay: String, toDay: String): List<DaySession>

    @Query(
        "SELECT COUNT(*) FROM focus_sessions s JOIN schedule_blocks b ON b.clientEventId = s.blockId " +
            "WHERE b.habitDay >= :fromDay AND b.habitDay <= :toDay"
    )
    abstract suspend fun daySessionCount(fromDay: String, toDay: String): Int

    @Query(
        "SELECT b.habitDay AS habitDay, s.blockId AS blockId, s.sessionIndex AS sessionIndex, " +
            "s.completedAtUtc AS completedAtUtc, s.cameraVerified AS cameraVerified " +
            "FROM focus_sessions s JOIN schedule_blocks b ON b.clientEventId = s.blockId " +
            "WHERE b.habitDay >= :fromDay ORDER BY s.completedAtUtc"
    )
    abstract fun daySessionsFlow(fromDay: String): Flow<List<DaySession>>

    // ---- the weather (habit-to-climate) ----
    @Query("SELECT * FROM schedule_blocks WHERE habitDay >= :fromDay AND habitDay <= :toDay")
    abstract suspend fun blocksBetween(fromDay: String, toDay: String): List<BlockRow>

    @Query("SELECT * FROM schedule_blocks WHERE habitDay >= :fromDay")
    abstract fun blocksFromFlow(fromDay: String): Flow<List<BlockRow>>

    @Query("SELECT * FROM local_schedule_queue WHERE habitDay >= :fromDay AND habitDay <= :toDay")
    abstract suspend fun plannedBetween(fromDay: String, toDay: String): List<PlannedBlock>

    @Query("SELECT * FROM local_schedule_queue WHERE habitDay >= :fromDay")
    abstract fun plannedFromFlow(fromDay: String): Flow<List<PlannedBlock>>

    /** A short sum of the finished blocks and planned blocks between two days: it changes when any of them changes. */
    @Query(
        "SELECT (SELECT COUNT(*) || ';' || IFNULL(SUM(completedSessions), 0) || ';' || IFNULL(SUM(lockBreachCount), 0) || ';' || " +
            "IFNULL(SUM(endedAtUtc), 0) || ';' || IFNULL(SUM(sessionMs), 0) FROM schedule_blocks " +
            "WHERE habitDay >= :fromDay AND habitDay <= :toDay AND status != 'IN_PROGRESS') || '|' || " +
            "(SELECT COUNT(*) FROM local_schedule_queue WHERE habitDay >= :fromDay AND habitDay <= :toDay)"
    )
    abstract suspend fun climateBasis(fromDay: String, toDay: String): String

    @Query("SELECT * FROM daily_climate_log WHERE worldId = :worldId ORDER BY habitDay")
    abstract suspend fun climateDays(worldId: String): List<ClimateRow>

    @Query("SELECT * FROM daily_climate_log WHERE worldId = :worldId ORDER BY habitDay")
    abstract fun climateDaysFlow(worldId: String): Flow<List<ClimateRow>>

    @Upsert
    abstract suspend fun putClimate(rows: List<ClimateRow>)

    @Query("DELETE FROM daily_climate_log WHERE worldId = :worldId")
    abstract suspend fun clearClimate(worldId: String)

    // ---- Test mode (the practice copy only) ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertBlocks(b: List<BlockRow>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertSessions(s: List<SessionRow>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertCoins(c: List<CoinRow>)

    /** Made-up records, all or nothing. */
    @Transaction
    open suspend fun insertMade(blocks: List<BlockRow>, sessions: List<SessionRow>, coins: List<CoinRow>) {
        insertBlocks(blocks)
        insertSessions(sessions)
        insertCoins(coins)
    }

    @Query("SELECT COUNT(*) FROM focus_sessions")
    abstract fun sessionCount(): Flow<Int>

    @Query("DELETE FROM schedule_blocks")
    abstract suspend fun wipe_schedule_blocks()

    @Query("DELETE FROM focus_sessions")
    abstract suspend fun wipe_focus_sessions()

    @Query("DELETE FROM local_active_sessions")
    abstract suspend fun wipe_local_active_sessions()

    @Query("DELETE FROM local_schedule_queue")
    abstract suspend fun wipe_local_schedule_queue()

    @Query("DELETE FROM day_plan")
    abstract suspend fun wipe_day_plan()

    @Query("DELETE FROM tags")
    abstract suspend fun wipe_tags()

    @Query("DELETE FROM local_alarm_state")
    abstract suspend fun wipe_local_alarm_state()

    @Query("DELETE FROM daily_climate_log")
    abstract suspend fun wipe_daily_climate_log()

    @Query("DELETE FROM coin_entries")
    abstract suspend fun wipe_coin_entries()

    @Query("DELETE FROM outbox_sync_queue")
    abstract suspend fun wipe_outbox_sync_queue()

    @Query("DELETE FROM world")
    abstract suspend fun wipe_world()

    /**
     * Empties the practice copy and puts in [world], [plan] and [tags], in one step: screens never see it without
     * a world (which would make them create a new one).
     */
    @Transaction
    open suspend fun resetCopy(world: WorldRow, plan: List<PlanItem>, tags: List<TagRow>) {
        wipe_schedule_blocks()
        wipe_focus_sessions()
        wipe_local_active_sessions()
        wipe_local_schedule_queue()
        wipe_day_plan()
        wipe_tags()
        wipe_local_alarm_state()
        wipe_daily_climate_log()
        wipe_coin_entries()
        wipe_outbox_sync_queue()
        wipe_world()
        putWorld(world)
        plan.forEach { putPlanItem(it) }
        tags.forEach { putTag(it) }
    }


    @Query(
        "UPDATE schedule_blocks SET habitDay = date(habitDay, :offset), startedAtUtc = startedAtUtc - :ms, " +
            "endedAtUtc = endedAtUtc - :ms"
    )
    abstract suspend fun shiftBlocks(offset: String, ms: Long)

    @Query("UPDATE focus_sessions SET completedAtUtc = completedAtUtc - :ms")
    abstract suspend fun shiftSessions(ms: Long)

    @Query("UPDATE coin_entries SET habitDay = date(habitDay, :offset), createdAtUtc = createdAtUtc - :ms")
    abstract suspend fun shiftCoins(offset: String, ms: Long)

    @Query(
        "UPDATE local_schedule_queue SET habitDay = date(habitDay, :offset), plannedStartUtc = plannedStartUtc - :ms, " +
            "plannedEndUtc = plannedEndUtc - :ms"
    )
    abstract suspend fun shiftPlanned(offset: String, ms: Long)

    @Query("UPDATE world SET firstDay = date(firstDay, :offset), checkpoint = :checkpoint")
    abstract suspend fun shiftWorlds(offset: String, checkpoint: String)

    @Query("DELETE FROM daily_climate_log")
    abstract suspend fun clearAllClimate()

    /** Marks the world as changed (its save point read again), so the mountain and the weather are worked out afresh. */
    @Query("UPDATE world SET checkpoint = :checkpoint, checkpointAtUtc = :now")
    abstract suspend fun touchWorlds(checkpoint: String, now: Long)

    /**
     * Moves every record [days] days into the past, so that [days] days have gone by (Test mode only). The
     * world's save point and the weather log are worked out again from the moved records.
     */
    @Transaction
    open suspend fun shiftAll(days: Int, emptyCheckpoint: String) {
        val offset = "-$days days"
        val ms = days * 86_400_000L
        shiftBlocks(offset, ms)
        shiftSessions(ms)
        shiftCoins(offset, ms)
        shiftPlanned(offset, ms)
        shiftWorlds(offset, emptyCheckpoint)
        clearAllClimate()
    }

    // Tests: clear records so a test day holds only what the test wrote.
    @Query("DELETE FROM schedule_blocks WHERE clientEventId LIKE :prefix || '%'")
    abstract suspend fun deleteBlocksLike(prefix: String)

    @Query("DELETE FROM local_schedule_queue WHERE id LIKE :prefix || '%'")
    abstract suspend fun deletePlannedLike(prefix: String)

    @Query("DELETE FROM schedule_blocks WHERE habitDay >= :fromDay AND status != 'IN_PROGRESS'")
    abstract suspend fun deleteFinishedBlocksFrom(fromDay: String)

    @Query("DELETE FROM local_schedule_queue WHERE habitDay >= :fromDay")
    abstract suspend fun deletePlannedFrom(fromDay: String)

    /** Puts [rows] in place of all of a world's weather days, in one step. */
    @Transaction
    open suspend fun replaceClimate(worldId: String, rows: List<ClimateRow>) {
        clearClimate(worldId)
        putClimate(rows)
    }

    /** Puts [w] in place of the active world, in one step (tests, and later a bought new world). */
    @Transaction
    open suspend fun replaceWorld(w: WorldRow) {
        retireWorlds()
        putWorld(w)
    }

    @Query("DELETE FROM focus_sessions WHERE blockId = :blockId")
    abstract suspend fun deleteSessions(blockId: String)

    /** A new world and its outbox letter, together. */
    @Transaction
    open suspend fun createWorld(w: WorldRow, letter: OutboxRow) {
        putWorld(w)
        enqueue(letter)
    }

    /** One write for a finished session: the session, its coins and both outbox letters, all or nothing. */
    @Transaction
    open suspend fun recordSession(s: SessionRow, coin: CoinRow?, block: BlockRow, letters: List<OutboxRow>): Boolean {
        val inserted = insertSession(s) != -1L
        if (!inserted) return false // already recorded (a repeat): change nothing
        if (coin != null) insertCoin(coin)
        updateBlock(block)
        letters.forEach { enqueue(it) }
        return true
    }
}

@Database(
    entities = [
        PlannedBlock::class, PlanItem::class, TagRow::class, BlockRow::class, SessionRow::class, ActiveRow::class,
        AlarmRow::class, ClimateRow::class, CoinRow::class, OutboxRow::class, WorldRow::class, DayChange::class,
    ],
    version = 10,
    exportSchema = false,
)
abstract class BambooDb : RoomDatabase() {
    abstract fun dao(): BambooDao

    /** Build 6: the check-in keeps the mood it heard and whether the student confirmed the subject. */
    private object MIGRATION_1_2 : androidx.room.migration.Migration(1, 2) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE focus_sessions ADD COLUMN mood INTEGER")
            db.execSQL("ALTER TABLE focus_sessions ADD COLUMN subjectConfirmed INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** Build 9: subject tags (Tags sheet). */
    private object MIGRATION_3_4 : androidx.room.migration.Migration(3, 4) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tags` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` INTEGER NOT NULL, " +
                    "`archived` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAtUtc` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
        }
    }

    /** Build 8: the daily plan behind the Schedule screen. */
    private object MIGRATION_2_3 : androidx.room.migration.Migration(2, 3) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `day_plan` (`id` TEXT NOT NULL, `blockType` TEXT NOT NULL, " +
                    "`startMinute` INTEGER NOT NULL, `minutes` INTEGER NOT NULL, `nap` INTEGER NOT NULL, " +
                    "`createdAtUtc` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
        }
    }

    /** Build 17: the world (seed, first day, tiers and save point) for the Terraced Mountain. */
    private object MIGRATION_4_5 : androidx.room.migration.Migration(4, 5) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `world` (`worldId` TEXT NOT NULL, `worldSeed` INTEGER NOT NULL, " +
                    "`status` TEXT NOT NULL, `firstDay` TEXT NOT NULL, `islandTier` INTEGER NOT NULL, " +
                    "`speciesTier` INTEGER NOT NULL, `checkpoint` TEXT NOT NULL, `checkpointAtUtc` INTEGER NOT NULL, " +
                    "`createdAtUtc` INTEGER NOT NULL, PRIMARY KEY(`worldId`))",
            )
        }
    }

    /** Build 21: the weather log, made again with its world, outcome and save-point columns (it was never written before). */
    private object MIGRATION_5_6 : androidx.room.migration.Migration(5, 6) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS `daily_climate_log`")
            db.execSQL(CLIMATE_TABLE_SQL)
        }
    }

    /** Final home: a planned focus block has a subject and a plant; a block keeps its plant and title. */
    private object MIGRATION_6_7 : androidx.room.migration.Migration(6, 7) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE day_plan ADD COLUMN subject TEXT")
            db.execSQL("ALTER TABLE day_plan ADD COLUMN plant INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE schedule_blocks ADD COLUMN plant INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE schedule_blocks ADD COLUMN title TEXT")
        }
    }

    /**
     * Round 14 (plan A): a run says which day's planned copy it was for (planRef; the ones started by themselves
     * already said it in queueId), and one day's changes to the plan get their own table.
     */
    private object MIGRATION_7_8 : androidx.room.migration.Migration(7, 8) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE schedule_blocks ADD COLUMN planRef TEXT")
            db.execSQL("UPDATE schedule_blocks SET planRef = queueId WHERE queueId IS NOT NULL")
            db.execSQL(DAY_CHANGES_TABLE_SQL)
        }
    }

    /** Build 92: the minutes between two check-ins, and the minutes that count. */
    private object MIGRATION_9_10 : androidx.room.migration.Migration(9, 10) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE day_plan ADD COLUMN gap INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE schedule_blocks ADD COLUMN gap INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE schedule_blocks ADD COLUMN kept INTEGER NOT NULL DEFAULT -1")
            db.execSQL("ALTER TABLE focus_sessions ADD COLUMN minutes INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE focus_sessions ADD COLUMN half INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** Build 88: weekdays, sessions and their breaks in the plan; a run keeps its subject and its last, stopped minutes. */
    private object MIGRATION_8_9 : androidx.room.migration.Migration(8, 9) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE day_plan ADD COLUMN days INTEGER NOT NULL DEFAULT 127")
            db.execSQL("ALTER TABLE day_plan ADD COLUMN brk INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE day_plan ADD COLUMN sname TEXT")
            db.execSQL("ALTER TABLE schedule_blocks ADD COLUMN partMs INTEGER NOT NULL DEFAULT -1")
            db.execSQL("ALTER TABLE schedule_blocks ADD COLUMN subject TEXT")
        }
    }

    companion object {
        @Volatile private var instance: BambooDb? = null

        /** One day's changes to the plan, as Room makes the table. */
        const val DAY_CHANGES_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS `plan_day_changes` (`planRef` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`itemId` TEXT NOT NULL, `day` TEXT NOT NULL, `createdAtUtc` INTEGER NOT NULL, PRIMARY KEY(`planRef`, `kind`))"

        /** The weather table as Room makes it (a test checks the two stay the same). */
        const val CLIMATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS `daily_climate_log` (`worldId` TEXT NOT NULL, `habitDay` TEXT NOT NULL, " +
                "`sunVal` REAL, `rainVal` REAL, `coolVal` REAL, `outcome` TEXT NOT NULL, `stress` TEXT NOT NULL, " +
                "`facts` TEXT NOT NULL, `basis` TEXT NOT NULL, `ruleVersion` INTEGER NOT NULL, " +
                "`evaluatedAtUtc` INTEGER NOT NULL, `confirmed` INTEGER NOT NULL, PRIMARY KEY(`worldId`, `habitDay`))"

        /** The real database. */
        const val REAL_FILE = "bamboo.db"

        /** The practice copy used while Test mode is on (the Test screen); the real database is never touched then. */
        const val TEST_FILE = "bamboo-test.db"

        @Volatile private var test: BambooDb? = null

        /** The database in use: the practice copy while Test mode is on, else the real one. */
        fun get(ctx: Context): BambooDb = if (com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) testDb(ctx) else realDb(ctx)

        fun realDb(ctx: Context): BambooDb = instance ?: synchronized(this) {
            instance ?: open(ctx, REAL_FILE).also { instance = it }
        }

        fun testDb(ctx: Context): BambooDb = test ?: synchronized(this) {
            test ?: open(ctx, TEST_FILE).also { test = it }
        }

        /** Closes the practice copy (only while Test mode is off), so its file can be replaced. */
        fun closeTest() = synchronized(this) {
            test?.close()
            test = null
        }

        /**
         * Tests only: forgets both databases, so the next test opens its own (Robolectric closes them between tests).
         * [close] false leaves them open, for when reads started by an earlier test may still be finishing.
         */
        @androidx.annotation.VisibleForTesting
        internal fun forgetAll(close: Boolean = true) = synchronized(this) {
            if (close) {
                runCatching { instance?.close() }
                runCatching { test?.close() }
            }
            instance = null
            test = null
        }

        private fun open(ctx: Context, file: String): BambooDb =
            Room.databaseBuilder(ctx.applicationContext, BambooDb::class.java, file)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                .build()
    }
}
