package com.riziuzi.bamboo.web

import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.data.TagRow
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.world.DayClimate
import com.riziuzi.bamboo.world.DayScores
import com.riziuzi.bamboo.world.Stress
import com.riziuzi.bamboo.world.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** What the screens are told, from the phone's own rows. */
class WebStateTest {
    private val zone: ZoneId = ZoneId.of("UTC")
    private val today: LocalDate = LocalDate.of(2026, 12, 24)
    private fun at(d: LocalDate, minute: Int) = d.atStartOfDay(zone).toInstant().toEpochMilli() + minute * 60_000L
    private val tags = listOf(TagRow("1", "Polity", 1, false, 0, 0L), TagRow("2", "Maths", 4, false, 1, 0L))

    private fun item(id: String, a: Int, min: Int, type: String = "FOCUS", nap: Boolean = false, subject: String? = null) = PlanItem(id, type, a, min, nap, 0L, subject = subject)

    private fun block(id: String, d: LocalDate, a: Int, min: Int, done: Int, status: String = "COMPLETED", ref: String? = null, end: Long? = at(d, a + min)) = BlockRow(
        clientEventId = id, queueId = ref, blockType = "FOCUS", habitDay = d.toString(), slotBucket = "MORNING", plannedMinutes = min, targetSessions = (min + 29) / 30, completedSessions = done,
        status = status, endReason = null, startedAtUtc = at(d, a), endedAtUtc = end, timezone = "UTC", sessionMs = 1_800_000L, schemaVersion = 1, ruleVersion = 2, planRef = ref,
    )

    @Test fun `a block taken off today stays as an empty lantern, unless it was finished or something else is there`() {
        val a = item("a", 540, 60); val b = item("b", 660, 60); val c = item("c", 780, 60)
        assertEquals(listOf("b", "c"), WebState.takenOff(listOf(a), listOf(b, c), emptyMap()).map { it["id"] })
        assertEquals(listOf("c"), WebState.takenOff(listOf(a), listOf(b, c), mapOf("b" to block("x", today, 660, 60, 2, ref = "b"))).map { it["id"] })
        assertEquals(listOf("c"), WebState.takenOff(listOf(a, item("d", 690, 30)), listOf(b, c), emptyMap()).map { it["id"] })
        assertEquals(emptyList<Any?>(), WebState.takenOff(listOf(a), listOf(a), emptyMap()).map { it["id"] })
    }

    private fun session(b: BlockRow, i: Int, tag: String?) = SessionRow(
        blockId = b.clientEventId, sessionIndex = i, subjectTag = tag, heardText = "x", responseLatencyMs = 1, cameraVerified = false, mood = null, subjectConfirmed = true, coinsAwarded = 10,
        completedAtUtc = b.startedAtUtc + (i + 1) * 1_800_000L, schemaVersion = 1, ruleVersion = 2,
    )

    private fun input(days: Int): Analytics.Input {
        val blocks = (0 until days).map { block("b$it", today.minusDays(it.toLong()), 540, 60, 2) }
        return Analytics.Input(blocks, blocks.flatMap { b -> listOf(session(b, 0, "Polity"), session(b, 1, "Polity")) }, emptyList(), emptyList(), zone, at(today, 1200))
    }

    @Test fun jsonIsSafeInsideAScript() {
        assertEquals("""{"a":1,"b":[1.5,null,"x\"y\\"],"c":0}""", Json.of(mapOf("a" to true, "b" to listOf(1.5, null, "x\"y\\"), "c" to false)))
        assertEquals("\"\\u003c/script>\"", Json.of("</script>"))
        assertEquals("0", Json.of(Double.NaN))
    }

    @Test fun theDayOnTheString() {
        val items = listOf(item("s", 1380, 450, "SLEEP_WAKE"), item("p", 540, 90, subject = "Polity"), item("n", 840, 30, "SLEEP_WAKE", nap = true))
        val run = block("r", today, 555, 90, 3, ref = "p@$today")
        val l = WebState.plan(items, emptyList(), mapOf("p" to run), setOf("n"), tags) { ((it - at(today, 0)) / 60_000L).toInt() }
        assertEquals(listOf("p", "n", "s"), l.map { it["id"] })
        assertEquals(listOf("focus", "nap", "sleep"), l.map { it["k"] })
        // A finished block hangs where it really ran.
        assertEquals(555, l[0]["ra"]); assertEquals(645, l[0]["rb"]); assertEquals(true, l[0]["done"])
        assertEquals(true, l[1]["skip"])
        assertEquals("sky", l[0]["art"])
        assertEquals(1830, l[2]["b"])
    }

