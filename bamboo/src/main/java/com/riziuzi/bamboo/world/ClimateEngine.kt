package com.riziuzi.bamboo.world

import android.content.Context
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BambooDao
import com.riziuzi.bamboo.data.ClimateRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/** The weather of a world, day by day from its first day to [today] (the last entry, when the world has started). */
data class Climate(val worldId: String, val firstDay: String, val today: LocalDate, val days: List<DayClimate>) {
    val todays: DayClimate? get() = days.lastOrNull()?.takeIf { it.day == today.toString() }
    fun on(day: String): DayClimate? = days.firstOrNull { it.day == day }
}

/** Today's date, again at every local midnight. */
object Days {
    fun flow(): Flow<LocalDate> = flow {
        while (true) {
            val now = ZonedDateTime.now()
            emit(now.toLocalDate())
            val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            delay(Duration.between(now, next).toMillis().coerceAtLeast(1_000L) + 500L)
        }
    }.distinctUntilChanged()
}

/**
 * Works out the weather from the phone's records (handbook Ch 5, 7 and 10). Settled days (two days ago and before)
 * are worked out once, one after another, and kept in the weather log; this is the catch-up after time away: after
 * a week with the app closed, the seven days are stepped through in order, exactly as if it had been open every
 * day. The last two days are worked out live from the newest records.
 */
object ClimateEngine {
    private val lock = Mutex()

    /** Days up to this many days ago are final (a block started late can still finish after midnight). */
    private const val SETTLED_DAYS = 2L

    private fun row(worldId: String, c: DayClimate, basis: String, now: Long) = ClimateRow(
        worldId = worldId,
        habitDay = c.day,
        sunVal = c.scores.sun,
        rainVal = c.scores.rain,
        coolVal = c.scores.cool,
        outcome = c.outcome(),
        stress = c.stress.encode(),
        facts = c.scores.facts.encode(),
        basis = basis,
        ruleVersion = ClimateRules.VERSION,
        evaluatedAtUtc = now,
    )

    /** A stored day back as its weather (the weather is worked out again from its scores and levels). */
    fun fromRow(r: ClimateRow): DayClimate {
        val stress = Stress.decode(r.stress)
        val scores = DayScores(r.sunVal, r.rainVal, r.coolVal, Facts.decode(r.facts))
        return DayClimate(
            r.habitDay, scores, stress,
            ClimateRules.weather(Habit.SUN, ClimateRules.band(r.sunVal), stress.cold),
            ClimateRules.weather(Habit.RAIN, ClimateRules.band(r.rainVal), stress.dry),
            ClimateRules.weather(Habit.COOL, ClimateRules.band(r.coolVal), stress.heat),
        )
    }

    /** The mornings without an alarm, as the records name a day. */
    fun away(ctx: Context): Set<String> = com.riziuzi.bamboo.morning.Morning.away(ctx).mapTo(HashSet()) { it.toString() }

    /** Marks for the days [from] to [to]: records from the day before too (a night that started then ends on [from]). */
    private suspend fun scores(ctx: Context, from: LocalDate, to: LocalDate): Map<String, DayScores> {
        val dao = BambooDb.get(ctx).dao()
        val a = from.minusDays(1).toString()
        val b = to.toString()
        val marks = ClimateMarks.of(dao.blocksBetween(a, b), dao.plannedBetween(a, b), away(ctx))
            .filter { it.day >= from.toString() && it.day <= b }
        return ClimateRules.days(marks)
    }

    /** Every day from [firstDay] to [to], worked out from scratch (no save point). */
    suspend fun compute(ctx: Context, firstDay: String, to: LocalDate): List<DayClimate> {
        val first = LocalDate.parse(firstDay)
        if (first > to) return emptyList()
        return ClimateRules.run(first, to, Stress(), scores(ctx, first, to))
    }

