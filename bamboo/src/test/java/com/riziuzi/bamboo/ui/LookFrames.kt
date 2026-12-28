package com.riziuzi.bamboo.ui

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.ui.home.GiveUpDialog
import com.riziuzi.bamboo.ui.home.HomeStage
import com.riziuzi.bamboo.ui.home.PlantPicker
import com.riziuzi.bamboo.ui.home.ResultView
import com.riziuzi.bamboo.ui.home.SettingsScreen
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a check of looks: films every screen twice, in the day look and the night look ([AppLook]), to PNGs for the
 * round-9 day and night pages. Screens come from the real composables: the home's own pieces, the stateful screens,
 * and each screen's own preview (called by name, as the preview tool does). Runs only when PLANT_FRAMES names a folder.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class LookFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var n by mutableIntStateOf(0)
    private var screen by mutableIntStateOf(0)

    private fun shot(file: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Calls a screen's preview (or any private composable) by name. */
    @Composable
    private fun Named(file: String, fn: String, vararg args: Any?) {
        val m = remember(file, fn) {
            Class.forName(if (file.startsWith("/")) "com.riziuzi.bamboo.${file.drop(1)}" else "com.riziuzi.bamboo.ui.$file").declaredMethods.first { it.name == fn }.apply { isAccessible = true }
        }
        m.invoke(null, *args, currentComposer, 0)
    }

    private fun todayAtMs(minute: Float): Long = com.riziuzi.bamboo.ui.lanterns.todayAt(0) + (minute * 60_000).toLong()

    /** The home with the lantern arc's moves on, in one of its moments (round 10). */
    @Composable
    private fun Arc(
        minute: Float, set: com.riziuzi.bamboo.ui.home.ArcTouch.() -> Unit = {}, skipped: Set<String> = emptySet(),
        missed: List<Pair<Float, Float>> = emptyList(), notDone: Set<String> = emptySet(),
        touch: com.riziuzi.bamboo.ui.home.ArcTouch = remember { com.riziuzi.bamboo.ui.home.ArcTouch().apply(set) },
    ) {
        val actions = remember {
            com.riziuzi.bamboo.ui.home.ArcActions(
                info = { id ->
                    LanternDay.sample.firstOrNull { it.id == id }?.let { b ->
                        val n = LanternDay.sessions(b)
                        com.riziuzi.bamboo.ui.home.ArcInfo(b.name, "${LanternDay.label(b.start)} – ${LanternDay.label(b.end)}", if (b.end < minute) n else 1, n, "${(b.end - b.start) / 60}h ${(b.end - b.start) % 60}m · $n of $n check-ins")
                    }
                },
                onMove = { _, _ -> null }, onPull = {}, onSkip = {}, onUndo = {}, onAdd = {}, onRed = { _, _ -> },
            )
        }
        HomeStage(
            minute, LanternDay.sample, false, 0f, 0f, PlantSpecies.of(0), 100f, onPlantTap = {},
            missed = missed, actions = actions, skipped = skipped, touch = touch, notDone = notDone,
        )
    }

    /** Round 12: the whole home (top bar and the controls under the bubble) with the arc's moves on. */
    @Composable
    private fun ArcHome(minute: Float, set: com.riziuzi.bamboo.ui.home.ArcTouch.() -> Unit = {}) {
        val touch = remember { com.riziuzi.bamboo.ui.home.ArcTouch().apply(set) }
        var minutes by remember { mutableIntStateOf(25) }
        var h by remember { mutableIntStateOf(0) }
        Box(Modifier.fillMaxSize().onSizeChanged { h = it.height }) {
            Arc(minute, touch = touch)
            IdleTopBar(
                "Maths", Color(0xFF5B8FB9), {}, "", {}, 1240, showTag = true,
                menu = { MenuButton(tint = Color.White) }, badge = {}, modifier = Modifier.align(Alignment.TopCenter),
            )
            IdleBottom(
                BlockType.FOCUS.name, {}, SleepPlan(false, 390, 30), todayAtMs(minute), minutes, { minutes = it }, {}, {}, {}, {},
                Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = touch.zoom * 0.44f * h }
                    .navigationBarsPadding().padding(bottom = 14.dp),
            )
        }
    }

    @Composable
    private fun Home(minute: Float = 680f, ring: Boolean = false, mode: String = BlockType.FOCUS.name, sleep: Float = 0f) {
        var minutes by remember { mutableIntStateOf(25) }
        Box(Modifier.fillMaxSize()) {
            HomeStage(
                minute, LanternDay.sample, ring, 0f, sleep, PlantSpecies.of(0), 100f, onPlantTap = {},
                missed = listOf(510f to 540f),
            )
            IdleTopBar(
                "Maths", Color(0xFF5B8FB9), {}, "", {}, 1240, showTag = mode == BlockType.FOCUS.name,
                menu = { MenuButton(tint = Color.White) }, badge = {}, modifier = Modifier.align(Alignment.TopCenter),
            )
            IdleBottom(
                mode, {}, SleepPlan(false, 390, 30), todayAtMs(minute), minutes, { minutes = it }, {}, {}, {}, {},
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
            )
        }
    }

    @Composable
    private fun Focus(paused: Boolean = false, dialog: Boolean = false) {
        val polity = LanternDay.sample[1]
        Box(Modifier.fillMaxSize()) {
            HomeStage(700f, LanternDay.sample, false, 1f, 0f, PlantSpecies.of(0), 38f, focus = polity, focusLit = 2f, onPlantTap = {})
            FocusHud(
                1f, "Polity", Color(0xFF5B8FB9), "Fundamental rights", sessions = 5, sessionsDone = 1, stopwatch = false,
                time = if (paused) "1:12:40" else "1:47:10", voiceDue = 0.4f, cam = com.riziuzi.bamboo.ui.home.CamMark.SEEN,
                pausedLeft = if (paused) "09:12" else null, listening = false, onListen = {}, graceLeft = 0, paused = paused, soundOn = false,
                onCancel = {}, onStop = {}, onPause = {}, onResume = {}, onSound = {}, onSoundChange = {},
            )
            GiveUpDialog(dialog, "Give up this session?", "There will be 1 withered plant in your grove.", "No", "Give up", {}, {})
        }
    }

    private val slots = listOf(
        SlotChoice("a", "Maths", "9:00 – 10:30 am", "Jade Bamboo", Color(0xFF5B8FB9)),
        SlotChoice("b", "Polity", "11:00 am – 1:30 pm", "Fiddlehead Fern", Color(0xFFC9A227)),
        SlotChoice("c", "History", "4:00 – 5:00 pm", "Jade Bamboo", Color(0xFFB0607A)),
    )

    /** Every screen, by file name. */
    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "home" to { Home() },
        "home-ring" to { Home(ring = true) },
        "home-sleep" to { Home(mode = BlockType.SLEEP_WAKE.name, sleep = 1f) },
        "plants" to {
            Box(Modifier.fillMaxSize()) {
                Home()
                PlantPicker(true, PlantShop.Shelf(mapOf(0 to 2L, 3 to 1L), emptyMap(), 0, PlantShop.Sort.UNLOCKED), 140, {}, {}, {}, {})
            }
        },
        "plan-sheet" to {
            Box(Modifier.fillMaxSize()) {
                Home()
                TagsSheet(true, "Maths", {}, {}, slots = slots, pickedSlot = "b", onPickSlot = {})
            }
        },
        "focus" to { Focus() },
        "focus-paused" to { Focus(paused = true) },
        "give-up" to { Focus(dialog = true) },
        "result" to {
            Box(Modifier.fillMaxSize()) {
                HomeStage(760f, LanternDay.sample, false, 1f, 0f, PlantSpecies.of(0), 100f, onPlantTap = {})
                ResultView(true, PlantSpecies.of(0).name, "1 h 30 min", 30, "New plant · Fiddlehead Fern", {})
            }
        },
        "check-in" to { Named("CheckInActivityKt", "CheckInScreen", true, null, 0, {}) },
        "check-today" to { Named("CheckTodayScreenKt", "CheckTodayContentPreview") },
        // Round 15: Today (Check today and Night check as one), the story buttons, the month's weeks, the gate's photo.
        "today" to { Named("TodayScreenKt", "TodayContentPreview") },
        "today-settled" to { Named("TodayScreenKt", "TodaySettledPreview") },
        "today-empty" to { Named("TodayScreenKt", "TodayEmptyPreview") },
        "stories-reel" to { com.riziuzi.bamboo.ui.analytics.StoriesReelFrame() },
        "stories-reel-day" to { com.riziuzi.bamboo.ui.analytics.StoriesReelFrame(story = 1) },
        "stories-reel-new" to { com.riziuzi.bamboo.ui.analytics.StoriesReelFrame(newUser = true) },
        "stories-reel-new-week" to { com.riziuzi.bamboo.ui.analytics.StoriesReelFrame(newUser = true, story = 1) },
        "stories-reel-close" to { com.riziuzi.bamboo.ui.analytics.StoriesReelFrame(newUser = true, story = 2, nowAt = java.time.LocalDateTime.of(2026, 12, 29, 20, 30)) },
        "story-day-0" to { com.riziuzi.bamboo.ui.analytics.StoryFrame(com.riziuzi.bamboo.core.Stories.Cadence.DAY, 0) },
        *(0..6).map { k -> "story-week-$k" to @androidx.compose.runtime.Composable { com.riziuzi.bamboo.ui.analytics.StoryFrame(com.riziuzi.bamboo.core.Stories.Cadence.WEEK, k) } }.toTypedArray(),
        *(0..8).map { k -> "story-month-$k" to @androidx.compose.runtime.Composable { com.riziuzi.bamboo.ui.analytics.StoryFrame(com.riziuzi.bamboo.core.Stories.Cadence.MONTH, k) } }.toTypedArray(),
        *(0..6).map { k -> "story-year-$k" to @androidx.compose.runtime.Composable { com.riziuzi.bamboo.ui.analytics.StoryFrame(com.riziuzi.bamboo.core.Stories.Cadence.YEAR, k) } }.toTypedArray(),
        "week-line" to { Named("analytics.AnalyticsScreenKt", "WeekLinePreview") },
        "gate-snap" to { Named("PushupGateActivityKt", "MorningSnapPreview") },
        "drum" to { Named("home.SettingsScreenKt", "NumberDrumHeldPreview") },
        "check-today-thread" to { Named("CheckTodayScreenKt", "CheckTodayThreadPreview") },
        "check-today-empty" to { Named("CheckTodayScreenKt", "CheckTodayEmptyPreview") },
        "night-check" to { Named("NightCheckScreenKt", "NightCheckContentPreview") },
        "night-check-empty" to { Named("NightCheckScreenKt", "NightCheckEmptyPreview") },
        "month-photos-empty" to { Named("analytics.AnalyticsScreenKt", "AnalyticsMonthPhotosEmptyPreview") },
        "night-check-open" to { Named("NightCheckScreenKt", "NightCheckOpenPreview") },
        "night-check-done" to { Named("NightCheckScreenKt", "NightCheckDonePreview") },
        "schedule" to { ScheduleScreen() },
        // Round 15: the empty Schedule is look 1, the windows into the day (filmed from the real screen, plan cleared).
        "schedule-empty" to { ScheduleScreen() },
        "schedule-default" to { ScheduleScreen() },
        "settings" to { SettingsScreen() },
        "settings-day" to { Named("home.SettingsScreenKt", "SettingsDayOpenPreview") },
        "settings-morning" to { Named("home.SettingsScreenKt", "SettingsMorningOpenPreview") },
        "alarm-alive" to { Named("home.SettingsScreenKt", "AlarmAliveRowPreview") },
        "analytics-sample" to { com.riziuzi.bamboo.ui.analytics.AnalyticsSample.on = true; com.riziuzi.bamboo.ui.analytics.AnalyticsScreen() },
        "analytics-mine" to { com.riziuzi.bamboo.ui.analytics.AnalyticsSample.on = false; com.riziuzi.bamboo.ui.analytics.AnalyticsScreen() },
        "test-screen" to { TestScreen() },
        // Round 14: the sky through the day, midnight to midnight (top half the sky's top, bottom half its foot).
        "sky-strip" to {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val n = 288
                val w = size.width / n
                for (i in 0 until n) {
                    val (top, bottom) = com.riziuzi.bamboo.ui.lanterns.skyAt(i * 5f)
                    drawRect(top, androidx.compose.ui.geometry.Offset(i * w, 0f), androidx.compose.ui.geometry.Size(w + 1f, size.height / 2f))
                    drawRect(bottom, androidx.compose.ui.geometry.Offset(i * w, size.height / 2f), androidx.compose.ui.geometry.Size(w + 1f, size.height / 2f))
                }
            }
        },
        "settings-search" to { Named("home.SettingsScreenKt", "SettingsSearchPreview") },
        "alarm-sounds" to { Named("home.AlarmSoundPickerKt", "AlarmSoundsCardPreview") },
        "voice" to { Named("home.VoiceScreenKt", "VoiceContentPreview") },
        "side-panel" to { Named("SidePanelKt", "SidePanelPreview") },
        "month-photos" to { Named("analytics.AnalyticsScreenKt", "AnalyticsMonthPhotosPreview") },
        "month-sheet" to { Named("analytics.AnalyticsScreenKt", "AnalyticsMonthSheetPreview") },
        "photo-viewer" to { Named("DayPhotosKt", "PhotoViewerPreview") },
        "analytics" to { com.riziuzi.bamboo.ui.analytics.AnalyticsScreen() },
        "analytics-day" to { Named("analytics.AnalyticsScreenKt", "AnalyticsDayPreview") },
        "analytics-week" to { Named("analytics.AnalyticsScreenKt", "AnalyticsWeekPreview") },
        "analytics-month" to { Named("analytics.AnalyticsScreenKt", "AnalyticsMonthPreview") },
        "analytics-day2" to { Named("analytics.AnalyticsScreenKt", "AnalyticsDayLowerPreview") },
        "analytics-week2" to { Named("analytics.AnalyticsScreenKt", "AnalyticsWeekLowerPreview") },
        "analytics-month2" to { Named("analytics.AnalyticsScreenKt", "AnalyticsMonthLowerPreview") },
        "analytics-empty" to { Named("analytics.AnalyticsScreenKt", "AnalyticsEmptyPreview") },
        "analytics-story" to { Named("analytics.AnalyticsScreenKt", "AnalyticsStoryPreview") },
        "analytics-suggest" to { Named("analytics.AnalyticsScreenKt", "AnalyticsStorySuggestPreview") },
        "analytics-story-best" to { Named("analytics.AnalyticsScreenKt", "AnalyticsStoryBestPreview") },
        "analytics-story-words" to { Named("analytics.AnalyticsScreenKt", "AnalyticsStoryWordsPreview") },
        "mountain" to { MountainScreen() },
        "world" to { WorldScreen() },
        "skies" to { Named("checkin.SkiesScreenKt", "SkiesContentPreview") },
        "arc-depths" to { Arc(1150f) },
        "arc-tap" to { Arc(680f, { info = "s-revision"; infoAt = -1f }) },
        "arc-held" to { Arc(680f, { held = "s-revision"; heldMinute = 975f }) },
        "arc-pull" to { Arc(680f, { pulled = "s-revision"; pullAt = androidx.compose.ui.geometry.Offset(90f, 250f); ready = true; readyAt = -1f }) },
        "arc-pull-early" to { Arc(680f, { pulled = "s-revision"; pullAt = androidx.compose.ui.geometry.Offset(-60f, 120f) }) },
        "arc-skipped" to { Arc(680f, skipped = setOf("s-maths-pm")) },
        "arc-forward" to { Arc(1150f, { forward = "s-polity"; forwardAt = -1.5f }) },
        "arc-red" to { Arc(680f, { red = 500f to 530f }, missed = listOf(500f to 530f)) },
        "arc-scrub" to { Arc(680f, { scrub = 960f }) },
        "arc-zoom" to { Arc(680f, { zoom = 1f }) },
        // The sun dragged into the evening: the sky and (by the clock) the app's look go with it.
        "arc-dusk" to { if (!AppLook.night) AppLook.k = AppLook.lookAt(1185f); Arc(680f, { scrub = 1185f }) },
        "arc-dragged-night" to { if (!AppLook.night) AppLook.k = AppLook.lookAt(1290f); Arc(680f, { scrub = 1290f }) },
        "arc-launched" to { Arc(680f, { launched = "s-revision"; launchOff = androidx.compose.ui.geometry.Offset(90f, 260f); launchAt = 0f }) },
        "arc-fling" to { Arc(680f, { flownAt["s-maths-pm"] = -0.18f; flownFrom["s-maths-pm"] = 70f }, skipped = setOf("s-maths-pm")) },
        "arc-skipped-past" to { Arc(680f, skipped = setOf("s-polity")) },
        // Round 12: a block not done (Polity, 10 – 12:30) stays on its string, grey, after its time.
        "arc-not-done" to { Arc(800f, notDone = setOf("s-polity")) },
        "arc-done" to { Arc(800f) },
        // Round 12: the arc slid close: the bubble sinks to half, the controls go down with it.
        "home-arc" to { ArcHome(680f) },
        "home-zoom" to { ArcHome(680f, { zoom = 1f }) },
        // Round 14: the arc held and turned (the earth stays still): the day slides under the sun, to 12:50, 4:40 pm,
        // and 9:15 pm with the arc close (the sky and the look go with it).
        "arc-turn-small" to { ArcHome(680f, { turnByArc = true; turning = true; scrub = 770f }) },
        "arc-turn" to { ArcHome(680f, { turnByArc = true; turning = true; scrub = 1000f }) },
        "arc-turn-night" to { if (!AppLook.night) AppLook.k = AppLook.lookAt(1275f); ArcHome(680f, { zoom = 1f; turnByArc = true; turning = true; scrub = 1275f }) },
        // Round 19 (your note: it didn't turn fully): turned round past midnight to 2:30 am and on to 9 am tomorrow, and
        // back to 3 am last night.
        "arc-turn-tomorrow" to { ArcHome(1200f, { turnByArc = true; turning = true; scrub = 1590f }) },
        "arc-turn-tomorrow-am" to { ArcHome(1200f, { turnByArc = true; turning = true; scrub = 1980f }) },
        "arc-turn-last-night" to { ArcHome(480f, { turnByArc = true; turning = true; scrub = 180f }) },
        "arc-grey-now" to { Arc(640f, notDone = setOf("s-polity")) },
        // Round 14: the grey one pulled down to do it late: it lights up as the string goes tight.
        "arc-grey-pull" to { Arc(640f, { pulled = "s-polity"; pullAt = androidx.compose.ui.geometry.Offset(-40f, 150f) }, notDone = setOf("s-polity")) },
        "arc-grey-ready" to { Arc(640f, { pulled = "s-polity"; pullAt = androidx.compose.ui.geometry.Offset(-50f, 270f); ready = true; readyAt = -1f }, notDone = setOf("s-polity")) },
        // Round 14: a bowed string, pulled to the side and not yet tight.
        "arc-pull-side" to { Arc(680f, { pulled = "s-revision"; pullAt = androidx.compose.ui.geometry.Offset(120f, 60f) }) },
        "subject-new" to { Box(Modifier.fillMaxSize().background(Bamboo.Card)) { Named("ScheduleScreenKt", "SubjectChipsNewPreview") } },
        "alarm-sun" to { SunOpening("6:30 am", "Wed 23 Dec", AppLook.night, true, null, {}, {}, {}, still = 4.85f) },
        "alarm-sun-hop" to { SunOpening("6:30 am", "Wed 23 Dec", AppLook.night, true, null, {}, {}, {}, still = 4.45f) },
        "alarm-sun-quiet" to { SunOpening("6:31 am", "Wed 23 Dec", AppLook.night, true, 0.6f, {}, {}, {}, still = 2f) },
        "alarm-sun-not-yet" to {
            SunOpening("6:30 am", "Wed 23 Dec", AppLook.night, true, null, {}, {}, {}, still = 3f, say = "3 more minutes", foot = { m -> com.riziuzi.bamboo.morning.NotYetBar(5.0, 4.0, false, {}, {}, m, still = .7f) })
        },
        "alarm-sun-not-yet-quiet" to { SunOpening("6:31 am", "Wed 23 Dec", AppLook.night, true, 0.6f, {}, {}, {}, still = 2f, say = "Quiet until 6:34", foot = {}) },
        "soft-wake" to { Named("/morning.SoftWakeActivityKt", "SoftWakeScreenPreview") },
        "soft-wake-up" to { Named("/morning.SoftWakeActivityKt", "SoftWakeScreenUpPreview") },
        "bubble-game" to { Named("/morning.MorningGameKt", "BubbleGamePreview") },
        "bubble-game-half" to { Named("/morning.MorningGameKt", "BubbleGameHalfPreview") },
        "bubble-game-end" to { Named("/morning.MorningGameKt", "BubbleGameEndPreview") },
        "asleep" to { Named("/sleep.AsleepScreenKt", "AsleepScreenPreview") },
        "asleep-soon" to { Named("/sleep.AsleepScreenKt", "AsleepScreenSoonPreview") },
        "asleep-rings" to { Named("/sleep.AsleepScreenKt", "AsleepScreenRingsPreview") },
        "asleep-nap" to { Named("/sleep.AsleepScreenKt", "AsleepScreenNapPreview") },
        "asleep-stop" to { Named("/sleep.AsleepScreenKt", "AsleepScreenStopPreview") },
        "locked-wake" to { Named("/sleep.LockedWakeKt", "LockedWakeScreenPreview") },
        "nose-push" to { Named("/sleep.NosePushupsKt", "NosePushupsPreview") },
        "later" to { Named("/sleep.LaterActivityKt", "LaterScreenPreview") },
        "privacy" to { PrivacyPage {} },
        "reading" to { Named("/morning.MorningReadingKt", "ReadingPagePreview") },
        "door" to { Named("/phone.DoorScreenKt", "DoorScreenPreview") },
        "door-open" to { Named("/phone.DoorScreenKt", "DoorScreenOpenPreview") },
        "reading-unheard" to { Named("/morning.MorningReadingKt", "ReadingOverPreview") },
        "reading-result" to { Named("/morning.MorningReadingKt", "ReadingResultPreview") },
        "alarm-open" to {
            Box(Modifier.fillMaxSize()) {
                Named("PushupGateActivityKt", "GateOverlayFacePreview")
                SunOpening("6:30 am", "Wed 23 Dec", AppLook.night, true, null, {}, {}, {}, still = 7.6f, tappedAt = 6f)
            }
        },
        "alarm-face" to { Named("PushupGateActivityKt", "GateOverlayFacePreview") },
        "alarm-risen" to { SunRisen(AppLook.night, still = 3f) },
        "alarm" to { Named("PushupGateActivityKt", "GateOverlayDarkPreview") },
        "pushups" to { Named("PushupGateActivityKt", "GateOverlayPreview") },
        "pushups-no-camera" to { Named("PushupGateActivityKt", "GateOverlayNoCameraPreview") },
        "lantern-sky" to { Named("lanterns.LanternSkyKt", "LanternSkyPreview") },
        "test-home" to { Named("TestHomeKt", "TestHomeScreenPreview") },
        // Round 15 (your note on look 7): every section but the home with Settings › Background on Woven.
        "woven-today" to { Named("TodayScreenKt", "TodayContentPreview") },
        "woven-schedule" to { ScheduleScreen() },
        "woven-schedule-empty" to { ScheduleScreen() },
        "woven-schedule-default" to { ScheduleScreen() },
        "woven-stats" to { com.riziuzi.bamboo.ui.analytics.AnalyticsScreen() },
        "woven-mountain" to { MountainScreen() },
        "woven-world" to { WorldScreen() },
        "woven-settings" to { SettingsScreen() },
        "woven-voice" to { Named("home.VoiceScreenKt", "VoiceContentPreview") },
    )

    @Test
    fun renderLooks() {
        val root = System.getenv("PLANT_FRAMES")?.let { File(it, "look").apply { mkdirs() } }
        assumeTrue(root != null)
        val only = System.getenv("LOOK_ONLY")?.split(',')?.toSet()
        // Sample days for the screens that read the database: three weeks of history (the app's test mode) and a plan.
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        kotlinx.coroutines.runBlocking {
            runCatching {
                com.riziuzi.bamboo.sandbox.Sandbox.startEmpty(ctx)
                com.riziuzi.bamboo.sandbox.Sandbox.makeHistory(ctx, 21, com.riziuzi.bamboo.sandbox.Sandbox.habits(ctx))
            }
            // Move the made days into the real database, so the screens show them without the TEST mark.
            com.riziuzi.bamboo.sandbox.Sandbox.forceOff(ctx)
            com.riziuzi.bamboo.data.BambooDb.closeTest()
            listOf("", "-wal", "-shm").forEach { end ->
                val from = ctx.getDatabasePath(com.riziuzi.bamboo.data.BambooDb.TEST_FILE + end)
                if (from.exists()) from.copyTo(ctx.getDatabasePath(com.riziuzi.bamboo.data.BambooDb.REAL_FILE + end), overwrite = true)
            }
            val dao = com.riziuzi.bamboo.data.BambooDb.get(ctx).dao()
            val now = System.currentTimeMillis()
            listOf("Polity" to 0, "Maths" to 1, "History" to 2, "DSA" to 3).forEachIndexed { i, (name, c) ->
                runCatching { dao.putTag(com.riziuzi.bamboo.data.TagRow("t$i", name, c, false, i, now)) }
            }
            listOf(
                com.riziuzi.bamboo.data.PlanItem("p1", BlockType.FOCUS.name, 540, 90, false, now, "Polity", 0),
                com.riziuzi.bamboo.data.PlanItem("p2", BlockType.FOCUS.name, 660, 90, false, now, "Maths", 1),
                com.riziuzi.bamboo.data.PlanItem("p3", BlockType.SLEEP_WAKE.name, 840, 30, true, now),
                com.riziuzi.bamboo.data.PlanItem("p4", BlockType.FOCUS.name, 900, 90, false, now, "History", 3),
                com.riziuzi.bamboo.data.PlanItem("p5", BlockType.FOCUS.name, 1080, 60, false, now, "DSA", 2),
                com.riziuzi.bamboo.data.PlanItem("p6", BlockType.SLEEP_WAKE.name, 1380, 450, false, now),
            ).forEach { runCatching { dao.putPlanItem(it) } }
        }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            key(n) {
                BambooTheme {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { screens[screen].second() }
                }
            }
        }
        val failed = mutableListOf<String>()
        val dao = com.riziuzi.bamboo.data.BambooDb.get(ctx).dao()
        val plan = kotlinx.coroutines.runBlocking { dao.plan() }
        screens.forEachIndexed { i, (name, _) ->
            if (only != null && name !in only) return@forEachIndexed
            Backdrop.kind = if (name.startsWith("woven-")) Backdrop.Kind.WOVEN else Backdrop.Kind.PAPER
            kotlinx.coroutines.runBlocking {
                if (name.endsWith("schedule-empty")) plan.forEach { dao.dropPlanItem(it.id) }
                else if (name.endsWith("schedule-default")) {
                    // Round 16: what a new student starts with (DayPlan's starter): Focus 9 to 11, night sleep 11 pm.
                    dao.plan().forEach { dao.dropPlanItem(it.id) }
                    val at = System.currentTimeMillis()
                    dao.putPlanItem(com.riziuzi.bamboo.data.PlanItem("starter-focus", BlockType.FOCUS.name, 540, 120, false, at))
                    dao.putPlanItem(com.riziuzi.bamboo.data.PlanItem("starter-sleep", BlockType.SLEEP_WAKE.name, 1380, 450, false, at))
                } else if (dao.plan().map { it.id }.toSet() != plan.map { it.id }.toSet()) {
                    dao.plan().forEach { dao.dropPlanItem(it.id) }
                    plan.forEach { dao.putPlanItem(it) }
                }
            }
            // A first look, not kept: screens that build their picture or read the database get time to finish.
            runCatching {
                AppLook.night = false
                screen = i
                n++
                Snapshot.sendApplyNotifications()
                // The island builds its picture off the main thread and takes longest.
                repeat(if (name == "mountain") 6 else 1) {
                    rule.mainClock.advanceTimeBy(1500L)
                    Thread.sleep(900L)
                    rule.mainClock.advanceTimeBy(1500L)
                }
            }
            for (night in listOf(false, true)) {
                try {
                    AppLook.night = night
                    // The weave and the windows at a fixed time: 12:30 pm in the day look, 10 pm in the night look.
                    Backdrop.fixedMinute = if (night) 1320f else 750f
                    screen = i
                    n++
                    Snapshot.sendApplyNotifications()
                    rule.mainClock.advanceTimeBy(1200L)
                    Thread.sleep(350L) // screens that read the database load off the main thread
                    rule.mainClock.advanceTimeBy(1500L)
                    shot(File(root, "$name-${if (night) "night" else "day"}.png"))
                } catch (e: Throwable) {
                    failed += "$name/${if (night) "night" else "day"}: ${e.javaClass.simpleName} ${e.cause ?: e.message}"
                }
            }
        }
        AppLook.night = false
        Backdrop.kind = Backdrop.Kind.PAPER
        Backdrop.fixedMinute = null
        kotlinx.coroutines.runBlocking { if (dao.plan().isEmpty()) plan.forEach { dao.putPlanItem(it) } }
        File(root, "failed.txt").writeText(failed.joinToString("\n"))
    }
}