    @Test fun aRemovedBlockStaysOnlyWhenItWasDone() {
        val gone = listOf(item("p", 540, 60, subject = "Polity"), item("q", 700, 60))
        val l = WebState.plan(emptyList(), gone, mapOf("p" to block("r", today, 540, 60, 2, ref = "p@$today")), emptySet(), tags) { 0 }
        assertEquals(listOf("p"), l.map { it["id"] })
        assertEquals(1, l[0]["gone"])
    }

    @Test fun redMarksOnlyForTodayAndNotTheOnesAnsweredYes() {
        val l = listOf(
            Attendance.Miss("a", 0, at(today, 600), at(today, 630), null), Attendance.Miss("b", 0, at(today, 700), at(today, 730), "yes"),
            Attendance.Miss("c", 0, at(today.minusDays(1), 700), at(today.minusDays(1), 730), null), Attendance.Miss("d", 1, at(today, 800), at(today, 830), "no"),
        )
        val g = WebState.gaps(l, { "Polity" }, at(today, 0))
        assertEquals(listOf(600, 800), g.map { it["a"] })
        assertEquals(listOf(false, true), g.map { it["no"] })
    }

    @Test fun nothingDoneMeansNothingMadeUp() {
        assertNull(WebState.analytics(input(0), tags, { "x" }, 5))
        val c = Coaches.all(input(0), emptyList(), 0L, emptyMap())
        assertEquals(setOf("pan", "kon", "fuku", "toki", "yuzu", "kuro", "poko"), c.keys)
        c.values.forEach { assertEquals(0, (it as Map<*, *>)["ok"]) }
    }

    @Test fun theWeekAddsUp() {
        val a = WebState.analytics(input(3), tags, { "Polity" }, 5)!!
        assertEquals(3, a["today"]) // a Thursday
        assertEquals(listOf(0.0, 1.0, 1.0, 1.0, 0.0, 0.0, 0.0), a["wk"])
        assertEquals("December", a["mname"])
        assertEquals(31, a["dim"])
        val day = a["day"] as Map<*, *>
        assertEquals(60, (day["hr"] as List<*>)[3])
        assertEquals(1, (Coaches.all(input(3), emptyList(), 0L, emptyMap())["pan"] as Map<*, *>)["ok"])
    }

    @Test fun theIslandGrowsWithEveryDayAndRemembersTheStorms() {
        val bad = DayClimate(today.toString(), DayScores(), Stress(0, 2, 0), Weather.FROST, Weather.FAMINE, Weather.FROST)
        val w = WebState.world(today.minusDays(2), today, listOf(block("b", today.minusDays(2), 540, 60, 2)), listOf(bad), 40)
        assertEquals(3, w["day"]); assertEquals(2, w["dry"]); assertEquals(3, (w["plots"] as List<*>).size)
        assertTrue((w["log"] as List<*>).any { (it as List<*>)[1].toString().contains("temple") })
        assertEquals(0, WebState.world(today, today, emptyList(), emptyList(), 0)["day"])
    }

    @Test fun anEarlierDayWeekOrMonthEndsOnItsLastDay() {
        assertEquals(today, WebState.lastDay("day", 0, today)); assertEquals(today.minusDays(3), WebState.lastDay("day", 3, today))
        assertEquals(today, WebState.lastDay("week", 0, today)); assertEquals(LocalDate.of(2026, 12, 20), WebState.lastDay("week", 1, today))
        assertEquals(LocalDate.of(2026, 11, 30), WebState.lastDay("month", 1, today)); assertEquals(LocalDate.of(2026, 2, 28), WebState.lastDay("month", 10, today))
    }

    @Test fun theWeekBeforeIsToldAsItWas() {
        val a = WebState.analytics(input(12), tags, { "Polity" }, 5, WebState.lastDay("week", 1, today))!!
        assertEquals(6, a["today"]); assertEquals(20, a["dom"])
        assertEquals(List(7) { 1.0 }, a["wk"])
        assertEquals("2026-12-20", a["date"])
        val w = a["week"] as Map<*, *>
        assertEquals(14, (w["ans"] as List<*>)[0])
        assertEquals(9, w["best"])
        assertNull(w["desk"])
    }

