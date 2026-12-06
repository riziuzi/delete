package com.riziuzi.utho.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.Notifications
import com.riziuzi.utho.data.Changes
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Summaries
import java.time.LocalDate

sealed interface Route {
    data object Setup : Route
    data class Home(val tab: Tab = Tab.TODAY) : Route
    data object Alarm : Route
    data object Study : Route
    data class Journal(val epochDay: Long) : Route
    data object Profile : Route
    data object Settings : Route
    data object Learned : Route
    data object PopupSetup : Route
    data object Look : Route
    data object Tracking : Route
    data object StudyPlan : Route
    data class NightReview(val epochDay: Long) : Route
    data class StartPlace(val subject: String?) : Route
    data class DeskAim(val subject: String, val reaim: Boolean = false) : Route
    data object DeskLog : Route
    data object Privacy : Route
    data object Intro : Route
    data object ExamGoal : Route
    data object CheckIns : Route
    data object BedtimeSettings : Route
    data object DataPrivacy : Route
    data object Testing : Route
    data object PhoneTest : Route
    data object VoiceTest : Route
    data object Questions : Route
}

enum class Tab { TODAY, JOURNAL, PROGRESS, YOU }

class Nav(start: Route) {
    val stack = mutableStateListOf(start)
    val current: Route get() = stack.last()
    fun go(r: Route) {
        stack.add(r)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    fun reset(r: Route) {
        stack.clear()
        stack.add(r)
    }
    fun setTab(t: Tab) {
        stack[stack.lastIndex] = Route.Home(t)
    }
}

/** Current change counter: read it in a screen to recompute when data changes. */
@Composable
fun rememberTick(): Int = Changes.tick.collectAsState().value

class MainActivity : ComponentActivity() {
    private val openRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifications.createChannels(this)
        AlarmScheduler.rescheduleAll(this)
        openRequest.value = intent?.getStringExtra(EXTRA_OPEN)
        setContent { AppRoot(openRequest) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequest.value = intent.getStringExtra(EXTRA_OPEN)
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_STUDY = "study"
        const val OPEN_JOURNAL = "journal"
        const val OPEN_SETTINGS = "settings"
        const val OPEN_REVIEW = "review"
        const val OPEN_QUESTIONS = "questions"
    }
}

@Composable
fun AppRoot(open: MutableState<String?>) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val lang = remember(tick) { prefs.lang }
    val theme = remember(tick) { prefs.theme }
    val accent = remember(tick) { prefs.accent }
    // A phone set up with an older build sees the new one-time setup once (pre-filled).
    val nav = remember { Nav(if (prefs.setupDone && prefs.setupVersion >= com.riziuzi.utho.data.SETUP_VERSION) Route.Home() else Route.Setup) }

    LaunchedEffect(open.value) {
        val req = open.value ?: return@LaunchedEffect
        if (prefs.setupDone && nav.current != Route.Setup) {
            when (req) {
                MainActivity.OPEN_STUDY -> if ((nav.current as? Route.Home)?.tab != Tab.TODAY) nav.reset(Route.Home())
                MainActivity.OPEN_JOURNAL -> nav.go(Route.Journal(LocalDate.now(Summaries.zone).toEpochDay()))
                MainActivity.OPEN_SETTINGS -> if (nav.current != Route.Testing) nav.go(Route.Testing)
                MainActivity.OPEN_QUESTIONS -> if (nav.current != Route.Questions) nav.go(Route.Questions)
                MainActivity.OPEN_REVIEW -> nav.go(Route.NightReview(LocalDate.now(Summaries.zone).toEpochDay()))
            }
        }
        open.value = null
    }

