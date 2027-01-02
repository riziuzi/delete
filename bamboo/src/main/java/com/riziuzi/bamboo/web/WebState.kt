package com.riziuzi.bamboo.web

import android.content.Context
import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.core.Worked
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.data.TagRow
import com.riziuzi.bamboo.desk.CheckPhoto
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.Evening
import com.riziuzi.bamboo.focus.Back
import com.riziuzi.bamboo.focus.BeginSound
import com.riziuzi.bamboo.focus.Gap
import com.riziuzi.bamboo.focus.GoOn
import com.riziuzi.bamboo.focus.Loop
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.focus.WhyBroke
import com.riziuzi.bamboo.focus.WhyRule
import com.riziuzi.bamboo.morning.Morning
import com.riziuzi.bamboo.morning.Mornings
import com.riziuzi.bamboo.morning.NightsOff
import com.riziuzi.bamboo.morning.Place
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.sleep.AlarmGuard
import com.riziuzi.bamboo.sleep.AlarmSounds
import com.riziuzi.bamboo.sleep.MorningPhoto
import com.riziuzi.bamboo.sleep.WakePushups
import com.riziuzi.bamboo.text.SameName
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.Backdrop
import com.riziuzi.bamboo.ui.gateMissing
import com.riziuzi.bamboo.ui.home.HomeSettings
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import com.riziuzi.bamboo.voice.VoiceLang
import com.riziuzi.bamboo.voice.VoiceSettings
import com.riziuzi.bamboo.world.Climate
import com.riziuzi.bamboo.world.ClimateEngine
import com.riziuzi.bamboo.world.ClimateMarks
import com.riziuzi.bamboo.world.ClimateRules
import com.riziuzi.bamboo.world.ClimateSeen
import com.riziuzi.bamboo.world.DayClimate
import com.riziuzi.bamboo.world.IslandDay
import com.riziuzi.bamboo.world.IslandDays
import com.riziuzi.bamboo.world.Weather
import com.riziuzi.bamboo.world.WorldEngine
import com.riziuzi.bamboo.world.WorldRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Everything the screens show, read from the phone and put into one map ([Json] turns it into the text they get).
 * [read] gathers; the rest is pure and tested in WebStateTest.
 */
internal object WebState {
    /** The lantern's paper and colour for each tag colour. */
    private val PAPER = listOf(
        "jade" to "#34B082", "sky" to "#3E8FD0", "rose" to "#DE7A5C", "violet" to "#7E6BD0",
        "saffron" to "#E0A021", "sky" to "#2FA39B", "rose" to "#D9637F", "jade" to "#7F9189",
    )

    fun paper(color: Int) = PAPER[Math.floorMod(color, PAPER.size)]
    private const val MOON = "#8C86D8"

    /** A nap ends after six hours at the latest; what is longer is a night. */
    const val MAX_NAP = 360

    /** The island's last known weather, kept fresh while the screens are open. */
    @Volatile var climate: Climate? = null

    /** The block whose end gave the first Fiddlehead Fern (said once, on its result). */
    @Volatile var fernFor: String? = null

    fun kind(i: PlanItem) = if (i.blockType == BlockType.FOCUS.name) "focus" else if (i.nap) "nap" else "sleep"

    /** [i] at its new time. A new length stays within what that kind can really run: a focus block ends by itself after its last session. */
    fun moved(i: PlanItem, a: Int, b: Int): PlanItem {
        val wanted = b - a
        val minutes = if (wanted == i.minutes) wanted else when (kind(i)) {
            "focus" -> wanted.coerceIn(Rules.MIN_FOCUS_MINUTES, Rules.MAX_FOCUS_MINUTES)
            "nap" -> wanted.coerceIn(1, MAX_NAP)
            else -> wanted.coerceIn(60, 14 * 60)
        }
        return i.copy(startMinute = Math.floorMod(a, 1440), minutes = minutes)
    }

    fun name(i: PlanItem) = if (kind(i) == "sleep") "Sleep" else DayPlan.title(i)

    fun look(i: PlanItem, tags: List<TagRow>): Pair<String, String> = when (kind(i)) {
        "nap" -> "lotus" to "#E79AB0"
        "sleep" -> "moon" to MOON
        else -> tone(i.subject, tags)
    }

    fun tone(subject: String?, tags: List<TagRow>): Pair<String, String> =
        tags.firstOrNull { it.name == subject }?.let { paper(it.color) } ?: if (subject.isNullOrBlank()) PAPER[0] else paper(subject.lowercase().hashCode())

    /** The plan item a run was for. */
    fun itemOf(b: BlockRow, slot: (String) -> String?): String? = (b.planRef ?: b.queueId)?.substringBefore("@") ?: slot(b.clientEventId)

    fun didIt(b: BlockRow) = b.status == BlockStatus.COMPLETED.name || (b.status != BlockStatus.IN_PROGRESS.name && b.status != BlockStatus.MISSED.name && b.completedSessions > 0)

    /**
     * The runs of one planned block on one day as one: a block that was continued has more than one. Its minutes are added up, and
     * its check-ins are those of the whole block.
     */
    fun together(runs: List<BlockRow>, item: PlanItem?): BlockRow? {
        val l = runs.sortedBy { it.startedAtUtc }
        if (l.size < 2) return l.firstOrNull()
        // Older blocks: the last one that was done.
        if (item == null || l.any { it.kept < 0 }) return l.lastOrNull(::didIt) ?: l.last()
        val live = l.firstOrNull { it.status == BlockStatus.IN_PROGRESS.name }
        val kept = l.sumOf { Worked.keptMinutes(it) }
        val of = Rules.sessionsFor(item.minutes, l.last().gap)
        return (live ?: l.last()).copy(
            startedAtUtc = (l.firstOrNull { it.status != BlockStatus.MISSED.name } ?: l.first()).startedAtUtc, endedAtUtc = if (live != null) null else l.last().endedAtUtc, kept = kept, targetSessions = of,
            completedSessions = if (kept >= item.minutes) of else (of * kept / item.minutes).coerceAtLeast(if (kept > 0) 1 else 0), plannedMinutes = item.minutes,
            status = live?.status ?: if (kept >= item.minutes) BlockStatus.COMPLETED.name else if (kept > 0) BlockStatus.PARTIAL.name else BlockStatus.MISSED.name,
        )
    }