    @Test fun theDayInHalfHoursAndTheMonthInWeeks() {
        val a = WebState.analytics(input(3), tags, { "Polity" }, 5)!!
        val strip = (a["day"] as Map<*, *>)["strip"] as List<*>
        assertEquals(36, strip.size); assertEquals(listOf(3, 3), strip.subList(6, 8))
        val weeks = a["weeks"] as List<*>
        assertTrue(weeks.size in 4..6)
        // Minutes of an ordinary day: three hours in the four days of this week, and nothing before.
        assertEquals(45, weeks.sumOf { ((it as Map<*, *>)["s"] as List<*>).sumOf { m -> (m as Number).toInt() } })
    }

    @Test fun whatWasKeptOfABlock() {
        val l = WebState.plan(listOf(item("p", 540, 90, subject = "Polity")), emptyList(), mapOf("p" to block("r", today, 540, 90, 2, ref = "p@$today")), emptySet(), tags) { 540 }
        assertEquals(3, l[0]["of"]); assertEquals(2, l[0]["got"]); assertEquals(90, l[0]["ran"])
    }

    @Test fun theDaysNobodyLooked() {
        fun day(n: Long, w: Weather) = DayClimate(today.minusDays(n).toString(), DayScores(), Stress(0, 0, 0), w, Weather.CALM, Weather.CALM)
        val sky = listOf(day(4, Weather.SUNNY), day(3, Weather.FROST), day(2, Weather.CALM), day(1, Weather.SUNNY), day(0, Weather.SUNNY))
        assertTrue(WebState.away(sky, null, today) { 0 }.isEmpty())
        assertTrue(WebState.away(sky, today.minusDays(2).toString(), today) { 0 }.isEmpty())
        val l = WebState.away(sky, today.minusDays(4).toString(), today) { if (it == today.minusDays(1)) 60 else 0 }
        assertEquals(3, l.size)
        assertEquals(listOf("Frost", "cold", 0), l[0].drop(1)); assertEquals(listOf("A quiet day", "good", 0), l[1].drop(1)); assertEquals(listOf("Sunny", "good", 60), l[2].drop(1))
    }

    @Test fun theNightInTheMorning() {
        val b = block("n", today, 60, 400, 0, end = at(today, 397)).copy(endReason = "PUSHUPS_DONE", wakeDelaySeconds = 130, lockBreachCount = 2)
        val s = WebState.slept(b, 5) { ((it - at(today, 0)) / 60_000L).toInt() }
        assertEquals(true, s["ok"]); assertEquals(337, s["min"]); assertEquals(60, s["bed"]); assertEquals(397, s["up"]); assertEquals(130, s["late"]); assertEquals(2, s["picks"])
    }

    @Test fun pickUps() {
        val l = listOf(Touches.Touch(1_000, 5_000), Touches.Touch(9_000, 0))
        assertEquals(l, Touches.decode(Touches.encode(l)))
        assertEquals(1, Touches.between(l, 0, 6_000).size)
        assertEquals(4_000L + 1_000L, Touches.held(l, 0, 10_000))
        assertEquals(mapOf("Instagram" to 3), AppGuard.decode("Instagram\t3\nbroken"))
        assertFalse(Touches.decode("").isNotEmpty())
    }

    @Test
    fun aBlockIsMovedAndPulledAtItsEdges() {
        val block = item("p", 720, 75)
        assertEquals(660 to 75, WebState.moved(block, 660, 735).let { it.startMinute to it.minutes })
        assertEquals(690 to 105, WebState.moved(block, 690, 795).let { it.startMinute to it.minutes })
        // Never longer than its sessions can run, never shorter than one minute.
        assertEquals(480, WebState.moved(block, 720, 1200).minutes)
        assertEquals(720, WebState.moved(block, 420, 1300).minutes)
        assertEquals(5, WebState.moved(block, 720, 725).minutes)
        assertEquals("one minute is allowed", 1, WebState.moved(block, 720, 721).minutes)
        // An old plan that is longer keeps its length when it is only moved.
        assertEquals(600 to 360, WebState.moved(item("long", 720, 360), 600, 960).let { it.startMinute to it.minutes })
        // A night can get shorter and longer, and begin after midnight.
        assertEquals(1380 to 300, WebState.moved(item("n", 1380, 450, "SLEEP_WAKE"), 1380, 1680).let { it.startMinute to it.minutes })
        assertEquals(30 to 480, WebState.moved(item("n", 1380, 450, "SLEEP_WAKE"), 1470, 1950).let { it.startMinute to it.minutes })
        // The night: from 10:15 pm to the same morning.
        assertEquals(1335 to 495, WebState.moved(item("n", 1380, 450, "SLEEP_WAKE"), 1335, 1830).let { it.startMinute to it.minutes })
    }
}