    /**
     * Brings the weather log up to [today] minus two days, stepping through each day not yet in it, and returns
     * the settled days. The log checks itself first: if the records behind it changed, or it has gaps, the days
     * are all worked out again.
     */
    suspend fun settle(ctx: Context, worldId: String, firstDay: String, today: LocalDate = LocalDate.now()): List<DayClimate> = lock.withLock {
        val dao = BambooDb.get(ctx).dao()
        val first = LocalDate.parse(firstDay)
        val prev = first.minusDays(1).toString()
        var rows = dao.climateDays(worldId).filter { it.habitDay >= firstDay }
        val contiguous = rows.isNotEmpty() && rows.first().habitDay == firstDay &&
            rows.withIndex().all { (i, r) -> r.habitDay == first.plusDays(i.toLong()).toString() }
        val fresh = contiguous && rows.all { it.ruleVersion == ClimateRules.VERSION } &&
            dao.climateBasis(prev, rows.last().habitDay) == rows.last().basis
        if (!fresh) rows = emptyList()

        val to = today.minusDays(SETTLED_DAYS)
        val from = rows.lastOrNull()?.let { LocalDate.parse(it.habitDay).plusDays(1) } ?: first
        if (from > to) {
            if (!fresh && dao.climateDays(worldId).isNotEmpty()) dao.clearClimate(worldId)
            return@withLock rows.map { fromRow(it) }
        }
        val start = rows.lastOrNull()?.let { Stress.decode(it.stress) } ?: Stress()
        // The check sum is read before the records: if records change while the days are worked out, the saved
        // sum is the older one, so the next check notices and works them out again (never the other way round).
        val basis = dao.climateBasis(prev, to.toString())
        val added = ClimateRules.run(from, to, start, scores(ctx, from, to))
        val now = System.currentTimeMillis()
        // Every new row carries the sum up to the newest day, so the last row always checks the whole log.
        val newRows = added.map { row(worldId, it, basis, now) }
        if (fresh) dao.putClimate(newRows) else dao.replaceClimate(worldId, newRows)
        rows.map { fromRow(it) } + added
    }

    /**
     * The weather, kept up to date: it follows the active world, the date, and the newest records. The weather
     * log is brought up to date first, then the last days are worked out live on top of it.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun flow(ctx: Context): Flow<Climate> {
        val dao = BambooDb.get(ctx).dao()
        // The world's save point being written again (new settled days, or records changed behind it) also starts
        // the weather over, so its own log checks itself again.
        val world = dao.activeWorldFlow().map { it?.let { w -> Triple(w.worldId, w.firstDay, w.checkpointAtUtc) } }.distinctUntilChanged()
        return combine(world, Days.flow()) { w, day -> w to day }.flatMapLatest { (w, today) ->
            if (w == null) emptyFlow<Climate>() else flow<Climate> {
                val (worldId, firstDay) = w
                val saved = settle(ctx, worldId, firstDay, today)
                val first = LocalDate.parse(firstDay)
                val liveFrom = saved.lastOrNull()?.let { LocalDate.parse(it.day).plusDays(1) } ?: first
                val start = saved.lastOrNull()?.stress ?: Stress()
                val q = liveFrom.minusDays(1).toString()
                emitAll(
                    combine(dao.blocksFromFlow(q), dao.plannedFromFlow(q)) { blocks, planned ->
                        val marks = ClimateMarks.of(blocks, planned, away(ctx)).filter { it.day >= liveFrom.toString() && it.day <= today.toString() }
                        val live = if (liveFrom > today) emptyList() else ClimateRules.run(liveFrom, today, start, ClimateRules.days(marks))
                        Climate(worldId, firstDay, today, saved + live)
                    },
                )
            }
        }.flowOn(Dispatchers.Default)
    }
}

/**
 * The last day the student has seen on the mountain, so that after time away the days missed can be shown once
 * (the catch-up card, two days or more). Kept on the phone only.
 */
object ClimateSeen {
    /** The practice copy of Test mode keeps its own "last seen" day. */
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(
        if (com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) "climate-test" else "climate", Context.MODE_PRIVATE,
    )

    /** Everything up to yesterday has been seen (never moves back). */
    fun markSeen(ctx: Context, today: LocalDate) {
        val y = today.minusDays(1).toString()
        val cur = prefs(ctx).getString("seenThrough", null)
        if (cur == null || y > cur) prefs(ctx).edit().putString("seenThrough", y).apply()
    }

    /** Tests: pretend the last visit was on [day] (or never, when null). */
    fun setSeenThrough(ctx: Context, day: String?) {
        prefs(ctx).edit().apply { if (day == null) remove("seenThrough") else putString("seenThrough", day) }.commit()
    }

    fun seenThrough(ctx: Context): String? = prefs(ctx).getString("seenThrough", null)
}
