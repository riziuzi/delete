package com.riziuzi.bamboo.web

import android.content.Context
import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.data.TagRow
import com.riziuzi.bamboo.desk.DeskCheck
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.sleep.AlarmGuard
import com.riziuzi.bamboo.sleep.AlarmSounds
import com.riziuzi.bamboo.sleep.MorningPhoto
import com.riziuzi.bamboo.sleep.WakePushups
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
import com.riziuzi.bamboo.world.ClimateSeen
import com.riziuzi.bamboo.world.DayClimate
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

    /** The island's last known weather, kept fresh while the screens are open. */
    @Volatile var climate: Climate? = null

    /** The block whose end gave the first Fiddlehead Fern (said once, on its result). */
    @Volatile var fernFor: String? = null

    fun kind(i: PlanItem) = if (i.blockType == BlockType.FOCUS.name) "focus" else if (i.nap) "nap" else "sleep"

    /** [i] at its new time. A new length stays within what that kind can really run: a focus block ends by itself after its last session. */
    fun moved(i: PlanItem, a: Int, b: Int): PlanItem {
        val wanted = b - a
        val minutes = if (wanted == i.minutes) wanted else when (kind(i)) {
            "focus" -> wanted.coerceIn(15, Rules.MAX_FOCUS_MINUTES)
            "nap" -> wanted.coerceIn(10, 180)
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

    fun plan(items: List<PlanItem>, gone: List<PlanItem>, runs: Map<String, BlockRow>, skipped: Set<String>, tags: List<TagRow>, minuteOf: (Long) -> Int): List<Map<String, Any?>> {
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
                // A tap on a lantern shows its half hours: how many were kept, of how many, and how long it really ran.
                if (kind(i) == "focus") {
                    put("of", (run?.targetSessions ?: Rules.sessionsFor(i.minutes)).coerceAtLeast(1)); put("got", run?.completedSessions ?: 0)
                    if (run?.endedAtUtc != null) put("ran", ((run.endedAtUtc - run.startedAtUtc) / 60_000L).toInt())
                }
                // Planned after its own time had gone by today: it was not missed, it begins tomorrow.
                put("fresh", if (minuteOf(i.createdAtUtc) >= i.startMinute + i.minutes) 1 else 0)
                if (removed) put("gone", 1)
            }
        }
        return items.sortedBy { it.startMinute }.map { one(it, false) } + gone.filter { g -> items.none { it.id == g.id } && runs[g.id]?.let(::didIt) == true }.map { one(it, true) }
    }

    fun gaps(misses: List<Attendance.Miss>, title: (String) -> String, dayStart: Long): List<Map<String, Any?>> =
        misses.filter { it.answer != "yes" && it.fromMs >= dayStart && it.fromMs < dayStart + 86_400_000L }.sortedBy { it.fromMs }.map {
            mapOf("a" to ((it.fromMs - dayStart) / 60_000L).toInt(), "b" to ((it.toMs - dayStart) / 60_000L).toInt(), "key" to it.key, "n" to title(it.blockId), "no" to (it.answer == "no"))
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
        val names = (Analytics.subjects(i, dates.flatMap { i.sessionsOn(it) } + week.days.flatMap { i.sessionsOn(it) }).map { it.first }).distinct().take(5)
        fun sum(days: List<LocalDate>) = days.flatMap { i.sessionsOn(it) }
        fun part(days: List<LocalDate>, nightDays: List<LocalDate>): Map<String, Any?> {
            val ss = sum(days)
            val by = Analytics.subjects(i, ss).toMap()
            val hr = IntArray(18)
            days.forEach { d ->
                val start = i.startOf(d)
                i.sessionsOn(d).forEach { s ->
                    val end = ((s.completedAtUtc - start) / 60_000L).toInt()
                    for (m in (end - i.minutes(s)) until end) { val h = m / 60 - 6; if (h in 0..17) hr[h]++ }
                }
            }
            val yes = Analytics.answers(ss, i.misses.filter { m -> i.dayOf(m.fromMs) in days })
            val nights = nightDays.map { Analytics.nightBefore(i, it) }
            val good = nights.filterNotNull()
            val ups = days.count { d -> i.sleeps.any { b -> b.endReason == "PUSHUPS_DONE" && i.dayOf(b.endedAtUtc!!) == d } }
            val push = when {
                days.size == 1 -> good.lastOrNull()?.takeIf { ups > 0 }?.let { "done at ${clock(it.upMs, i.zone)}" + (it.wakeMinutes?.let { m -> if (m < 1) ", at once" else ", $m min after the ring" } ?: "") } ?: ""
                ups == 0 -> ""
                else -> "$ups morning${if (ups == 1) "" else "s"}, ${ups * pushups} push-ups"
            }
            return mapOf(
                "sb" to names.map { h1(by[it] ?: 0) }, "hr" to hr.toList(), "kept" to listOf(yes.yes + yes.unsure, yes.total),
                "sleep" to if (good.isEmpty()) 0 else good.map { (it.up - it.bed) * 60 }.average().roundToInt(),
                "night" to nights.takeLast(if (days.size == 1) 1 else 7).map { n -> n?.let { listOf((it.bed * 60).roundToInt(), (it.up * 60).roundToInt()) } }, "push" to push,
                // What was said at the check-ins, how they were answered, and how often the desk camera saw a face.
                "ans" to listOf(yes.yes, yes.unsure, yes.missed), "words" to Analytics.words(ss, 10).map { w -> listOf(w.word, w.count, w.subject?.let { n -> tone(n, tags).second }) },
                "desk" to if (ss.none { it.cameraVerified }) null else (ss.count { it.cameraVerified } * 100f / ss.size).roundToInt(),
            )
        }
        val soFar = week.days.filter { !it.isAfter(now) }
        val one = Analytics.day(i, today)
        val mine = i.focus.filter { i.dayOf(it.startedAtUtc) == today && it.completedSessions > 0 }.sortedBy { it.startedAtUtc }
        fun min(ms: Long) = ((ms - i.startOf(today)) / 60_000L).toInt()
        return mapOf(
            "today" to today.dayOfWeek.value - 1, "dom" to today.dayOfMonth, "mname" to today.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH), "month" to part(dates, dates),
            "dow1" to today.withDayOfMonth(1).dayOfWeek.value - 1, "dim" to today.lengthOfMonth(),
            "subj" to names.map { n -> listOf(n, tone(n, tags).second) },
            "wk" to week.minutes.map(::h1), "lw" to week.lastMinutes.map(::h1), "mo" to month.days.map { h1(it.coerceAtLeast(0)) },
            "day" to part(listOf(today), listOf(today)) + mapOf(
                "longest" to (mine.maxOfOrNull { it.completedSessions * (it.sessionMs / 60_000L).toInt() } ?: 0),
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
                mapOf("n" to t, "a" to min(b.startedAtUtc), "b" to maxOf(min(b.startedAtUtc) + 1, min(b.endedAtUtc ?: i.now)), "art" to art, "tone" to tone)
            },
        )
    }

    private fun clock(ms: Long, zone: ZoneId): String = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let { "${if (it.hour % 12 == 0) 12 else it.hour % 12}:${it.minute.toString().padStart(2, '0')}" }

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
    fun away(sky: List<DayClimate>, seen: String?, today: LocalDate, halves: (LocalDate) -> Int): List<List<Any?>> {
        if (seen.isNullOrEmpty()) return emptyList()
        val l = sky.filter { it.day > seen && it.day < today.toString() }
        return if (l.size < 2) emptyList() else l.takeLast(7).map { d ->
            val day = LocalDate.parse(d.day)
            val (t, k) = weather(d)
            listOf(dayWord(day, today), t, k, halves(day) * 30)
        }
    }

    fun dayWord(d: LocalDate, today: LocalDate): String = when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
    }

    fun worldLog(first: LocalDate, today: LocalDate, halves: Map<LocalDate, Int>, sky: List<DayClimate>): List<List<String>> {
        val by = sky.associateBy { it.day }
        val out = mutableListOf<List<String>>()
        var d = today
        while (!d.isBefore(first) && out.size < 14 && d.isAfter(today.minusDays(40))) {
            val at = dayWord(d, today)
            by[d.toString()]?.let(::worst)?.let { out += listOf(at, tale(it)) }
            val before = by[d.minusDays(1).toString()]?.let(::worst)
            if (before != null && by[d.toString()]?.disasters?.isEmpty() == true && (halves[d] ?: 0) > 0) out += listOf(at, "You worked, and it is over. They dance.")
            halves[d]?.takeIf { it > 0 }?.let { out += listOf(at, "${Coaches.span(it * 30)} of work. New plants grew.") }
            STAGES.firstOrNull { it.first == WorldRules.dayIndex(first, d) + 1 && it.first > 1 }?.let { out += listOf(at, it.second) }
            d = d.minusDays(1)
        }
        if (halves.values.sum() > 0 && out.size < 14) out += listOf(dayWord(first, today), STAGES[0].second)
        return out
    }

    fun world(first: LocalDate, today: LocalDate, blocks: List<BlockRow>, sky: List<DayClimate>, coins: Int): Map<String, Any?> {
        val grown = blocks.filter { it.blockType == BlockType.FOCUS.name && it.completedSessions > 0 }.groupBy { LocalDate.parse(it.habitDay) }
        val n = WorldRules.dayIndex(first, today) + 1
        val halves = grown.mapValues { (_, l) -> l.sumOf { it.completedSessions } }
        // Nobody lives here yet, so nothing can hurt them: no disaster before the first finished block.
        val now = sky.lastOrNull()?.stress?.takeIf { halves.isNotEmpty() }
        return mapOf(
            // With nothing finished yet there is only the sea and one small beach.
            "day" to if (halves.isEmpty()) 0 else n, "coins" to coins, "cold" to (now?.cold ?: 0), "dry" to (now?.dry ?: 0), "heat" to (now?.heat ?: 0),
            "plots" to (0 until n.coerceAtMost(400)).map { k ->
                val l = grown[first.plusDays(k.toLong())].orEmpty()
                mapOf("p" to l.flatMap { b -> List(b.completedSessions.coerceIn(1, 3)) { b.plant } }.take(8), "m" to l.sumOf { it.completedSessions } * 30)
            },
            "log" to if (halves.isEmpty()) emptyList<Any>() else worldLog(first, today, halves, sky),
            "lost" to if (halves.isEmpty()) 0 else sky.sumOf { d -> d.all.count { it == Weather.DEEP_FREEZE || it == Weather.DISEASE || it == Weather.SEVERE_HEAT } },
        )
    }

    // ------------------------------------------------------------------ the block that runs, and the one that ended

    /** How long a block really runs (the one-minute test is a half hour squeezed into a minute); 0 for a stopwatch. */
    private fun realMinutes(b: BlockRow): Int = if (b.plannedMinutes <= 0) 0 else (Rules.plannedMs(b.plannedMinutes, b.sessionMs) / 60_000L).toInt().coerceAtLeast(1)

    fun run(b: BlockRow, sessions: List<SessionRow>, id: String?, name: String, look: Pair<String, String>, active: com.riziuzi.bamboo.data.ActiveRow?, pause: FocusEngine.Pause?, now: Long, graceMs: Long, desk: Boolean, dot: Int?): Map<String, Any?> = mapOf(
        "id" to (id ?: "free"), "key" to b.clientEventId, "n" to name, "art" to look.first, "tone" to look.second, "min" to realMinutes(b),
        "el" to FocusEngine.focusedMs(b, active, pause, now), "at" to now, "graceEnd" to if (b.queueId == null && now < b.startedAtUtc + graceMs) b.startedAtUtc + graceMs else 0,
        "paused" to (pause?.takeIf { it.blockId == b.clientEventId }?.pausedAtUtc ?: 0), "plant" to b.plant, "sess" to b.completedSessions, "of" to if (b.plannedMinutes <= 0) 1 else b.targetSessions,
        "desk" to desk, "dot" to dot, "title" to (b.title ?: ""), "coins" to sessions.sumOf { it.coinsAwarded },
        // The half hour is over and nobody has answered yet.
        "ask" to (active != null && active.blockId == b.clientEventId && active.awaitingVoiceReply),
    )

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
        return mapOf(
            "id" to b.clientEventId, "plan" to (id ?: "free"), "n" to name, "min" to if (done && b.plannedMinutes > 0) realMinutes(b) else ran, "coins" to sessions.sumOf { it.coinsAwarded }, "done" to done,
            "touch" to touches, "end" to (b.endReason ?: ""), "grow" to if (done) 100 else Rules.growth(b.plannedMinutes, ran * 60_000L, b.sessionMs).roundToInt(), "fern" to (fernFor == b.clientEventId),
            "tone" to look.second, "art" to look.first,
        )
    }

    // ------------------------------------------------------------------ gathering it all

    private fun ui(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

    suspend fun input(ctx: Context, now: Long = System.currentTimeMillis(), since: LocalDate = LocalDate.now().minusMonths(2).withDayOfMonth(1).minusDays(8)): Analytics.Input {
        val dao = BambooDb.get(ctx).dao()
        val from = since.toString()
        return Analytics.Input(
            dao.blocksSince(from).first(), dao.sessionsSince(from).first(),
            Attendance.all(ctx).map { Analytics.Miss(it.fromMs, it.toMs, it.answer == "yes") }, dao.plan(), ZoneId.systemDefault(), now,
        )
    }

    /** What a run is called: its planned block's name, or the subject heard most in it, or its title. */
    private fun titleOf(b: BlockRow, byId: Map<String, PlanItem>, sessions: List<SessionRow>, slot: (String) -> String?): String =
        itemOf(b, slot)?.let { byId[it] }?.let(::name)
            ?: sessions.filter { it.blockId == b.clientEventId && !it.subjectTag.isNullOrBlank() }.groupingBy { it.subjectTag!! }.eachCount().maxByOrNull { it.value }?.key
            ?: b.title?.takeIf { it.isNotBlank() } ?: "Focus"

    /** An earlier day, week or month of Habit Analytics: [off] of them back. */
    suspend fun past(ctx: Context, view: String, off: Int): Map<String, Any?> = withContext(Dispatchers.Default) {
        val today = LocalDate.now()
        val ref = lastDay(view, off, today)
        val i = input(ctx, since = minOf(Analytics.mondayOf(ref).minusWeeks(1), ref.withDayOfMonth(1)).minusDays(8))
        val byId = i.plan.associateBy { it.id }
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
                listOf(n, b.completedSessions * (b.sessionMs / 60_000L).toInt(), PlantSpecies.of(b.plant).name, tone(n, tags).second, b.plant)
            },
            "wx" to w?.first, "k" to w?.second,
        )
    }

    suspend fun text(ctx: Context): String = withContext(Dispatchers.Default) { Json.of(read(ctx)) }

    suspend fun read(ctx: Context): Map<String, Any?> {
        val dao = BambooDb.get(ctx).dao()
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val prefs = ui(ctx)
        val inp = input(ctx, now)
        val items = inp.plan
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
        todays.forEach { b -> itemOf(b, slot)?.let { id -> if (runs[id]?.let(::didIt) != true) runs[id] = b } }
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
            val desk = DeskCheck.blockId(ctx) == b.clientEventId
            val dot = if (!desk) null else DeskCheck.log(ctx).lastOrNull()?.takeIf { it.timeMs >= b.startedAtUtc }?.let { if (it.result == "yes") 1 else 0 }
            run(b, inp.sessions.filter { it.blockId == b.clientEventId }, itemOf(b, slot)?.takeIf { it in byId }, n, if (itemOf(b, slot) in byId) lookOf(b, n) else tone(chosen, tags), active, pause, now, FocusTiming.graceMs(ctx), desk, dot)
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
                it.clientEventId != prefs.getString("dismissedResult", null) && (it.endedAtUtc ?: 0L) > now - 5 * 3_600_000L
        }
        val focusToday = todays.filter { it.blockType == BlockType.FOCUS.name && it.endReason != "BLOCK_RUNNING" }
        val free = focusToday.sumOf { b -> val e = b.endedAtUtc ?: now; (e - b.startedAtUtc - Touches.held(touches, b.startedAtUtc, e)).coerceAtLeast(0L) } / 60_000L
        val w = WorldEngine.ensure(ctx)
        val first = LocalDate.parse(w.firstDay)
        val sky = (climate ?: withTimeoutOrNull(2_500) { ClimateEngine.flow(ctx).first() }?.also { climate = it })?.days.orEmpty()
        val minutesToday = inp.sessionsOn(today).sumOf { inp.minutes(it) }
        val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val next = DayPlan.upcoming(ctx, items, now, zone)
        return buildMap {
            put("coins", coins); put("onboarded", Choices.flag(ctx, "onboarded")); put("storyseen", Choices.flag(ctx, "storyseen")); put("name", PlantSpecies.of(shelf.chosen).name)
            put("pro", Choices.flag(ctx, "pro")); put("woven", Backdrop.woven); put("weave", Choices.text(ctx, "weave", "tapestry")); put("night", AppLook.night)
            put("plan", plan(items, DayPlan.goneToday(ctx), runs, skipped, tags, ::minuteOf))
            put("gaps", gaps(Attendance.all(ctx), { id -> inp.blocks.firstOrNull { it.clientEventId == id }?.let(::titleOf) ?: "Focus" }, dayStart))
            put("tags", tags.map { t -> val (art, c) = paper(t.color); mapOf("n" to t.name, "c" to c, "art" to art) })
            put("tag", chosen); put("title", prefs.getString("title", "") ?: ""); put("min", prefs.getInt("minutes", 60)); put("voice", 1); put("desk", DeskCheck.wanted(ctx))
            put("snd", mapOf("on" to hs.soundOn, "key" to hs.sound.name, "list" to HomeSettings.Sound.entries.map { listOf(it.name, it.label) }))
            put("own", shelf.owned); put("plant", shelf.chosen); put("sort", shelf.sort.name); put("sorts", PlantShop.Sort.entries.map { listOf(it.name, it.label) })
            put("wake", wake); put("bed", night?.startMinute ?: 1380); put("push", WakePushups.now(ctx)); put("nap", prefs.getBoolean("nap", false)); put("napm", prefs.getInt("napMinutes", 30))
            put("run", run); put("result", if (run == null) result else null); put("sleep", if (run == null) slept?.let { slept(it, WakePushups.now(ctx), ::minuteOf) } else null)
            put("touch", mapOf("free" to free, "today" to focusToday.sumOf { b -> Touches.between(touches, b.startedAtUtc, b.endedAtUtc ?: now).size }))
            put("world", world(first, today, dao.blocksBetween(w.firstDay, today.toString()), sky, coins) + ("away" to away(sky, ClimateSeen.seenThrough(ctx), today) { d -> inp.sessionsOn(d).size }))
            put("an", analytics(inp, tags, ::titleOf, WakePushups.now(ctx))); put("age", ChronoUnit.DAYS.between(first, today).toInt())
            put("coach", Coaches.all(inp, touches, Touches.since(ctx), AppGuard.reached(ctx), sky))
            put("panel", mapOf(
                "today" to if (minutesToday > 0) Coaches.span(minutesToday) else "", "wait" to Attendance.open(ctx).size, "week" to Analytics.week(inp, today).total.let { if (it > 0) Coaches.span(it) else "" },
                "next" to (next?.let { n -> "${name(n.item)} ${DayPlan.label(n.item.startMinute).lowercase().replace(":00", "")}" } ?: ""),
                "days" to week.map { d -> inp.sessionsOn(d).isNotEmpty() },
            ))
            put("set", settings(ctx, hs, night?.startMinute, night?.let { DayPlan.endMinute(it) }))
        }
    }

    private fun settings(ctx: Context, hs: HomeSettings.State, bed: Int?, wake: Int?): Map<String, Any?> {
        val on = { k: String -> Choices.on(ctx, k) }
        return mapOf(
            "ring" to AlarmSounds.now(ctx).let { s -> if (s.everyMorning) "A new one each day" else AlarmSounds.bird(s.bird).name }, "push" to WakePushups.now(ctx), "photo" to MorningPhoto.on(ctx),
            "over" to android.provider.Settings.canDrawOverlays(ctx), "clear" to (AlarmGuard.batteryFree(ctx) && AlarmGuard.forceStoppedAt(ctx) == 0L),
            "snd" to if (hs.soundOn) hs.sound.label else "Off", "voicelang" to when (VoiceSettings.now(ctx).lang) { VoiceLang.ENGLISH -> "English"; VoiceLang.HINDI -> "Hindi"; VoiceLang.MIX -> "Hindi and English" },
            "aloud" to on("aloud"), "cam" to DeskCheck.wanted(ctx), "block" to on("block"), "blocksleep" to on("blocksleep"), "apps" to AppGuard.label(ctx), "usage" to AppGuard.allowed(ctx),
            "nplan" to on("nplan"), "nend" to on("nend"), "nworld" to on("nworld"), "nday" to on("nday"),
            "home" to hs.dayView.name, "sfx" to on("sfx"), "look" to AppLook.mode.name.lowercase(), "bg" to Backdrop.kind.name, "weave" to Choices.text(ctx, "weave", "tapestry"), "pan" to on("pan"), "perms" to gateMissing(ctx), "bed" to bed, "wake" to wake,
        )
    }
}