    fun plan(items: List<PlanItem>, gone: List<PlanItem>, runs: Map<String, BlockRow>, skipped: Set<String>, tags: List<TagRow>, day: LocalDate = LocalDate.now(), example: Set<String> = emptySet(), gap: Int = Rules.GAP, waits: Set<String> = emptySet(), minuteOf: (Long) -> Int): List<Map<String, Any?>> {
        fun one(i: PlanItem, removed: Boolean): Map<String, Any?> {
            val (art, tone) = look(i, tags)
            val run = runs[i.id]?.takeIf { it.status != BlockStatus.MISSED.name }
            val done = run != null && didIt(run)
            val ra = run?.let { minuteOf(it.startedAtUtc) }
            return buildMap {
                put("id", i.id); put("n", name(i)); put("a", i.startMinute); put("b", i.startMinute + i.minutes); put("k", kind(i))
                put("art", art); put("tone", tone); put("plant", i.plant); put("done", done); put("skip", i.id in skipped)
                // What the string shows is what happened: a finished block hangs at the time it really ran.
                if (done && kind(i) == "focus" && ra != null && run != null) { put("ra", ra); put("rb", maxOf(ra + 1, run.endedAtUtc?.let(minuteOf) ?: (ra + i.minutes))) }
                // A tap on a lantern shows its check-ins: how many were counted, of how many, their minutes, and how long it really ran.
                if (kind(i) == "focus") {
                    val own = if (run != null && run.gap > 0) run.gap else if (i.gap > 0) Gap.fit(i.gap) else gap
                    put("of", (run?.targetSessions ?: Rules.sessionsFor(i.minutes, own)).coerceAtLeast(1)); put("got", run?.completedSessions ?: 0)
                    put("ev", own); put("gm", run?.let(Worked::minutes) ?: 0); if (i.gap > 0) put("cg", i.gap)
                    if (run?.endedAtUtc != null) put("ran", ((run.endedAtUtc - run.startedAtUtc) / 60_000L).toInt())
                }
                // Its days of the week, its break in the session, and the name of the session that begins with it.
                put("days", i.days); if (i.brk != 0) put("brk", i.brk); i.sname?.let { put("sn", it) }; if (!i.runsOn(day)) put("off", 1)
                // Nobody answered in it.
                if (run?.endReason == "NO_VOICE_REPLY") put("quiet", 1)
                // Planned after its own time had gone by today: it was not missed, it begins tomorrow.
                put("fresh", if (minuteOf(i.createdAtUtc) >= i.startMinute + i.minutes || i.id in example) 1 else 0)
                // Only an example: it does not start by itself.
                if (i.id in example) put("ex", 1)
                // The block before it in its session was stopped: it waits for a tap.
                put("hold", if (i.id in waits && !done) 1 else 0)
                if (removed) put("gone", 1)
            }
        }
        return items.sortedBy { it.startMinute }.map { one(it, false) } + gone.filter { g -> items.none { it.id == g.id } && runs[g.id]?.let(::didIt) == true }.map { one(it, true) }
    }

    /** Where a lantern was taken off today and nothing else hangs now: an empty outline shows the place, and a tap brings it back. */
    fun takenOff(items: List<PlanItem>, gone: List<PlanItem>, runs: Map<String, BlockRow>): List<Map<String, Any?>> =
        gone.filter { g -> items.none { it.id == g.id } && DayPlan.overlap(items, g) == null && runs[g.id]?.let(::didIt) != true }
            .map { mapOf("id" to it.id, "n" to name(it), "a" to it.startMinute, "b" to it.startMinute + it.minutes) }

    fun gaps(misses: List<Attendance.Miss>, title: (String) -> String, dayStart: Long): List<Map<String, Any?>> =
        misses.filter { it.answer != "yes" && it.fromMs >= dayStart && it.fromMs < dayStart + 86_400_000L }.sortedBy { it.fromMs }.map {
            mapOf("a" to ((it.fromMs - dayStart) / 60_000L).toInt(), "b" to ((it.toMs - dayStart) / 60_000L).toInt(), "key" to it.key, "n" to it.name.ifBlank { title(it.blockId) }, "no" to (it.answer == "no"), "q" to if (Evening.on) Evening.question(it, it.name.ifBlank { title(it.blockId) }) else null)
        }

    // ------------------------------------------------------------------ Habit Analytics

    private fun h1(min: Int) = min / 60.0

