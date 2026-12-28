package com.riziuzi.bamboo

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.PlannedBlock
import com.riziuzi.bamboo.focus.Back
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.Help
import com.riziuzi.bamboo.morning.Morning
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.plan.OneDay
import com.riziuzi.bamboo.phone.Videos
import com.riziuzi.bamboo.plan.Sessions
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.WebState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** The rules of build 88 that need a phone around them: the update of the data, sessions, voice check-ins and the volume. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Build88Test {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before fun setUp() = BambooDb.forgetAll()
    @After fun tearDown() = BambooDb.forgetAll()

    private fun item(id: String, start: Int, minutes: Int = 60) = PlanItem(id, "FOCUS", start, minutes, false, 0, subject = "Maths")
    private fun run(id: String, plan: String?, kept: Int, status: String = "COMPLETED") = BlockRow(
        clientEventId = id, queueId = null, blockType = "FOCUS", habitDay = LocalDate.now().toString(), slotBucket = "x", plannedMinutes = 60,
        targetSessions = 2, completedSessions = kept, status = status, endReason = null, startedAtUtc = System.currentTimeMillis() - 3_600_000L,
        endedAtUtc = null, timezone = "Asia/Kolkata", sessionMs = 1_800_000L, schemaVersion = 1, ruleVersion = 1, planRef = plan?.let { "$it@${LocalDate.now()}" },
    )

    /** An update from build 87: the plan and every block stay, and get the new fields. */
    @Test fun theDataOfBuild87IsKept() = runBlocking {
        BambooDb.realDb(app).dao().run { putPlanItem(item("m", 540)); insertBlock(run("r", "m", 2)) }
        BambooDb.forgetAll()
        val new = listOf("days", "brk", "sname", "partMs", "subject")
        SQLiteDatabase.openDatabase(app.getDatabasePath(BambooDb.REAL_FILE).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            for (table in listOf("day_plan", "schedule_blocks")) {
                val gone = if (table == "day_plan") new.take(3) else new.drop(3)
                fun sql(type: String) = db.rawQuery("SELECT sql FROM sqlite_master WHERE type = ? AND tbl_name = ? AND sql IS NOT NULL", arrayOf(type, table)).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
                val index = sql("index")
                val old = gone.fold(sql("table").single()) { s, n -> s.replace(Regex(", `$n` [^,)]*"), "") }
                val keep = db.rawQuery("PRAGMA table_info($table)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } } - gone.toSet()
                db.execSQL("ALTER TABLE $table RENAME TO was")
                db.execSQL(old)
                db.execSQL("INSERT INTO $table (${keep.joinToString()}) SELECT ${keep.joinToString()} FROM was")
                db.execSQL("DROP TABLE was")
                index.forEach { db.execSQL(it) }
                assertTrue(gone.none { old.contains("`$it`") })
            }
            db.version = 8
        }
        val dao = BambooDb.realDb(app).dao()
        assertEquals(item("m", 540), dao.plan().single())
        assertEquals(2, dao.block("r")!!.completedSessions)
        assertEquals(-1L, dao.block("r")!!.partMs)
    }

    /** Nobody answers in the second of three blocks: the third does not run today, and 3 of 6 check-ins are kept. */
    @Test fun aSessionStopsWhereNobodyAnswers() = runBlocking {
        val dao = BambooDb.get(app).dao()
        listOf(item("a", 540), item("b", 600), item("c", 660), item("d", 900)).forEach { dao.putPlanItem(it) }
        dao.insertBlock(run("ra", "a", 2))
        val b = run("rb", "b", 1, "ABANDONED")
        dao.insertBlock(b)
        Sessions.silent(app, b)
        val p = Sessions.ended(app, "rb")!!
        assertEquals("Maths" to (3 to 6), p.name to (p.kept to p.all))
        val skipped = DayPlan.skippedToday(app, dao.plan())
        assertEquals("only what follows in the session", setOf("c"), skipped)
    }

    /** A planned block asks with the voice. A free one asks only when it was chosen, whatever its length. */
    @Test fun onlyPlannedBlocksAskByThemselves() {
        assertTrue(FocusService.asks(app, run("p", "m", 0)))
        assertFalse(FocusService.asks(app, run("f", null, 0)))
        Choices.set(app, "voicefree", true)
        assertTrue(FocusService.asks(app, run("f", null, 0)))
        Choices.set(app, "voicecheck", false)
        assertFalse(FocusService.asks(app, run("p", "m", 0)))
    }

    /** The volume that somebody sets stays; "Set automatically" goes on from what the app had found. */
    @Test fun theVolumeSetByHandStays() {
        val found = Morning.volume(app)
        Morning.setVolume(app, 7)
        assertEquals(7 to true, Morning.volume(app) to Morning.ownVolume(app))
        Morning.setVolume(app, 2)
        assertEquals(2, Morning.volume(app))
        Morning.setVolume(app, 0)
        assertEquals(found to false, Morning.volume(app) to Morning.ownVolume(app))
    }

    /** "Only today" keeps the times for one day. The weekdays are always meant for every week. */
    @Test fun weekdaysCountForEveryWeek() = runBlocking {
        val dao = BambooDb.get(app).dao()
        dao.putPlanItem(item("m", 540))
        OneDay.begin(app)
        dao.putPlanItem(item("m", 900).copy(days = 31))
        OneDay.finish(app, only = true)
        val later = OneDay.kept(app)!!.plan.single()
        assertEquals(540 to 31, later.startMinute to later.days)
        assertEquals(900, dao.plan().single().startMinute)
    }

    /** The plan of a new phone was chosen by nobody: nobody hears that they missed it, or that they are always late. */
    @Test fun aNewUserHasMissedNothing() = runBlocking {
        val dao = BambooDb.get(app).dao()
        DayPlan.seedIfNew(app)
        val first = dao.plan().first { it.blockType == "FOCUS" }
        assertFalse(Back.facts(app).known)
        val day = LocalDate.now().minusDays(1)
        val start = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + first.startMinute * 60_000L
        dao.putPlanned(PlannedBlock("${first.id}@$day", "FOCUS", day.toString(), "x", start, start + first.minutes * 60_000L, 2, "Asia/Kolkata", 0L))
        assertTrue("the plan of the app is not a missed plan", Help.days(app, WebState.input(app), LocalDate.now()).isEmpty())
        dao.insertBlock(run("r", first.id, 1))
        assertTrue("one finished half hour is enough", Back.facts(app).known)
        assertEquals("from now on it is their own plan", 1, Help.days(app, WebState.input(app), LocalDate.now()).size)
    }

    /** Kuro is off on a new phone: he has no number anywhere, not even a zero. */
    @Test fun kuroHasNoNumbersWhileHeIsOff() = runBlocking {
        assertEquals(0L, Videos.activeSince(app))
        val s = WebState.read(app)
        assertTrue((s["kpi"] as Map<*, *>).keys.none { "$it".startsWith("kuro-") })
        assertEquals(false, (s["videos"] as Map<*, *>)["active"])
    }

    /** Build 89: nobody set the alarm of the first plan, so it does not ring, and its block does not begin by itself. */
    @Test fun theExampleOfANewPhoneDoesNotRing() = runBlocking {
        val dao = BambooDb.get(app).dao()
        val prefs = app.getSharedPreferences("plan", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        dao.plan().forEach { dao.dropPlanItem(it.id) }
        DayPlan.seedIfNew(app)
        assertEquals("Home shows its lanterns", 2, dao.plan().size)
        assertTrue(DayPlan.real(app, dao.plan()).isEmpty())
        // The screens still get it, marked as an example, so neither Home nor Schedule is empty.
        @Suppress("UNCHECKED_CAST") val seen = WebState.read(app)["plan"] as List<Map<String, Any?>>
        assertEquals(2, seen.size)
        assertTrue(seen.all { it["ex"] == 1 })
        // One block was started by hand: it is meant. The night is still an example.
        val focus = dao.plan().first { it.blockType == "FOCUS" }
        DayPlan.takeByHand(app, focus)
        assertEquals(listOf(focus.id), DayPlan.real(app, dao.plan()).map { it.id })
        // Something was changed or added: the whole plan is the student's own.
        dao.putPlanItem(item("m", 900))
        assertEquals(3, DayPlan.real(app, dao.plan()).size)
        dao.dropPlanItem("m")
        dao.putPlanItem(focus.copy(startMinute = 600))
        assertEquals(2, DayPlan.real(app, dao.plan()).size)
        // A phone that had Bamboo before keeps its plan as it was, untouched or not.
        dao.putPlanItem(focus)
        prefs.edit().remove("example").commit()
        assertEquals(2, DayPlan.real(app, dao.plan()).size)
        prefs.edit().clear().commit()
        Unit
    }
}
