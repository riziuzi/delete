package com.riziuzi.bamboo.sandbox

import android.content.Context
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.CoinRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.data.TagRow
import com.riziuzi.bamboo.data.WorldRow
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.LocalFirst
import com.riziuzi.bamboo.world.Checkpoint
import com.riziuzi.bamboo.world.ClimateSeen
import com.riziuzi.bamboo.world.WorldRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Test mode: a practice copy of the app's database (its own file) for trying out future days, wake-ups, focus
 * sessions and nights, and watching the Mountain, the weather, Habit Analytics and coins react. While it is on,
 * every screen reads and writes the practice copy; the real database is never touched, and the plan's alarms are
 * off. Switching needs no block to be running, and the screen is rebuilt after it.
 */
object Sandbox {
    private const val WORLD_ID = "test-copy"

    @Volatile private var on: Boolean? = null

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("sandbox", Context.MODE_PRIVATE)

    fun isOn(ctx: Context): Boolean = on ?: prefs(ctx).getBoolean("on", false).also { on = it }

    /** True when a practice copy file exists (it can be opened again). */
    fun hasCopy(ctx: Context): Boolean = ctx.getDatabasePath(BambooDb.TEST_FILE).exists()

    /** The habit settings last used on the Test screen. */
    fun habits(ctx: Context): Habits = Habits.decode(prefs(ctx).getString("habits", null))

    fun saveHabits(ctx: Context, h: Habits) = prefs(ctx).edit().putString("habits", h.encode()).apply()

    /** The practice copy's own world seed, kept across new histories so only the habits change the picture. */
    private fun seed(ctx: Context): Long {
        val p = prefs(ctx)
        if (!p.contains("seed")) p.edit().putLong("seed", WorldRules.newSeed()).commit()
        return p.getLong("seed", 1L)
    }

    /** Why switching is not possible right now, or null when it is. */
    suspend fun blockedReason(ctx: Context): String? {
        val b = BambooDb.get(ctx).dao().runningBlock() ?: return null
        val what = if (b.blockType == "SLEEP_WAKE") "sleep" else "focus block"
        return "A $what is running. End it first, then switch."
    }

    /** Switches Test mode on or off. Callers rebuild the screen afterwards. */
    private suspend fun setOn(ctx: Context, value: Boolean) {
        LocalFirst.reset()
        prefs(ctx).edit().putBoolean("on", value).commit()
        on = value
        // Test mode keeps the plan's alarms off; back on real data they are set again.
        DayPlan.reschedule(ctx)
    }

    /** Opens the practice copy as it was left. */
    suspend fun resume(ctx: Context) = withContext(Dispatchers.IO) { setOn(ctx, true) }

    /** A new practice copy with an empty mountain (day 1 today), the starter plan and the subject tags. */
    suspend fun startEmpty(ctx: Context) = withContext(Dispatchers.IO) {
        deleteCopy(ctx)
        setOn(ctx, true)
        fresh(ctx, LocalDate.now())
    }

    /** A new practice copy made from the real data as it is now, to see where it goes from here. */
    suspend fun startFromReal(ctx: Context) = withContext(Dispatchers.IO) {
        deleteCopy(ctx)
        val real = BambooDb.realDb(ctx)
        real.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        ctx.getDatabasePath(BambooDb.REAL_FILE).copyTo(ctx.getDatabasePath(BambooDb.TEST_FILE), overwrite = true)
        val seen = ClimateSeen.seenThrough(ctx)
        setOn(ctx, true)
        ClimateSeen.setSeenThrough(ctx, seen)
    }

    /** Back to the real data. */
    suspend fun leave(ctx: Context) = withContext(Dispatchers.IO) { setOn(ctx, false) }

    private fun deleteCopy(ctx: Context) {
        BambooDb.closeTest()
        val f = ctx.getDatabasePath(BambooDb.TEST_FILE)
        listOf("", "-wal", "-shm", "-journal").forEach { File(f.path + it).delete() }
    }