    UthoTheme(theme, lang, accent) {
        // Back closes the top screen; on another tab it first returns to Today.
        val onOtherTab = (nav.current as? Route.Home)?.let { it.tab != Tab.TODAY } == true
        BackHandler(enabled = nav.stack.size > 1 || onOtherTab) {
            if (nav.stack.size > 1) nav.back() else nav.setTab(Tab.TODAY)
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (val r = nav.current) {
                Route.Setup -> SetupScreen(onDone = { nav.reset(Route.Home()) })
                is Route.Home -> HomeScreen(nav, r.tab)
                Route.Alarm -> AlarmScreen(nav)
                Route.Study -> HomeScreen(nav, Tab.TODAY)
                is Route.Journal -> JournalScreen(nav, LocalDate.ofEpochDay(r.epochDay))
                Route.Profile -> ProfileScreen(nav)
                Route.Look -> LookScreen(nav)
                Route.Tracking -> PhonePlaceScreen(nav)
                Route.StudyPlan -> StudyPlanScreen(nav)
                is Route.NightReview -> NightReviewScreen(nav, LocalDate.ofEpochDay(r.epochDay))
                is Route.StartPlace -> if (remember(tick) { prefs.deskCheckOn }) StartPlaceScreen(nav, r.subject) else StartFaceDownScreen(nav, r.subject)
                is Route.DeskAim -> DeskAimScreen(nav, r.subject, r.reaim)
                Route.DeskLog -> DeskLogScreen(nav)
                Route.Privacy -> PrivacyScreen { nav.back() }
                Route.Settings, Route.Testing -> if (Release.dev) TestingScreen(nav) else ProfileScreen(nav)
                Route.Learned -> LearnedScreen(nav)
                Route.PopupSetup -> PhonePlaceScreen(nav)
                Route.Intro -> IntroScreen { nav.back() }
                Route.ExamGoal -> ExamGoalScreen(nav)
                Route.CheckIns -> CheckInsScreen(nav)
                Route.BedtimeSettings -> BedtimeSettingsScreen(nav)
                Route.DataPrivacy -> DataPrivacyScreen(nav)
                Route.PhoneTest -> PhoneTestScreen(nav)
                Route.VoiceTest -> VoiceTestScreen(nav)
                Route.Questions -> QuestionsScreen(nav)
            }
        }
    }
}

@Composable
fun HomeScreen(nav: Nav, tab: Tab) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val c = LocalUtho.current
    val resume = rememberResumeTick()
    val fixes = remember(resume) { setupIssueCount(ctx) }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        // Tab screens draw their own top part; the bar below is the board's bottom navigation.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                Tab.TODAY -> TodayScreen(nav)
                Tab.JOURNAL -> JournalScreen(nav, LocalDate.now(Summaries.zone), inTab = true)
                Tab.PROGRESS -> ProgressScreen(nav)
                Tab.YOU -> ProfileScreen(nav, inTab = true)
            }
        }
        UNavBar(tab, fixes) { nav.setTab(it) }
    }
}

/** The board's bottom navigation: four tabs, an accent pill behind the current one, a badge for phone setup. */
@Composable
fun UNavBar(tab: Tab, badge: Int, onTab: (Tab) -> Unit) {
    val c = LocalUtho.current
    Column(Modifier.fillMaxWidth().background(c.surf)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(
            Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val items = listOf(
                Triple(Tab.TODAY, UIcons.today, tr("Today", "Aaj")),
                Triple(Tab.JOURNAL, UIcons.journal, tr("Journal", "Journal")),
                Triple(Tab.PROGRESS, UIcons.progress, tr("Progress", "Progress")),
                Triple(Tab.YOU, UIcons.you, tr("You", "Aap")),
            )
            items.forEach { (t, icon, label) ->
                val on = t == tab
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(role = androidx.compose.ui.semantics.Role.Tab) { onTab(t) }
                        .testTag("tab-" + t.name.lowercase()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(60.dp, 30.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(15.dp))
                            .background(if (on) c.acont else androidx.compose.ui.graphics.Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = if (on) c.atext else c.muted, modifier = Modifier.size(24.dp))
                        if (t == Tab.YOU && badge > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = (-2).dp).height(18.dp).widthIn(min = 18.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)).background(c.secfill).padding(horizontal = 5.dp)
                                    .testTag("setupBadge"),
                                contentAlignment = Alignment.Center,
                            ) { Text("$badge", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White) }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(label, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) c.ink else c.muted)
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}