    /** [ref]: the last day of what is looked at. Today, or the end of an earlier day, week or month. */
    fun analytics(i: Analytics.Input, tags: List<TagRow>, titleOf: (BlockRow) -> String, pushups: Int, ref: LocalDate = i.dayOf(i.now)): Map<String, Any?>? {
        if (i.sessions.isEmpty()) return null
        val now = i.dayOf(i.now)
        val today = if (ref.isAfter(now)) now else ref
        val week = Analytics.week(i, today)
        val month = Analytics.month(i, YearMonth.from(today))
        val dates = month.days.indices.map { month.month.atDay(it + 1) }.filter { !it.isAfter(now) }
        val names = (Analytics.subjects((dates + week.days).distinct().flatMap { i.stretchesOn(it) }).map { it.first }).distinct().take(5)
        fun sum(days: List<LocalDate>) = days.flatMap { i.sessionsOn(it) }
        fun part(days: List<LocalDate>, nightDays: List<LocalDate>): Map<String, Any?> {
            val ss = sum(days)
            val by = Analytics.subjects(days.flatMap { i.stretchesOn(it) }).toMap()
            val hr = days.map { Analytics.hourMinutes(i, it) }.let { l -> List(18) { h -> l.sumOf { it[h] } } }
            val yes = Analytics.answers(ss, i.misses.filter { m -> i.dayOf(m.fromMs) in days })
            val nights = nightDays.map { Analytics.nightBefore(i, it) }
            val good = nights.filterNotNull()
            val ups = days.count { d -> i.sleeps.any { b -> b.endReason == "PUSHUPS_DONE" && i.dayOf(b.endedAtUtc!!) == d } }
            val push = when {
                days.size == 1 -> good.lastOrNull()?.takeIf { ups > 0 }?.let { "Completed at ${clock(it.upMs, i.zone)}" + (it.wakeMinutes?.let { m -> if (m < 1) ", under 1 min after the alarm" else ", $m min after the alarm" } ?: "") } ?: ""
                ups == 0 -> ""
                else -> "Completed on $ups morning${if (ups == 1) "" else "s"}"
            }
            return mapOf(
                "sb" to names.map { h1(by[it] ?: 0) }, "hr" to hr, "kept" to listOf(yes.yes + yes.unsure, yes.total),
                "sleep" to if (good.isEmpty()) 0 else good.map { (it.up - it.bed) * 60 }.average().roundToInt(),
                "night" to nights.takeLast(if (days.size == 1) 1 else 7).map { n -> n?.let { listOf((it.bed * 60).roundToInt(), (it.up * 60).roundToInt()) } }, "push" to push,
                // What was said at the check-ins, how they were answered, and how often the desk camera saw a face.
                "ans" to listOf(yes.yes, yes.unsure, yes.missed), "words" to Analytics.words(ss, 10).map { w -> listOf(w.word, w.count, w.subject?.let { n -> tone(n, tags).second }) },
                "desk" to if (ss.none { it.cameraVerified }) null else (ss.count { it.cameraVerified } * 100f / ss.size).roundToInt(),
            )
        }
        val soFar = week.days.filter { !it.isAfter(now) }
        val one = Analytics.day(i, today)
        val mine = i.focus.filter { i.dayOf(it.startedAtUtc) == today && Worked.minutes(it) > 0 }.sortedBy { it.startedAtUtc }
        fun min(ms: Long) = ((ms - i.startOf(today)) / 60_000L).toInt()
        return mapOf(
            "today" to today.dayOfWeek.value - 1, "dom" to today.dayOfMonth, "mname" to today.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH), "month" to part(dates, dates),
            "dow1" to today.withDayOfMonth(1).dayOfWeek.value - 1, "dim" to today.lengthOfMonth(),
            // Its name and colour, whether its blocks were all deleted from the plan, and what counts in it when that is more than one name.
            "subj" to names.map { n ->
                val all = i.names.firstOrNull { it.name == n }?.all.orEmpty()
                val inPlan = i.plan.any { p -> p.subject?.let { it == n || SameName.same(it, n) } == true }
                val was = i.focus.any { b -> b.planRef != null && (b.subject == n || i.sessions.any { it.blockId == b.clientEventId && it.subjectTag == n }) && i.plan.none { it.id == b.planRef.substringBefore("@") } }
                listOf(n, tone(n, tags).second, if (was && !inPlan) 1 else 0, if (all.size > 1) all.map { listOf(it.first, it.second) } else emptyList())
            },
            "names" to i.names.map { it.name },
            "wk" to week.minutes.map(::h1), "lw" to week.lastMinutes.map(::h1), "mo" to month.days.map { h1(it.coerceAtLeast(0)) },
            "day" to part(listOf(today), listOf(today)) + mapOf(
                "longest" to Worked.longest(mine),
                // Every half hour from 6 am to midnight: 0 free, 1 planned, 2 not done, 3 worked, 4 no answer.
                "strip" to one.strip.map { it.ordinal }, "wake" to one.lastNight?.wakeMinutes,
            ),
            "week" to part(soFar, soFar) + mapOf("best" to week.best, "weak" to week.weakest),
            // The month's weeks, each as an ordinary day of it, so that a cut week can be compared with a whole one.
            "weeks" to month.weekSpans.mapIndexed { k, (a, b) ->
                mapOf(
                    "l" to if (a == b) "${a.dayOfMonth}" else "${a.dayOfMonth} to ${b.dayOfMonth}", "h" to (month.weeks.getOrNull(k)?.second ?: 0f),
                    "s" to names.map { n -> month.subjectsByWeek.getOrNull(k)?.get(n) ?: 0 }, "bed" to month.bedByWeek.getOrNull(k)?.let { (it * 60).roundToInt() },
                )
            },
            "morn" to month.mornings, "date" to today.toString(), "blocks" to mine.map { b ->
                val t = titleOf(b)
                val (art, tone) = tone(t, tags)
                mapOf("n" to t, "a" to min(b.startedAtUtc), "b" to maxOf(min(b.startedAtUtc) + 1, min(b.endedAtUtc ?: i.now)), "m" to Worked.minutes(b), "art" to art, "tone" to tone)
            },
        )
    }

    private fun clock(ms: Long, zone: ZoneId): String = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let { "${if (it.hour % 12 == 0) 12 else it.hour % 12}:${it.minute.toString().padStart(2, '0')} ${if (it.hour < 12) "am" else "pm"}" }

    // ------------------------------------------------------------------ the world

    private val STAGES = listOf(1 to "Land rose out of the sea.", 12 to "The village has houses and a fountain.", 48 to "The valley opened. A second village was built.", 105 to "The road reached the mountain.", 180 to "The highlands rose in the west.", 240 to "The whole island is up.")

    fun worst(c: DayClimate): Weather? = c.disasters.maxByOrNull { when (it) { Weather.FROST, Weather.DROUGHT, Weather.ENDLESS_SUN -> 1; Weather.HARD_FROST, Weather.FAMINE, Weather.HEATWAVE -> 2; else -> 3 } }

    fun tale(w: Weather): String = when (w) {
        Weather.FROST -> "The morning came late, and it froze."
        Weather.HARD_FROST -> "Snow lies on the houses. They pray for the sun."
        Weather.DEEP_FREEZE -> "The sea froze. Some villagers did not wake up."
        Weather.DROUGHT -> "Blocks were missed, and the fields are dry."
        Weather.FAMINE -> "There is little to eat. They walk to the temple."
        Weather.DISEASE -> "A sickness came. The village said goodbye to some."
        Weather.ENDLESS_SUN -> "The night had no rest, and the sun did not set."
        Weather.HEATWAVE -> "Fires on the hill. Everybody carries water."
        Weather.SEVERE_HEAT -> "The heat took some of the old ones."
        else -> w.label
    }

    /** A day's weather in a word or two, and which of the three it was about ("cold", "dry", "heat", or "good"). */
    fun weather(d: DayClimate): Pair<String, String> = worst(d)?.let { w -> w.label to WORRY[w.habit].orEmpty().ifEmpty { "good" } }
        ?: (d.all.filter { it != Weather.CALM }.joinToString(", ") { it.label }.ifEmpty { "A quiet day" } to "good")

    private val WORRY = mapOf(com.riziuzi.bamboo.world.Habit.SUN to "cold", com.riziuzi.bamboo.world.Habit.RAIN to "dry", com.riziuzi.bamboo.world.Habit.COOL to "heat")

    /** The days since the island was last looked at (two or more; one day away needs no telling), oldest first. */
    fun away(sky: List<DayClimate>, seen: String?, today: LocalDate, minutes: (LocalDate) -> Int): List<List<Any?>> {
        if (seen.isNullOrEmpty()) return emptyList()
        val l = sky.filter { it.day > seen && it.day < today.toString() }
        return if (l.size < 2) emptyList() else l.takeLast(7).map { d ->
            val day = LocalDate.parse(d.day)
            val (t, k) = weather(d)
            listOf(dayWord(day, today), t, k, minutes(day))
        }
    }

    fun dayWord(d: LocalDate, today: LocalDate): String = when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
    }

    fun worldLog(first: LocalDate, today: LocalDate, minutes: Map<LocalDate, Int>, sky: List<DayClimate>): List<List<String>> {
        val by = sky.associateBy { it.day }
        val out = mutableListOf<List<String>>()
        var d = today
        while (!d.isBefore(first) && out.size < 14 && d.isAfter(today.minusDays(40))) {
            val at = dayWord(d, today)
            by[d.toString()]?.let(::worst)?.let { out += listOf(at, tale(it)) }
            val before = by[d.minusDays(1).toString()]?.let(::worst)
            if (before != null && by[d.toString()]?.disasters?.isEmpty() == true && (minutes[d] ?: 0) > 0) out += listOf(at, "You worked, and it is over. They dance.")
            minutes[d]?.takeIf { it > 0 }?.let { out += listOf(at, "${Coaches.span(it)} of work. New plants grew.") }
            STAGES.firstOrNull { it.first == WorldRules.dayIndex(first, d) + 1 && it.first > 1 }?.let { out += listOf(at, it.second) }
            d = d.minusDays(1)
        }
        if (minutes.values.sum() > 0 && out.size < 14) out += listOf(dayWord(first, today), STAGES[0].second)
        return out
    }

    /** The island's days from the phone's records ([IslandDays]). */
    suspend fun island(ctx: Context, today: LocalDate = LocalDate.now()): List<IslandDay> {
        val dao = BambooDb.get(ctx).dao()
        val first = WorldEngine.ensure(ctx).firstDay
        val from = LocalDate.parse(first).minusDays(1).toString()
        val blocks = dao.blocksBetween(from, today.toString())
        val scores = ClimateRules.days(ClimateMarks.of(blocks, dao.plannedBetween(from, today.toString()), ClimateEngine.away(ctx)))
        val sessions = blocks.filter { it.blockType == BlockType.FOCUS.name && it.completedSessions > 0 }.groupBy { LocalDate.parse(it.habitDay) }.mapValues { (_, l) -> halves(l) }
        return IslandDays.of(today, scores, sessions)
    }

    /** The half hours of a day's blocks: by the check-ins of the older ones, and by the minutes of the newer ones together. */
    private fun halves(l: List<BlockRow>): Int = l.filter { it.kept < 0 }.sumOf { it.completedSessions } + Worked.halves(l.sumOf { it.kept.coerceAtLeast(0) })

    fun world(first: LocalDate, today: LocalDate, blocks: List<BlockRow>, sky: List<DayClimate>, coins: Int): Map<String, Any?> {
        val grown = blocks.filter { it.blockType == BlockType.FOCUS.name && it.completedSessions > 0 }.groupBy { LocalDate.parse(it.habitDay) }
        val n = WorldRules.dayIndex(first, today) + 1
        val halves = grown.mapValues { (_, l) -> halves(l) }
        val minutes = blocks.filter { it.blockType == BlockType.FOCUS.name }.groupBy { LocalDate.parse(it.habitDay) }.mapValues { (_, l) -> l.sumOf(Worked::minutes) }
        // Nobody lives here yet, so nothing can hurt them: no disaster before the first finished block.
        val now = sky.lastOrNull()?.stress?.takeIf { halves.isNotEmpty() }
        return mapOf(
            // With nothing finished yet there is only the sea and one small beach.
            "day" to if (halves.isEmpty()) 0 else n, "coins" to coins, "cold" to (now?.cold ?: 0), "dry" to (now?.dry ?: 0), "heat" to (now?.heat ?: 0),
            "plots" to (0 until n.coerceAtMost(400)).map { k ->
                val l = grown[first.plusDays(k.toLong())].orEmpty()
                mapOf("p" to l.flatMap { b -> List(Worked.halves(b).coerceIn(1, 3)) { b.plant } }.take(8), "m" to l.sumOf(Worked::minutes))
            },
            "log" to if (halves.isEmpty()) emptyList<Any>() else worldLog(first, today, minutes, sky),
            "lost" to if (halves.isEmpty()) 0 else sky.sumOf { d -> d.all.count { it == Weather.DEEP_FREEZE || it == Weather.DISEASE || it == Weather.SEVERE_HEAT } },
        )
    }

    // ------------------------------------------------------------------ the block that runs, and the one that ended

    /** How long a block really runs (the one-minute test is a half hour squeezed into a minute); 0 for a stopwatch. */
    private fun realMinutes(b: BlockRow): Int = if (b.plannedMinutes <= 0) 0 else (Rules.plannedMs(b.plannedMinutes, b.sessionMs) / 60_000L).toInt().coerceAtLeast(1)

    /** A test shows its true length, also when that is only some seconds. */
    private fun shownMinutes(b: BlockRow): Number = if (FocusEngine.isTest(b.clientEventId)) Rules.plannedMs(b.plannedMinutes, b.sessionMs) / 60_000.0 else realMinutes(b)

    fun run(b: BlockRow, sessions: List<SessionRow>, id: String?, name: String, look: Pair<String, String>, active: com.riziuzi.bamboo.data.ActiveRow?, pause: FocusEngine.Pause?, now: Long, graceMs: Long, desk: Boolean, dot: Int?): Map<String, Any?> = mapOf(
        "id" to (id ?: "free"), "key" to b.clientEventId, "n" to name, "art" to look.first, "tone" to look.second, "min" to shownMinutes(b),
        "el" to FocusEngine.focusedMs(b, active, pause, now), "at" to now, "graceEnd" to if (b.queueId == null && now < b.startedAtUtc + graceMs) b.startedAtUtc + graceMs else 0,
        "paused" to (pause?.takeIf { it.blockId == b.clientEventId }?.pausedAtUtc ?: 0), "plant" to b.plant, "sess" to b.completedSessions, "of" to if (b.plannedMinutes <= 0) 1 else b.targetSessions, "ev" to (if (b.gap > 0) b.gap else Rules.SESSION_MINUTES),
        "desk" to desk, "dot" to dot, "title" to (b.title ?: ""), "auto" to if (b.queueId != null) 1 else 0, "from" to b.startedAtUtc, "coins" to sessions.sumOf { it.coinsAwarded },
        // The time of a check-in has come, and nobody has answered yet.
        "ask" to (active != null && active.blockId == b.clientEventId && active.awaitingVoiceReply),
    )

    /** The three sounds of the alarm: what can be chosen, and what is chosen. */
    private fun sounds(ctx: Context): Map<String, Any?> = AlarmSounds.now(ctx).let { s ->
        mapOf("bird" to s.bird, "bamboo" to s.bamboo, "bed" to s.bed, "every" to if (s.everyMorning) 1 else 0,
            "birds" to AlarmSounds.birds.map { listOf(it.key, it.name) }, "bamboos" to AlarmSounds.bamboos.map { listOf(it.key, it.name) }, "beds" to AlarmSounds.beds.map { listOf(it.key, it.name) })
    }

    /** What the mornings taught: every one of them as [weekday, minutes until up], and the numbers that follow. */
    private fun morn(ctx: Context): Map<String, Any?> {
        val all = Morning.all(ctx)
        val l = Morning.learning(ctx)
        return mapOf(
            "d" to all.takeLast(84).map { listOf(it.day.dayOfWeek.value - 1, (it.up * 10).roundToInt() / 10.0) }, "w" to l.week, "x" to l.x.map { listOf(it.music, it.pull, it.rise) },
            "loud" to l.ears.at, "own" to if (Morning.ownVolume(ctx)) 1 else 0, "sure" to if (l.ears.done) 1 else 0, "usual" to Mornings.usual(all), "soft" to if (Morning.softOn(ctx)) 1 else 0,
        )
    }

    /** The next morning that could ring, and the mornings on which nothing rings. [at]: the minute of the alarm. */
    fun alarm(o: NightsOff, at: Int, today: LocalDate, minute: Int): Map<String, Any?> =
        mapOf("at" to at, "first" to (if (minute < at) today else today.plusDays(1)).toString(), "off" to o.days.sorted().map { it.toString() }, "open" to if (o.open) 1 else 0, "week" to o.week.map { it.value }.sorted(), "ring" to o.ring.sorted().map { it.toString() })

    /** The morning after (or the end of a nap): when it was, how fast the student got up, and the phone in the night. */
    fun slept(b: BlockRow, push: Int, minuteOf: (Long) -> Int): Map<String, Any?> {
        val end = b.endedAtUtc ?: b.startedAtUtc
        return mapOf(
            "id" to b.clientEventId, "end" to (b.endReason ?: ""), "ok" to (b.endReason == "PUSHUPS_DONE"), "min" to ((end - b.startedAtUtc) / 60_000L).toInt(),
            "bed" to minuteOf(b.startedAtUtc), "up" to minuteOf(end), "late" to (b.wakeDelaySeconds ?: 0), "picks" to b.lockBreachCount, "push" to push,
        )
    }

    fun result(b: BlockRow, sessions: List<SessionRow>, id: String?, name: String, look: Pair<String, String>, touches: Int): Map<String, Any?> {
        val ran = (((b.endedAtUtc ?: b.startedAtUtc) - b.startedAtUtc) / 60_000L).toInt().coerceAtLeast(if (b.completedSessions > 0) 1 else 0)
        val done = b.status == BlockStatus.COMPLETED.name
        val test = FocusEngine.isTest(b.clientEventId)
        return mapOf(
            "id" to b.clientEventId, "test" to (if (test) 1 else 0), "plan" to (id ?: "free"), "n" to name, "min" to if (b.kept >= 0 && !test) b.kept else if (done && b.plannedMinutes > 0) realMinutes(b) else if (b.sessionMs < 1_800_000L) ran else Worked.minutes(b), "coins" to sessions.sumOf { it.coinsAwarded }, "done" to done,
            "touch" to touches, "end" to (b.endReason ?: ""), "grow" to if (done) 100 else Rules.growth(b.plannedMinutes, ran * 60_000L, b.sessionMs).roundToInt(), "fern" to (fernFor == b.clientEventId),
            "tone" to look.second, "art" to look.first,
        )
    }

    // ------------------------------------------------------------------ gathering it all

    private fun ui(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

    suspend fun input(ctx: Context, now: Long = System.currentTimeMillis(), since: LocalDate = LocalDate.now().minusMonths(2).withDayOfMonth(1).minusDays(8)): Analytics.Input {
        val dao = BambooDb.get(ctx).dao()
        val from = since.toString()
        return joined(ctx, Analytics.Input(
            dao.blocksSince(from).first(), dao.sessionsSince(from).first(),
            Attendance.all(ctx).filter { Evening.checkIn(it.kind) }.map { Analytics.Miss(it.fromMs, it.toMs, it.answer == "yes") }, DayPlan.real(ctx, dao.plan()), ZoneId.systemDefault(), now,
        ))
    }

    /** What the student joined and separated by hand. */
    fun ownNames(ctx: Context) = SameName.Own.of(Choices.text(ctx, "names", ""))

    /** The same with every subject under the name of its group: "Maths", "maths" and "Math" count together. */
    private fun joined(ctx: Context, i: Analytics.Input): Analytics.Input {
        val minutes = i.stretches.filter { !it.subject.isNullOrBlank() }.groupBy { it.subject!! }.mapValues { (_, l) -> l.sumOf { it.minutes } }
        val groups = SameName.groups(minutes, ownNames(ctx))
        val to = groups.flatMap { g -> g.all.map { it.first to g.name } }.filter { it.first != it.second }.toMap()
        if (to.isEmpty()) return Analytics.Input(i.blocks, i.sessions, i.misses, i.plan, i.zone, i.now, groups)
        fun n(s: String?) = s?.let { to[it] ?: it }
        return Analytics.Input(i.blocks.map { it.copy(subject = n(it.subject)) }, i.sessions.map { it.copy(subjectTag = n(it.subjectTag)) }, i.misses, i.plan.map { it.copy(subject = n(it.subject)) }, i.zone, i.now, groups)
    }

    /** What a run is called: its planned block's name, or the subject heard most in it, or its title. */
    private fun titleOf(b: BlockRow, byId: Map<String, PlanItem>, sessions: List<SessionRow>, slot: (String) -> String?): String =
        itemOf(b, slot)?.let { byId[it] }?.let(::name)
            ?: sessions.filter { it.blockId == b.clientEventId && !it.subjectTag.isNullOrBlank() }.groupingBy { it.subjectTag!! }.eachCount().maxByOrNull { it.value }?.key
            ?: b.title?.takeIf { it.isNotBlank() } ?: "Focus"

    /** An earlier day, week or month of Habit Analytics: [off] of them back. */
    suspend fun past(ctx: Context, view: String, off: Int): Map<String, Any?> = withContext(Dispatchers.Default) {
        val today = LocalDate.now()
        com.riziuzi.bamboo.text.Topics.load(ctx)
        val ref = lastDay(view, off, today)
        val i = input(ctx, since = minOf(Analytics.mondayOf(ref).minusWeeks(1), ref.withDayOfMonth(1)).minusDays(8))
        val byId = BambooDb.get(ctx).dao().plan().associateBy { it.id }
        val slot = { id: String -> ui(ctx).getString("slot:$id", null) }
        mapOf("v" to view, "off" to off, "an" to analytics(i, BambooDb.get(ctx).dao().activeTags(), { titleOf(it, byId, i.sessions, slot) }, WakePushups.now(ctx), ref))
    }

    /** The last day of the day, week or month that lies [off] back (today at the latest). */
    fun lastDay(view: String, off: Int, today: LocalDate): LocalDate {
        val n = off.coerceAtLeast(0).toLong()
        val d = when (view) {
            "week" -> Analytics.mondayOf(today).minusWeeks(n).plusDays(6)
            "month" -> YearMonth.from(today).minusMonths(n).atEndOfMonth()
            else -> today.minusDays(n)
        }
        return if (d.isAfter(today)) today else d
    }

    /** One plot of the island: whose work grew there, and the weather of its day. */
    suspend fun plot(ctx: Context, index: Int): Map<String, Any?> = withContext(Dispatchers.Default) {
        val dao = BambooDb.get(ctx).dao()
        val today = LocalDate.now()
        val d = LocalDate.parse(WorldEngine.ensure(ctx).firstDay).plusDays(index.toLong())
        val blocks = dao.blocksBetween(d.toString(), d.toString()).filter { it.blockType == BlockType.FOCUS.name && it.completedSessions > 0 }.sortedBy { it.startedAtUtc }
        val said = blocks.flatMap { dao.sessionsOf(it.clientEventId) }
        val tags = dao.activeTags()
        val byId = dao.plan().associateBy { it.id }
        val slot = { id: String -> ui(ctx).getString("slot:$id", null) }
        val w = climate?.days?.firstOrNull { it.day == d.toString() }?.let(::weather)
        mapOf(
            "i" to index, "d" to dayWord(d, today), "l" to blocks.map { b ->
                val n = titleOf(b, byId, said, slot)
                listOf(n, Worked.minutes(b), PlantSpecies.of(b.plant).name, tone(n, tags).second, b.plant)
            },
            "wx" to w?.first, "k" to w?.second,
        )
    }

    suspend fun text(ctx: Context): String = withContext(Dispatchers.Default) { Json.of(read(ctx)) }

    suspend fun read(ctx: Context): Map<String, Any?> {
        val dao = BambooDb.get(ctx).dao()
        com.riziuzi.bamboo.plan.OneDay.turn(ctx)
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val prefs = ui(ctx)
        val inp = input(ctx, now)
        // The screen shows the whole plan, the example of a new phone included; only the calculation leaves it out.
        val items = dao.plan()
        val tags = dao.activeTags()
        val latest = dao.latestBlock().first()
        val active = dao.active()
        val pause = FocusEngine.pauseState(ctx).value
        val slot = { id: String -> prefs.getString("slot:$id", null) }
        val byId = items.associateBy { it.id }
        fun titleOf(b: BlockRow): String = titleOf(b, byId, inp.sessions, slot)
        fun minuteOf(ms: Long) = ((ms - dayStart) / 60_000L).toInt()
        val todays = inp.blocks.filter { it.habitDay == today.toString() }
        val runs = HashMap<String, BlockRow>()
        val gone = DayPlan.goneToday(ctx)
        todays.groupBy { itemOf(it, slot) }.forEach { (id, l) -> if (id != null) together(l, byId[id] ?: gone.firstOrNull { it.id == id })?.let { runs[id] = it } }
        val skipped = DayPlan.skippedToday(ctx, items)
        val touches = Touches.all(ctx)
        val shelf = PlantShop.now(ctx)
        val hs = HomeSettings.now(ctx)
        val coins = dao.coinsNow()
        val night = items.firstOrNull { kind(it) == "sleep" }
        val wake = night?.let { DayPlan.endMinute(it) } ?: prefs.getInt("wakeMinute", 390)
        val running = latest?.takeIf { it.status == BlockStatus.IN_PROGRESS.name && it.blockType == BlockType.FOCUS.name }
        val chosen = Subjects.chosen(ctx)
        fun lookOf(b: BlockRow, n: String) = itemOf(b, slot)?.let { byId[it] }?.let { look(it, tags) } ?: tone(n, tags)
        fun shownName(b: BlockRow): String = itemOf(b, slot)?.let { byId[it] }?.let(::name) ?: b.title?.takeIf { it.isNotBlank() } ?: chosen ?: "Focus"
        val run = running?.let { b ->
            val n = shownName(b)
            val desk = CheckPhoto.on(ctx) && FocusService.asks(ctx, b)
            // The dot shows the last check-in of this block: somebody is in its photo, or nobody.
            val dot = if (!desk) null else DeskPhotos.all(ctx).firstOrNull { it.blockId == b.clientEventId }?.let { if (it.result == "yes") 1 else 0 }
            run(b, inp.sessions.filter { it.blockId == b.clientEventId }, itemOf(b, slot)?.takeIf { it in byId }, n, if (itemOf(b, slot) in byId) lookOf(b, n) else tone(chosen, tags), active, pause, now, FocusTiming.graceMs(ctx), desk, dot) + ("voice" to if (FocusService.asks(ctx, b)) 1 else 0) + ("kuro" to kuro(ctx))
        }
        val ended = latest?.takeIf {
            it.status != BlockStatus.IN_PROGRESS.name && it.blockType == BlockType.FOCUS.name && it.endReason != "BLOCK_RUNNING" && it.clientEventId != prefs.getString("dismissedResult", null) &&
                (it.endedAtUtc ?: 0L) > maxOf(now - 12 * 3_600_000L, prefs.getLong("cancelledAt", 0L))
        }
        if (ended != null && !FocusEngine.isTest(ctx, ended.clientEventId) && PlantShop.checkFirstSession(ctx)) fernFor = ended.clientEventId
        val result = ended?.let { b ->
            val n = shownName(b)
            result(b, dao.sessionsOf(b.clientEventId), itemOf(b, slot)?.takeIf { it in byId }, n, if (itemOf(b, slot) in byId) lookOf(b, n) else tone(chosen, tags), Touches.between(touches, b.startedAtUtc, b.endedAtUtc ?: now).size)
        }
        val slept = latest?.takeIf {
            it.status != BlockStatus.IN_PROGRESS.name && it.blockType == BlockType.SLEEP_WAKE.name && it.endReason != "BLOCK_RUNNING" &&
                it.clientEventId != prefs.getString("dismissedResult", null) && (it.endedAtUtc ?: 0L) > now - 5 * 3_600_000L &&
                // Ended again before the sleep had begun: there is nothing to show.
                (it.endReason == "PUSHUPS_DONE" || (it.endedAtUtc ?: 0L) - it.startedAtUtc >= 5 * 60_000L)
        }
        val focusToday = todays.filter { it.blockType == BlockType.FOCUS.name && it.endReason != "BLOCK_RUNNING" }
        val free = focusToday.sumOf { b -> val e = b.endedAtUtc ?: now; (e - b.startedAtUtc - Touches.held(touches, b.startedAtUtc, e)).coerceAtLeast(0L) } / 60_000L
        val w = WorldEngine.ensure(ctx)
        val first = LocalDate.parse(w.firstDay)
        val sky = (climate ?: withTimeoutOrNull(2_500) { ClimateEngine.flow(ctx).first() }?.also { climate = it })?.days.orEmpty()
        val minutesToday = inp.minutesOn(today)
        val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val next = DayPlan.announced(ctx, DayPlan.real(ctx, items), now, zone)
        return buildMap {
            put("coins", coins); put("onboarded", Choices.flag(ctx, "onboarded")); com.riziuzi.bamboo.plan.FirstDay.map(ctx, items, now)?.let { f -> put("first", if (f["on"] == 1) f + ("exams" to com.riziuzi.bamboo.plan.FirstDay.exams(ctx)) else f + ("fin" to inp.blocks.any { it.blockType == BlockType.FOCUS.name && it.completedSessions > 0 })) }; put("storyseen", Choices.flag(ctx, "storyseen")); put("name", PlantSpecies.of(shelf.chosen).name)
            put("pro", com.riziuzi.bamboo.pay.Pro.open(ctx)); put("pay", com.riziuzi.bamboo.pay.Pro.state(ctx)); put("store", if (Choices.store(ctx)) 1 else 0); put("woven", Backdrop.woven); put("weave", Choices.text(ctx, "weave", "tapestry")); put("night", AppLook.night)
            put("plan", plan(items, gone, runs, skipped, tags, today, (items - DayPlan.real(ctx, items).toSet()).map { it.id }.toSet(), Gap.now(ctx), items.filter { GoOn.holds(ctx, it, DayPlan.ref(it.id, today)) }.map { it.id }.toSet(), ::minuteOf)); put("mine", if (items.none { !DayPlan.untouched(it) }) 0 else 1)
            // The minutes of a week that the student has planned: the plan of a new phone does not count.
            put("planweek", items.filter { it.blockType == BlockType.FOCUS.name && !DayPlan.untouched(it) }.sumOf { i -> i.minutes * (0..6).count { i.runsOn(today.plusDays(it.toLong())) } })
            put("oneday", if (com.riziuzi.bamboo.plan.OneDay.kept(ctx, now) != null) 1 else 0); put("dayview", Choices.text(ctx, "dayview", "house"))
            put("gone", takenOff(items, DayPlan.goneToday(ctx), runs))
            put("gaps", gaps(Attendance.all(ctx), { id -> inp.blocks.firstOrNull { it.clientEventId == id }?.let(::titleOf) ?: "Focus" }, dayStart))
            put("tags", tags.map { t -> val (art, c) = paper(t.color); mapOf("n" to t.name, "c" to c, "art" to art) })
            put("tag", chosen); put("min", prefs.getInt("minutes", 60)); put("voice", if (Choices.on(ctx, "voicecheck")) 1 else 0); put("vfree", if (Choices.on(ctx, "voicefree")) 1 else 0); put("desk", CheckPhoto.on(ctx))
            // The loop: on or off, its break, and the round that waits. And the way back to work, if somebody needs one now.
            put("loop", mapOf("on" to if (Loop.on(ctx)) 1 else 0, "br" to Loop.breakMinutes(ctx), "next" to Loop.next(ctx)?.let { mapOf("at" to it.atUtc, "min" to it.minutes, "n" to (it.title ?: chosen ?: "Focus"), "round" to it.round) }))
            val due = runCatching { Back.offer(ctx) }.getOrNull()
            (due ?: runCatching { Back.offer(ctx, Back.Step.EASY) }.getOrNull())?.let { o -> val w = Back.words(o); put("back", mapOf("due" to if (due == null) 0 else 1, "step" to o.step.ordinal, "n" to o.subject, "a" to o.first, "o" to o.second, "t" to w.first, "s" to w.second, "min" to o.min, "last" to o.last)) }
            // The message that stands now: why it is there, what to do, and what the student gets from it.
            put("help", runCatching { com.riziuzi.bamboo.focus.Help.look(ctx, inp, today) }.getOrNull()?.let { h ->
                mapOf("k" to h.m.k, "who" to h.m.who, "t" to h.m.title, "why" to h.m.why, "what" to h.m.what, "get" to h.m.get, "b" to h.m.button, "act" to h.m.act.name, "sub" to h.m.subject, "min" to h.m.minutes, "days" to h.week, "unit" to h.unit, "test" to if (com.riziuzi.bamboo.focus.Help.isTest(ctx)) 1 else 0)
            })
            put("snd", mapOf("on" to hs.soundOn, "key" to hs.sound.name, "list" to HomeSettings.Sound.entries.map { listOf(it.name, it.label) }))
            put("own", shelf.owned); put("plant", shelf.chosen); put("sort", shelf.sort.name); put("sorts", PlantShop.Sort.entries.map { listOf(it.name, it.label) })
            put("wake", wake); put("bed", night?.startMinute ?: 1380); put("push", WakePushups.now(ctx)); put("nap", prefs.getBoolean("nap", false)); put("napm", prefs.getInt("napMinutes", 30))
            put("run", run); put("result", if (run == null) result else null); put("sleep", if (run == null) slept?.let { slept(it, WakePushups.now(ctx), ::minuteOf) + ("nap" to it.clientEventId.equals(com.riziuzi.bamboo.sleep.SleepEngine.lastNap(ctx))) + ("ask" to if (Morning.asks(ctx)) 1 else 0) } else null)
            put("alarm", alarm(Morning.off(ctx), wake, today, minuteOf(now)))
            // What Kon found out about the blocks that broke off, and the week in which he changes one thing.
            WhyBroke.look(ctx, inp, today, ::titleOf)?.let { w ->
                put("why", mapOf("k" to w.k, "n" to w.n, "a" to if (w.k == "door") AppGuard.name(ctx, w.a) else w.a, "b" to if (w.k == "door") AppGuard.name(ctx, w.b) else w.b, "m" to w.m, "to" to w.to, "len" to w.length, "until" to w.from!!.plusDays(WhyRule.DAYS - 1L).toString(), "seen" to if (w.seen) 1 else 0))
            }
            put("morn", morn(ctx)); put("sounds", sounds(ctx)); put("place", Place.say(ctx))
            // The time of a block runs and nobody studies: Home offers to continue, until its planned end.
            GoOn.offer(ctx, now)?.let { o -> put("goon", mapOf("id" to o.item.id, "n" to DayPlan.title(o.item), "m" to o.minutes, "to" to minuteOf(o.endUtc), "ran" to (dao.runsForPlan(o.ref).lastOrNull()?.endReason.let { it != null && it != "BLOCK_RUNNING" }))) }
            put("onwidget", com.riziuzi.bamboo.rest.NextWidget.ids(ctx).isNotEmpty())
            // Off on the widget: until when it stays quiet, and whether the alarm is off too.
            if (com.riziuzi.bamboo.rest.Rest.resting(ctx, now)) put("rest", mapOf("until" to com.riziuzi.bamboo.rest.Rest.until(ctx).let { if (it == com.riziuzi.bamboo.rest.Rest.UNTIL_ON) 0L else it }, "alarm" to !Choices.on(ctx, "offalarm")))
            put("wx", mapOf("k" to com.riziuzi.bamboo.phone.Weather.now(ctx, now)))
            val vids = com.riziuzi.bamboo.phone.Videos.all(ctx)
            put("videos", vids[today].let { v ->
                val b = vids.filterKeys { it < today }.maxByOrNull { it.key }
                mapOf("on" to com.riziuzi.bamboo.phone.Videos.wanted(ctx), "active" to (com.riziuzi.bamboo.phone.Videos.activeSince(ctx) > 0L), "n" to (v?.n ?: 0), "min" to ((v?.ms ?: 0L) / 60_000L).toInt(), "over" to android.provider.Settings.canDrawOverlays(ctx), "count" to com.riziuzi.bamboo.phone.Videos.counts(ctx),
                    "minutes" to com.riziuzi.bamboo.phone.Videos.minutesOnly(ctx), "can" to com.riziuzi.bamboo.phone.Videos.canCount(ctx), "watch" to if (com.riziuzi.bamboo.phone.KuroWatch.due(ctx)) 1 else 0, "may" to com.riziuzi.bamboo.phone.KuroWatch.can(ctx), "usage" to AppGuard.allowed(ctx), "stop" to com.riziuzi.bamboo.phone.KuroOverlay.stoppedAt(ctx), "app" to com.riziuzi.bamboo.phone.Videos.app(ctx)?.let { AppGuard.name(ctx, it) }, "before" to b?.let { (d, x) -> listOf(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH), x.n) })
            })
            // Neither widget nor notifications: blocks start in silence. Bamboo says so once, also to somebody who did not want the widget before.
            val mute = !ctx.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled() && !Choices.flag(ctx, "mutesaid")
            put("mute", mute)
            put("widget", (mute || !Choices.flag(ctx, "widgetasked")) && inp.blocks.any { it.blockType == BlockType.FOCUS.name && it.completedSessions > 0 } && com.riziuzi.bamboo.rest.NextWidget.canOffer(ctx))
            put("touch", mapOf("free" to free, "today" to focusToday.sumOf { b -> Touches.between(touches, b.startedAtUtc, b.endedAtUtc ?: now).size }))
            put("world", world(first, today, dao.blocksBetween(w.firstDay, today.toString()), sky, coins) + ("away" to away(sky, ClimateSeen.seenThrough(ctx), today) { d -> inp.minutesOn(d) }))
            // The island of the World tab: its days, and how many of them had passed when it was last looked at.
            put("god", mapOf("days" to island(ctx, today).map { it.map() }, "seen" to (Choices.text(ctx, "godseen").toIntOrNull() ?: 0), "first" to if (Choices.text(ctx, "godfirst").isEmpty()) 0 else 1))
            com.riziuzi.bamboo.text.Topics.load(ctx)
            put("an", analytics(inp, tags, ::titleOf, WakePushups.now(ctx))); put("age", ChronoUnit.DAYS.between(first, today).toInt())
            // The friends' short stories: the raw numbers (the screens find the words), and the cards behind "More from".
            val extra = storyExtra(ctx, tags, touches, coins, inp.blocks.filter { it.blockType == BlockType.FOCUS.name && it.endReason != null && !Worked.whole(it) && it.status != BlockStatus.COMPLETED.name && it.status != BlockStatus.IN_PROGRESS.name }.map { it.clientEventId }.toSet(),
                dao.halvesBySubject().groupBy { it.name.trim() }.mapValues { (_, l) -> l.sumOf { it.n } / 2f })
            put("story", StoryNumbers.story(inp, extra, { b -> lookOf(b, titleOf(b)).first }, ::titleOf) + mapOf("seen" to Choices.text(ctx, "storyseenat"), "recall" to Choices.text(ctx, "recall"), "off" to Choices.text(ctx, "recalloff")))
            // Kuro has numbers only while he is on.
            val kuro = com.riziuzi.bamboo.phone.Videos.activeSince(ctx)
            put("kpi", StoryNumbers.kpi(inp, extra).filterKeys { kuro > 0L || !it.startsWith("kuro-") })
            put("coach", Coaches.all(inp, touches, if (kuro == 0L) 0L else maxOf(kuro, Touches.since(ctx)), AppGuard.reached(ctx)) { PlantSpecies.of(it).name })
            put("panel", mapOf(
                "today" to if (minutesToday > 0) Coaches.span(minutesToday) else "", "wait" to Attendance.open(ctx).size, "week" to Analytics.week(inp, today).total.let { if (it > 0) Coaches.span(it) else "" },
                "next" to (next?.let { n -> "${name(n.item)} ${DayPlan.label(n.item.startMinute).lowercase().replace(":00", "")}" } ?: ""),
                "days" to week.map { d -> inp.minutesOn(d) > 0 },
            ))
            // The Test page (not in the Play Store): the next tried alarm, and what each coach has recorded.
            if (!Choices.store(ctx)) put("trial", Tries.trial(ctx) + ("live" to Tries.live(ctx, today, focusToday.count { it.status == BlockStatus.COMPLETED.name && !FocusEngine.isTest(ctx, it.clientEventId) }, minutesToday, week.count { d -> inp.minutesOn(d) > 0 }, coins,
                inp.blocks.count { it.blockType == BlockType.FOCUS.name && it.status == BlockStatus.COMPLETED.name }, focusToday.sumOf { b -> Touches.between(touches, b.startedAtUtc, b.endedAtUtc ?: now).size })))
            put("set", settings(ctx, hs, night?.startMinute, night?.let { DayPlan.endMinute(it) }) + ("need" to tags.map { listOf(it.name, extra.need[it.name] ?: 0) }))
        }
    }

    /** What the stories need beside the records. The exam is a date the student may give in Settings. */
    fun storyExtra(ctx: Context, tags: List<TagRow>, touches: List<Touches.Touch>, coins: Int, broken: Set<String> = emptySet(), ever: Map<String, Float> = emptyMap()): StoryNumbers.Extra {
        fun day(k: String) = runCatching { LocalDate.parse(Choices.text(ctx, k)) }.getOrNull()
        return StoryNumbers.Extra(
            touches, Touches.since(ctx), runCatching { com.riziuzi.bamboo.desk.DeskPhotos.all(ctx).count { it.file != null && it.result == com.riziuzi.bamboo.ui.MORNING } }.getOrDefault(0), Choices.text(ctx, "examname"), day("exam"), day("examfrom"), tags.map { it.name }.toSet(), coins,
            com.riziuzi.bamboo.phone.Traces.door(com.riziuzi.bamboo.phone.Traces.all(ctx), broken)?.let { (a, b) -> AppGuard.name(ctx, a) to AppGuard.name(ctx, b) }, com.riziuzi.bamboo.phone.Videos.all(ctx),
            examNeed(ctx, tags.map { it.name }), ever, if (com.riziuzi.bamboo.phone.Steps.on(ctx)) com.riziuzi.bamboo.phone.Steps.all(ctx) else emptyMap(),
        )
    }

    /** The hours of every subject until the exam: from a study plan, or what the student typed. Empty without an exam. */
    fun examNeed(ctx: Context, subjects: List<String>): Map<String, Int> {
        fun day(k: String) = runCatching { LocalDate.parse(Choices.text(ctx, k)) }.getOrNull()
        val to = day("exam") ?: return emptyMap()
        return com.riziuzi.bamboo.core.ExamHours.need(Choices.text(ctx, "examname"), subjects, ChronoUnit.DAYS.between(day("examfrom") ?: LocalDate.now(), to).toInt(), com.riziuzi.bamboo.core.ExamHours.read(Choices.text(ctx, "examneed")))
    }

    /** What Kuro does in a block, apps first, then Do Not Disturb. 2: it is so. 1: Android has to allow it first. 0: switched off in Settings, or by hand. */
    private fun kuro(ctx: Context): List<Int> {
        val quiet = com.riziuzi.bamboo.phone.Quiet
        return listOf(
            if (!Choices.on(ctx, "block")) 0 else if (!AppGuard.allowed(ctx) || !android.provider.Settings.canDrawOverlays(ctx)) 1 else 2,
            if (!quiet.wanted(ctx)) 0 else if (!quiet.allowed(ctx)) 1 else if (quiet.on(ctx)) 2 else 0,
        )
    }

    private fun settings(ctx: Context, hs: HomeSettings.State, bed: Int?, wake: Int?): Map<String, Any?> {
        val on = { k: String -> Choices.on(ctx, k) }
        return mapOf(
            "ring" to AlarmSounds.now(ctx).let { s -> if (s.everyMorning) "A new one each day" else AlarmSounds.bird(s.bird).name }, "push" to WakePushups.now(ctx), "photo" to MorningPhoto.on(ctx),
            "over" to android.provider.Settings.canDrawOverlays(ctx), "clear" to (AlarmGuard.batteryFree(ctx) && AlarmGuard.forceStoppedAt(ctx) == 0L),
            "snd" to if (hs.soundOn) hs.sound.label else "Off", "voicelang" to when (VoiceSettings.now(ctx).lang) { VoiceLang.ENGLISH -> "English"; VoiceLang.HINDI -> "Hindi"; VoiceLang.MIX -> "Hindi and English" },
            "aloud" to on("aloud"), "cam" to CheckPhoto.on(ctx), "block" to on("block"), "dnd" to com.riziuzi.bamboo.phone.Quiet.wanted(ctx), "dndok" to com.riziuzi.bamboo.phone.Quiet.allowed(ctx), "blockall" to AppGuard.every(ctx), "blocksleep" to on("blocksleep"), "apps" to AppGuard.label(ctx), "usage" to AppGuard.allowed(ctx),
            "nplan" to on("nplan"), "nend" to on("nend"), "nworld" to on("nworld"), "nday" to on("nday"), "nback" to on("nback"), "nboth" to on("nboth"), "voicecheck" to on("voicecheck"), "gap" to Gap.now(ctx), "startsound" to on(BeginSound.KEY), "loop" to Loop.on(ctx), "loopbreak" to Loop.breakMinutes(ctx),
            "home" to hs.dayView.name, "sfx" to on("sfx"), "look" to AppLook.mode.name.lowercase(), "bg" to Backdrop.kind.name, "weave" to Choices.text(ctx, "weave", "tapestry"), "pan" to on("pan"), "steps" to com.riziuzi.bamboo.phone.Steps.on(ctx), "stepcan" to com.riziuzi.bamboo.phone.Steps.can(ctx), "tests" to on("tests"), "offalarm" to on("offalarm"), "softset" to if (on("soft")) Morning.softSet(ctx).name else "off", "readtext" to if (Morning.reads(ctx)) 1 else 0, "game" to on("game"), "place" to Place.on(ctx), "weather" to com.riziuzi.bamboo.phone.Weather.town(ctx), "exam" to Choices.text(ctx, "exam"), "examname" to Choices.text(ctx, "examname"), "perms" to gateMissing(ctx), "bed" to bed, "wake" to wake,
        )
    }
}