    /** Empties the practice copy and puts in the starter plan, the tags and a world whose day 1 is [firstDay]. */
    private suspend fun fresh(ctx: Context, firstDay: LocalDate) {
        val dao = BambooDb.testDb(ctx).dao()
        val now = System.currentTimeMillis()
        val h = habits(ctx)
        dao.resetCopy(
            world = WorldRow(
                worldId = WORLD_ID, worldSeed = seed(ctx), status = "ACTIVE", firstDay = firstDay.toString(),
                islandTier = 1, speciesTier = 1, checkpoint = Checkpoint.encode(Checkpoint.EMPTY),
                checkpointAtUtc = now, createdAtUtc = now,
            ),
            plan = listOf(
                PlanItem("starter-focus", BlockType.FOCUS.name, 9 * 60, h.focusSessions * Rules.SESSION_MINUTES, false, now),
                PlanItem("starter-sleep", BlockType.SLEEP_WAKE.name, 23 * 60, 450, false, now),
            ),
            tags = Subjects.DEFAULT.mapIndexed { i, name -> TagRow("seed-$i", name, i % 8, archived = false, sortOrder = i, createdAtUtc = now) },
        )
        ClimateSeen.markSeen(ctx, LocalDate.now())
        prefs(ctx).edit().putInt("moves", 0).apply()
    }

    private suspend fun make(ctx: Context, from: LocalDate, to: LocalDate, h: Habits, salt: Long): Made {
        val subjects = BambooDb.testDb(ctx).dao().activeTags().map { it.name }.ifEmpty { Subjects.DEFAULT }
        return Generator.days(from, to, h, seed(ctx) + salt, ZoneId.systemDefault(), subjects) { Ids.new() }
    }

    /**
     * Starts the practice copy over with a history of [days] days (today is day [days]): every day before today
     * follows [h]; today is left for the student to fill in. Returns what was made.
     */
    suspend fun makeHistory(ctx: Context, days: Int, h: Habits): Made = withContext(Dispatchers.IO) {
        check(isOn(ctx))
        saveHabits(ctx, h)
        val today = LocalDate.now()
        val first = today.minusDays((days.coerceAtLeast(1) - 1).toLong())
        fresh(ctx, first)
        val made = make(ctx, first, today.minusDays(1), h, salt = 0)
        val dao = BambooDb.testDb(ctx).dao()
        dao.insertMade(made.blocks, made.sessions, made.coins)
        // The mountain and the weather may have read the empty days already: have them read the days again.
        dao.touchWorlds(Checkpoint.encode(Checkpoint.EMPTY), System.currentTimeMillis())
        made
    }

    /**
     * [days] days go by: everything recorded moves [days] days into the past (today becomes a past day), and the
     * days in between follow [h]. The last day seen on the mountain moves too, so the catch-up card shows the days
     * that went by.
     */
    suspend fun moveForward(ctx: Context, days: Int, h: Habits): Made = withContext(Dispatchers.IO) {
        check(isOn(ctx) && days >= 1)
        saveHabits(ctx, h)
        val dao = BambooDb.testDb(ctx).dao()
        dao.shiftAll(days, Checkpoint.encode(Checkpoint.EMPTY))
        ClimateSeen.seenThrough(ctx)?.let { ClimateSeen.setSeenThrough(ctx, LocalDate.parse(it).minusDays(days.toLong()).toString()) }
        val today = LocalDate.now()
        // Each move makes new days (the same dates are filled again on the next move, so the luck must change).
        val move = prefs(ctx).getInt("moves", 0) + 1
        prefs(ctx).edit().putInt("moves", move).apply()
        val made = make(ctx, today.minusDays(days - 1L), today.minusDays(1), h, salt = move * 7_919L)
        dao.insertMade(made.blocks, made.sessions, made.coins)
        dao.touchWorlds(Checkpoint.encode(Checkpoint.EMPTY), System.currentTimeMillis())
        made
    }

    // ---------------- today, by hand ----------------

