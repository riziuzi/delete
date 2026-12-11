package com.riziuzi.bamboo.world

import android.content.Context
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.DaySession
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.data.WorldRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** The world as the Terraced Mountain draws it. [today] is today's plot number (it can pass the last plot). */
data class World(
    val worldId: String,
    val seed: Long,
    val islandTier: Int,
    val firstDay: String,
    val capacity: Int,
    val today: Int,
    /** Plots from the first day up to today (or the last plot, when the mountain is full). */
    val plots: List<Plot>,
) {
    val planted: Int get() = plots.count { it.plants.isNotEmpty() }
    val full: Boolean get() = today >= capacity
}

/**
 * Builds the world from the phone's database (handbook Ch 8: save point plus the newer log). The world is made
 * on first use with a new seed; days that can no longer change are saved into its save point, so opening the
 * mountain only reads the last two days' sessions.
 */
object WorldEngine {
    private val lock = Mutex()

    /** Days up to this many days ago are final: a block started late in the evening can still finish after midnight. */
    private const val SETTLED_DAYS = 2L

    /** The active world, made now if there is none. Its first plot is the day of the first block ever, or today. */
    suspend fun ensure(ctx: Context): WorldRow = lock.withLock { ensureLocked(ctx) }

    private suspend fun ensureLocked(ctx: Context): WorldRow {
        val dao = BambooDb.get(ctx).dao()
        dao.activeWorld()?.let { return it }
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toString()
        val first = dao.firstHabitDay()?.takeIf { it < today } ?: today
        val w = WorldRow(
            worldId = Ids.new(),
            worldSeed = WorldRules.newSeed(),
            status = "ACTIVE",
            firstDay = first,
            islandTier = 1,
            speciesTier = 1,
            checkpoint = Checkpoint.encode(Checkpoint.EMPTY),
            checkpointAtUtc = now,
            createdAtUtc = now,
        )
        dao.createWorld(w, Letters.worldCreated(w, now))
        return w
    }

    /** Saves the plants of every settled day not yet in the save point. Returns the world and its save point. */
    suspend fun settle(ctx: Context, w: WorldRow, today: LocalDate = LocalDate.now()): Pair<WorldRow, Checkpoint.Saved> = lock.withLock {
        val dao = BambooDb.get(ctx).dao()
        val stored = Checkpoint.decode(w.checkpoint)
        // The save point checks itself: if the saved days now hold a different number of sessions, read them again.
        val saved = stored.throughDay?.let { through ->
            if (dao.daySessionCount(w.firstDay, through) == stored.sessions) stored else Checkpoint.EMPTY
        } ?: stored
        val first = LocalDate.parse(w.firstDay)
        val from = saved.throughDay?.let { LocalDate.parse(it).plusDays(1) } ?: first
        val to = today.minusDays(SETTLED_DAYS)
        if (from > to && saved === stored) return@withLock w to saved
        val sessions = if (from > to) emptyList() else dao.daySessions(from.toString(), to.toString())
        val through = if (from > to) saved.throughDay else to.toString()
        val next = Checkpoint.Saved(through, saved.sessions + sessions.size, saved.plots + plotsFrom(w, sessions))
        val row = w.copy(checkpoint = Checkpoint.encode(next), checkpointAtUtc = System.currentTimeMillis())
        dao.putWorld(row)
        row to next
    }

    /** Plants per plot number from sessions, for days on this world's mountain. */
    fun plotsFrom(w: WorldRow, sessions: List<DaySession>): Map<Int, List<Plant>> {
        val first = LocalDate.parse(w.firstDay)
        val cap = WorldRules.capacity(w.islandTier)
        return sessions.groupBy { it.habitDay }.mapNotNull { (day, list) ->
            val i = WorldRules.dayIndex(first, LocalDate.parse(day))
            if (i !in 0 until cap) return@mapNotNull null
            i to WorldRules.plants(w.worldSeed, list.map { SessionMark("${it.blockId}#${it.sessionIndex}", it.completedAtUtc, it.cameraVerified) })
        }.toMap()
    }

    fun build(w: WorldRow, saved: Checkpoint.Saved, live: List<DaySession>, today: LocalDate = LocalDate.now()): World {
        val first = LocalDate.parse(w.firstDay)
        val cap = WorldRules.capacity(w.islandTier)
        val todayIndex = WorldRules.dayIndex(first, today)
        val plants = HashMap(saved.plots)
        plants.putAll(plotsFrom(w, live))
        val last = minOf(todayIndex, cap - 1)
        val plots = (0..last).map { i -> Plot(i, first.plusDays(i.toLong()).toString(), plants[i] ?: emptyList()) }
        return World(w.worldId, w.worldSeed, w.islandTier, w.firstDay, cap, todayIndex, plots)
    }

    /**
     * The world, kept up to date: it follows the active world and the newest sessions. Saving settled days changes
     * the world row, which simply starts the next pass with the new save point.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun flow(ctx: Context): Flow<World> {
        val dao = BambooDb.get(ctx).dao()
        return dao.activeWorldFlow().flatMapLatest { row ->
            if (row == null) {
                ensure(ctx)
                emptyFlow<World>()
            } else {
                flow<World> {
                    val (w, saved) = settle(ctx, row)
                    val first = LocalDate.parse(w.firstDay)
                    val liveFrom = saved.throughDay?.let { LocalDate.parse(it).plusDays(1) } ?: first
                    emitAll(dao.daySessionsFlow(liveFrom.toString()).map { build(w, saved, it) })
                }
            }
        }.flowOn(Dispatchers.Default)
    }
}
