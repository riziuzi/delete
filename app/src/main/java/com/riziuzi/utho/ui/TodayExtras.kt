package com.riziuzi.utho.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.riziuzi.utho.core.CheckInKind
import com.riziuzi.utho.core.Level
import com.riziuzi.utho.core.Question
import com.riziuzi.utho.core.Questions
import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate

/** The red of the "questions" label (the board's unanswered marker). */
val QuestionRed = Color(0xFFD93025)

// ---------------------------------------------------------------- Get started (first days)

private data class Starter(val title: String, val sub: String, val done: Boolean, val enabled: Boolean = true, val tag: String, val go: () -> Unit)

/** "Get started": the first things to try, each ticked by itself once done. Gone when all are done or hidden. */
@Composable
fun GetStartedCard(nav: Nav) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    if (remember(tick) { prefs.getStartedHidden }) return
    val store = remember { Store.get(ctx) }
    val tried = remember(tick) { store.freeNotes.any { it.text.isNotBlank() } || store.sessions.any { s -> s.checkIns.any { it.kind == CheckInKind.SPOKEN && it.text.isNotBlank() } } }
    val studied = remember(tick) { store.sessions.any { !it.active && (it.endMs ?: 0) - it.startMs >= 2 * 60_000L } }
    val anyStudy = remember(tick) { store.sessions.isNotEmpty() }
    val workout = remember(tick) { store.workouts.any { it.done > 0 } }
    val alarmOn = remember(tick) { prefs.alarmEnabled }
    val stand = remember(tick) { prefs.deskCheckOn }
    val night = remember(tick) { prefs.nightCheckSeen }
    val items = buildList {
        add(Starter(tr("Set up Utho", "Utho set karein"), tr("Exam, your day, permissions", "Exam, aapka din, permissions"), true, tag = "gs-setup") {})
        add(Starter(tr("Try a check-in", "Ek check-in try karein"), tr("Say what you studied", "Boliye kya padha"), tried, tag = "gs-checkin") {
            runCatching { ctx.startActivity(CheckInActivity.noteIntent(ctx)) }
        })
        add(
            Starter(
                if (stand) tr("Study once with the phone on a stand", "Ek baar phone stand par rakhkar padhein") else tr("Study once with the phone face down", "Ek baar phone ulta rakhkar padhein"),
                tr("About 2 minutes to see it work", "Kaam dekhne ke liye lagbhag 2 minute"), studied, tag = "gs-study",
            ) { nav.go(Route.StartPlace(null)) },
        )
        if (alarmOn) add(Starter(tr("Try the alarm once", "Alarm ek baar try karein"), tr("Do 5 push-ups now so the camera is ready", "Abhi 5 push-up karein, camera ready ho jaayega"), workout, tag = "gs-alarm") {
            runCatching { ctx.startActivity(WorkoutActivity.workoutIntent(ctx, prefs.exercise, if (prefs.exercise.isHold) 15 else 5, Level.EASY, record = true)) }
        })
        add(Starter(tr("Check your day tonight", "Raat ko apna din check karein"), if (anyStudy) tr("1 minute", "1 minute") else tr("Unlocks after you study", "Padhai ke baad khulega"), night, enabled = anyStudy, tag = "gs-night") {
            nav.go(Route.NightReview(LocalDate.now(Summaries.zone).toEpochDay()))
        })
    }
    val doneCount = items.count { it.done }
    if (doneCount == items.size) return
    Column(Modifier.fillMaxWidth().testTag("getStarted"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Get started", "Shuru karein"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
            Text(tr("$doneCount of ${items.size} done", "${items.size} mein se $doneCount"), fontSize = 13.sp, color = c.muted)
            SmallTextButton(tr("Hide", "Chhupayein")) { prefs.getStartedHidden = true }
        }
        Box(Modifier.fillMaxWidth()) { Bar(doneCount / items.size.toFloat(), height = 6.dp) }
        UGroup {
            items.forEachIndexed { i, it ->
                URow(
                    it.title, sub = it.sub, first = i == 0, minHeight = 60.dp,
                    onClick = if (it.done || !it.enabled) null else it.go,
                    modifier = Modifier.testTag(it.tag),
                    lead = {
                        if (it.done) UDone() else Box(Modifier.size(28.dp).clip(CircleShape).border(2.dp, if (it.enabled) c.atext else c.out, CircleShape))
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- a switch turned off in Android

/** Shown only when something that was on after setup was turned off in Android settings since. */
@Composable
fun TurnedOffCard() {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val resume = rememberResumeTick()
    val tick = rememberTick()
    val off = remember(resume, tick) { Needs.turnedOff(ctx) }
    var open by remember { mutableStateOf(false) }
    if (off.isEmpty()) return
    val names = off.map { needTitle(it) }.joinToString(", ")
    CardBox(Modifier.testTag("turnedOff"), color = c.seccont) {
        Text(tr("Turned off in Android", "Android mein band hua"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.sectext)
        Text(names, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.ink)
        Muted(tr("Utho can't do its job without it.", "Iske bina Utho apna kaam nahi kar sakta."))
        UOutlineChip(tr("Turn on", "On karein"), { open = true }, Modifier.testTag("turnedOffFix"))
    }
    if (open) AllowDialog(off) { open = false }
}

/** A sheet with only [needs], for a feature turned on after setup (or a switch turned off since). */
@Composable
fun AllowDialog(needs: List<Need>, onClose: () -> Unit) {
    val c = LocalUtho.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(24.dp)).background(c.bg).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(tr("Allow on this phone", "Is phone par allow karein"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.ink)
            AllowPanel(needs, tr("Done", "Ho gaya"), onClose, buttonTag = "allowSome")
        }
    }
}

/** For a switch the student turns on: asks for what it needs right then, if anything is missing. */
@Composable
fun rememberAsk(): (List<Need>) -> Unit {
    val ctx = LocalContext.current
    var asking by remember { mutableStateOf<List<Need>?>(null) }
    asking?.let { AllowDialog(it) { asking = null } }
    return { needs ->
        val missing = needs.filter { Needs.applies(ctx, it) && Needs.isOk(ctx, it) == false }
        if (missing.isNotEmpty()) asking = missing
    }
}

// ---------------------------------------------------------------- questions

/** The red "2 questions" label on Today. */
@Composable
fun QuestionsLabel(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { Questions.refresh(ctx) } } }
    val n = remember(tick) { Questions.open(ctx).size }
    if (n == 0) return
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(QuestionRed).clickable { nav.go(Route.Questions) }
            .padding(horizontal = 12.dp).testTag("questionsLabel"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(if (n == 1) tr("1 question", "1 sawaal") else tr("$n questions", "$n sawaal"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Icon(UIcons.chev, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun questionText(q: Question): Pair<String, String> {
    val ctx = LocalContext.current
    val lang = LocalLang.current
    val p = remember { Prefs(ctx) }
    return when (q.type) {
        "subject" -> tr("Add ${q.arg} to your subjects?", "${q.arg} ko subjects mein jodein?") to
            tr("You mentioned it in check-ins this week.", "Aapne is hafte check-in mein iska naam liya.")
        "app" -> tr("Count ${q.label} as study from now on?", "Ab se ${q.label} ko padhai mein ginein?") to
            tr("You said it was for study.", "Aapne kaha yeh padhai ke liye tha.")
        "remind" -> {
            val m = q.arg.toIntOrNull() ?: 0
            val u = q.label.toIntOrNull() ?: 0
            tr("Remind you at ${clockOfMin(ctx, m)} if you haven't started?", "Shuru na kiya ho to ${clockOfMin(ctx, m)} par yaad dilayein?") to
                tr("You usually start around ${clockOfMin(ctx, u)}. Now it's ${clockOfMin(ctx, p.studyReminderMin)}.", "Aap aksar ${clockOfMin(ctx, u)} ke aas-paas shuru karte hain. Abhi ${clockOfMin(ctx, p.studyReminderMin)} hai.")
        }
        "every" -> tr(
            "Check-ins every ${com.riziuzi.utho.core.JournalWriter.span(q.arg.toIntOrNull() ?: 0, lang)} instead of ${com.riziuzi.utho.core.JournalWriter.span(p.checkInSec, lang)}?",
            "Check-in ${com.riziuzi.utho.core.JournalWriter.span(p.checkInSec, lang)} ki jagah har ${com.riziuzi.utho.core.JournalWriter.span(q.arg.toIntOrNull() ?: 0, lang)}?",
        ) to tr("You answer almost every check-in.", "Aap lagbhag har check-in ka jawaab dete hain.")
        else -> q.arg to ""
    }
}

@Composable
fun QuestionsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val tick = rememberTick()
    val open = remember(tick) { Questions.open(ctx) }
    ScreenScaffold(title = tr("Questions", "Sawaal"), onBack = { nav.back() }, sub = tr("Yes or No. No means never again.", "Haan ya Nahi. Nahi matlab phir kabhi nahi.")) {
        if (open.isEmpty()) {
            CardBox { Muted(tr("No questions right now.", "Abhi koi sawaal nahi.")) }
        }
        open.forEach { q ->
            val (title, sub) = questionText(q)
            CardBox(Modifier.testTag("question-${q.id}")) {
                Text(title, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, color = c.ink)
                if (sub.isNotBlank()) Muted(sub)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondButton(tr("No", "Nahi"), { Questions.answer(ctx, q, false) }, Modifier.weight(1f).testTag("qNo-${q.id}"), pill = true, height = 48.dp)
                    BigButton(tr("Yes", "Haan"), { Questions.answer(ctx, q, true) }, Modifier.weight(1f).testTag("qYes-${q.id}"), pill = true, height = 48.dp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- tips

/** Short tips, at most one a day, never while studying; closed twice means never again. */
enum class Tip { PLACE, AUTOSTART, JOURNAL, PROGRESS }

object Tips {
    private fun state(ctx: Context): JSONObject = runCatching { JSONObject(Prefs(ctx).tipsJson) }.getOrDefault(JSONObject())
    private fun save(ctx: Context, o: JSONObject) { Prefs(ctx).tipsJson = o.toString() }
    private fun today() = LocalDate.now(Summaries.zone).toEpochDay()

    private fun closed(o: JSONObject, t: Tip) = o.optJSONObject("closed")?.optInt(t.name, 0) ?: 0
    private fun done(o: JSONObject, t: Tip) = o.optJSONArray("done")?.let { a -> (0 until a.length()).any { a.getString(it) == t.name } } ?: false

    /** The tip to show on this screen now, if any. */
    fun pick(ctx: Context, candidates: List<Tip>): Tip? {
        val p = Prefs(ctx)
        if (!p.setupDone || Store.get(ctx).activeSession() != null) return null
        val o = state(ctx)
        val day = o.optLong("day", -1L)
        val shownToday = o.optString("tip", "")
        return candidates.firstOrNull { t ->
            when {
                done(o, t) || closed(o, t) >= 2 -> false
                // One tip a day: the one shown today stays until it's closed.
                day == today() -> shownToday == t.name
                else -> eligible(ctx, t, o)
            }
        }
    }

    fun shown(ctx: Context, t: Tip) {
        val o = state(ctx)
        if (o.optLong("day", -1L) == today() && o.optString("tip") == t.name) return
        o.put("day", today()).put("tip", t.name)
        if (t == Tip.PLACE) {
            val p = Prefs(ctx)
            p.placeOffers = p.placeOffers + 1
            p.placeOfferDay = today()
        }
        save(ctx, o)
    }

    fun close(ctx: Context, t: Tip) {
        val o = state(ctx)
        val cl = o.optJSONObject("closed") ?: JSONObject()
        cl.put(t.name, cl.optInt(t.name, 0) + 1)
        o.put("closed", cl).put("tip", "")
        save(ctx, o)
    }

    fun done(ctx: Context, t: Tip) {
        val o = state(ctx)
        val a = o.optJSONArray("done") ?: org.json.JSONArray()
        a.put(t.name)
        o.put("done", a).put("tip", "")
        save(ctx, o)
    }

    fun reset(ctx: Context) {
        Prefs(ctx).tipsJson = "{}"
        Prefs(ctx).placeOffers = 0
        Prefs(ctx).placeOfferDay = -1L
    }

    /** Study days in the last 30 days in the current phone place. */
    fun daysInPlace(ctx: Context): Int {
        val stand = Prefs(ctx).deskCheckOn
        val since = System.currentTimeMillis() - 30L * 24 * 3600_000L
        return Store.get(ctx).sessions.filter { it.startMs > since && (it.source == "stand") == stand }
            .map { Summaries.dateOf(it.startMs) }.toSet().size
    }

    private fun eligible(ctx: Context, t: Tip, o: JSONObject): Boolean {
        val p = Prefs(ctx)
        val store = Store.get(ctx)
        return when (t) {
            // The other phone place: after ~5 study days in one, once; once more 2 weeks later; then never.
            Tip.PLACE -> p.placeOffers < 2 && (p.placeOffers == 0 || today() - p.placeOfferDay >= 14) && daysInPlace(ctx) >= 5
            Tip.AUTOSTART -> !p.planAutoStart &&
                store.sessions.count { it.source == "manual" && it.startMs > System.currentTimeMillis() - 7L * 24 * 3600_000L } >= 3
            Tip.JOURNAL -> store.sessions.any { !it.active && (it.endMs ?: 0) - it.startMs >= 5 * 60_000L }
            Tip.PROGRESS -> Summaries.activeDays(ctx).size >= 2
        }
    }
}

/** A tip card: title, a line, and its buttons; the × closes it (twice = never again). */
@Composable
private fun TipCard(tag: String, title: String, text: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    val c = LocalUtho.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surf).border(1.dp, c.afill, RoundedCornerShape(20.dp)).padding(16.dp).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, color = c.ink)
                Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = c.body)
            }
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClose).testTag("$tag-close"), contentAlignment = Alignment.Center) {
                Icon(UIcons.close, contentDescription = tr("Close", "Band"), tint = c.muted, modifier = Modifier.size(18.dp))
            }
        }
        content()
    }
}

/** Today's one tip (the other phone place, starting by itself, or where the journal is). */
@Composable
fun TodayTip(nav: Nav, ask: (List<Need>) -> Unit) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val tip = remember(tick) { Tips.pick(ctx, listOf(Tip.PLACE, Tip.AUTOSTART, Tip.JOURNAL)) } ?: return
    LaunchedEffect(tip) { Tips.shown(ctx, tip) }
    val prefs = remember { Prefs(ctx) }
    when (tip) {
        Tip.PLACE -> {
            val stand = prefs.deskCheckOn
            TipCard(
                "tip-place",
                if (stand) tr("Try face down?", "Ulta rakhkar try karein?") else tr("Try the phone on a stand?", "Phone stand par rakhkar try karein?"),
                if (stand) tr(
                    "Face down, Utho counts your time with check-ins only, no camera. Good on days without a stand, and it saves battery.",
                    "Ulta rakhne par Utho sirf check-in se time ginta hai, camera nahi. Bina stand wale din ke liye accha, battery bhi bachti hai.",
                ) else tr(
                    "Facing you on a stand, Utho also checks a few times an hour that you're at the desk (each photo is deleted at once). Leave the desk and the timer stops by itself, so your hours stay true.",
                    "Stand par aapki taraf, Utho ghante mein kuch baar dekhta hai aap desk par hain (har photo turant delete). Desk chhodte hi timer apne aap rukta hai, ghante sach rehte hain.",
                ),
                { Tips.close(ctx, tip) },
            ) {
                // The same drawing as the intro, showing only the other place.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.height(300.dp).aspectRatio(358f / 520f).clip(RoundedCornerShape(16.dp))) {
                        IntroWeb(if (stand) "from=12.4&to=21.5" else "from=21.5&to=35", Modifier.fillMaxSize())
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondButton(tr("Not now", "Abhi nahi"), { Tips.close(ctx, tip) }, Modifier.weight(1f), pill = true, height = 48.dp)
                    BigButton(tr("Use it next time", "Agli baar yahi"), {
                        prefs.deskCheckOn = !stand
                        if (!stand) prefs.deskConsent = true
                        Tips.done(ctx, tip)
                        ask(listOf(Need.RUNTIME))
                    }, Modifier.weight(1f).testTag("tip-place-yes"), pill = true, height = 48.dp)
                }
            }
        }
        Tip.AUTOSTART -> TipCard(
            "tip-autostart",
            tr("Let Utho start the timer by itself?", "Timer Utho ko apne aap shuru karne dein?"),
            tr("You started by hand 3 times this week. In your study times, Utho can start when the phone lies still.", "Is hafte aapne 3 baar haath se shuru kiya. Padhai ke time mein phone shaant rakhte hi Utho shuru kar sakta hai."),
            { Tips.close(ctx, tip) },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondButton(tr("Not now", "Abhi nahi"), { Tips.close(ctx, tip) }, Modifier.weight(1f), pill = true, height = 48.dp)
                BigButton(tr("Turn it on", "On karein"), {
                    Tips.done(ctx, tip)
                    if (Plan.blocks(ctx).isEmpty()) nav.go(Route.StudyPlan) else {
                        prefs.planAutoStart = true
                        com.riziuzi.utho.alarm.AlarmScheduler.schedulePlan(ctx)
                    }
                }, Modifier.weight(1f), pill = true, height = 48.dp)
            }
        }
        Tip.JOURNAL -> TipCard(
            "tip-journal",
            tr("Your study is written here", "Aapki padhai yahan likhi hai"),
            tr("Every check-in becomes a line in Journal.", "Har check-in Journal mein ek line banta hai."),
            { Tips.close(ctx, tip) },
        ) {
            UOutlineChip(tr("Open Journal", "Journal kholein"), {
                Tips.done(ctx, tip)
                nav.setTab(Tab.JOURNAL)
            })
        }
        Tip.PROGRESS -> {}
    }
}

/** The Progress tab's tip on day 2: what the calendar squares mean. */
@Composable
fun ProgressTip() {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val tip = remember(tick) { Tips.pick(ctx, listOf(Tip.PROGRESS)) } ?: return
    LaunchedEffect(tip) { Tips.shown(ctx, tip) }
    TipCard(
        "tip-progress",
        tr("Day 1 is on your calendar", "Pehla din calendar par hai"),
        tr("Each day you study fills a square. The darker, the more hours. Miss a day and it stays grey.", "Jis din padhte hain, ek square bharta hai. Jitna gehra, utne zyada ghante. Chhoota din grey rehta hai."),
        { Tips.close(ctx, tip) },
    ) {
        UOutlineChip(tr("Got it", "Samajh gaya"), { Tips.done(ctx, tip) })
    }
}

/** Scrollable page wrapper used by the small screens here. */
@Composable
fun PlainPage(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) { content() }
}