    /** One finished 30-minute focus session today (camera-verified if [camera]). */
    suspend fun addSession(ctx: Context, camera: Boolean) = withContext(Dispatchers.IO) {
        check(isOn(ctx))
        val dao = BambooDb.testDb(ctx).dao()
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val start = now - Rules.SESSION_MINUTES * 60_000L
        val id = Ids.new()
        val tag = dao.activeTags().map { it.name }.ifEmpty { Subjects.DEFAULT }.random()
        val day = Rules.habitDay(start, zone).toString()
        val block = BlockRow(
            clientEventId = id, queueId = null, blockType = BlockType.FOCUS.name, habitDay = day,
            slotBucket = Rules.slotAt(start, zone).name, plannedMinutes = Rules.SESSION_MINUTES, targetSessions = 1,
            completedSessions = 1, status = BlockStatus.COMPLETED.name, endReason = EndReason.ALL_SESSIONS_DONE.name,
            startedAtUtc = start, endedAtUtc = now, timezone = zone.id, sessionMs = Rules.SESSION_MINUTES * 60_000L,
            schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
        )
        val session = SessionRow(
            blockId = id, sessionIndex = 0, subjectTag = tag, heardText = tag.lowercase(), cameraVerified = camera,
            responseLatencyMs = 1_200, coinsAwarded = Rules.COINS_PER_SESSION, completedAtUtc = now,
            schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
        )
        val coin = CoinRow(
            id = Ids.new(), amount = Rules.COINS_PER_SESSION, reason = "Focus session 1 · $tag", refId = "$id#0",
            habitDay = day, createdAtUtc = now, ruleVersion = Rules.VERSION,
        )
        dao.insertMade(listOf(block), listOf(session), listOf(coin))
    }

    /** A focus block today in which no session was done (its check-ins went unanswered). */
    suspend fun addMissedBlock(ctx: Context) = withContext(Dispatchers.IO) {
        check(isOn(ctx))
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val start = now - Rules.SESSION_MINUTES * 60_000L
        val block = BlockRow(
            clientEventId = Ids.new(), queueId = null, blockType = BlockType.FOCUS.name,
            habitDay = Rules.habitDay(start, zone).toString(), slotBucket = Rules.slotAt(start, zone).name,
            plannedMinutes = 2 * Rules.SESSION_MINUTES, targetSessions = 2, completedSessions = 0,
            status = BlockStatus.MISSED.name, endReason = EndReason.NO_VOICE_REPLY.name, startedAtUtc = start,
            endedAtUtc = now, timezone = zone.id, sessionMs = Rules.SESSION_MINUTES * 60_000L,
            schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
        )
        BambooDb.testDb(ctx).dao().insertMade(listOf(block), emptyList(), emptyList())
    }

    enum class Wake(val label: String) { ON_TIME("On time"), LATE("Late"), MISSED("Missed") }

    /** Last night's sleep, ending with this morning's wake-up (6:30 AM, or a minute ago if earlier). */
    suspend fun addNight(ctx: Context, wake: Wake, pickUps: Int) = withContext(Dispatchers.IO) {
        check(isOn(ctx))
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val wakeAt = minOf(LocalDate.now().atTime(6, 30).atZone(zone).toInstant().toEpochMilli(), now - 60_000L)
        val night = 450 * 60_000L
        val start = wakeAt - night
        val delay = when (wake) { Wake.ON_TIME -> 60; Wake.LATE -> 12 * 60; Wake.MISSED -> Rules.RING_LIMIT_MINUTES * 60 }
        val done = wake != Wake.MISSED
        val block = BlockRow(
            clientEventId = Ids.new(), queueId = null, blockType = BlockType.SLEEP_WAKE.name,
            habitDay = Rules.habitDay(start, zone).toString(), slotBucket = Rules.slotAt(start, zone).name,
            plannedMinutes = 450, targetSessions = 1, completedSessions = if (done) 1 else 0,
            status = if (done) BlockStatus.COMPLETED.name else BlockStatus.MISSED.name,
            endReason = if (done) EndReason.PUSHUPS_DONE.name else EndReason.ALARM_TIMEOUT.name,
            startedAtUtc = start, endedAtUtc = wakeAt + delay * 1000L, timezone = zone.id, sessionMs = night,
            wakeDelaySeconds = delay, lockBreachCount = pickUps, schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
        )
        BambooDb.testDb(ctx).dao().insertMade(listOf(block), emptyList(), emptyList())
    }

    /** Tests: turns Test mode off without touching anything else. */
    fun forceOff(ctx: Context) {
        LocalFirst.reset()
        prefs(ctx).edit().putBoolean("on", false).commit()
        on = false
    }
}
