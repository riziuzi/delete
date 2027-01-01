@file:Suppress("UNUSED_PARAMETER", "unused")
package com.riziuzi.bamboo.ui

import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.ZoneId

// Stand-ins for Bamboo's pages and pictures. They only write down that they were opened.

@Volatile var shown = false
@Volatile var shownAt = 0L
const val MORNING = "morning"

enum class GatePurpose { FOCUS, QUIET, FOCUS_DESK, SLEEP, REVIEW, PLANNED, TEN }
fun gateReady(ctx: Context, p: GatePurpose): Boolean = p !in fake.Setup.gateMissing
/** What was answered with a no on a card of Home. */
fun goWithout(ctx: Context, needs: Set<String>) { fake.Setup.without += needs }
fun gateMissing(ctx: Context): Int = fake.Setup.gateMissing.size
fun typesOnly(ctx: Context) = fake.Setup.typesOnly

/** The same as in ui/SleepSheet.kt. */
data class SleepPlan(val nap: Boolean, val wakeMinuteOfDay: Int, val napMinutes: Int) {
    fun wakeAt(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        if (nap) return now + napMinutes * 60_000L
        val t = Instant.ofEpochMilli(now).atZone(zone)
        var wake = t.toLocalDate().atStartOfDay(zone).plusMinutes(wakeMinuteOfDay.toLong())
        while (wake.toInstant().toEpochMilli() < now + 30 * 60_000L) wake = wake.plusDays(1)
        return wake.toInstant().toEpochMilli()
    }
}
fun clockTime(utc: Long): String = com.riziuzi.bamboo.sleep.SleepService.timeText(utc)
fun minuteOfDayLabel(m: Int): String = com.riziuzi.bamboo.plan.DayPlan.label(m)

enum class Trip { POP_UP, LOCK_SCREEN, NOTIFICATIONS, USAGE, MIC, CAMERA, SCROLL, DND }
object FloatHelper { fun go(ctx: Context, t: Trip) { fake.Phone.log("settings:$t") } }
object FrontBar { var dark = false }
object UiSounds { fun start(c: Context) { fake.Phone.log("bowl:dnd=" + (c.getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter != 1)) }; fun cancel(c: Context) {}; fun end(c: Context) {}; fun coin(c: Context) {}; fun bowl(c: Context) {} }
object Backdrop { enum class Kind { PAPER, WOVEN }; var kind = Kind.PAPER; val woven = false; fun set(c: Context, k: Kind) { kind = k } }
object AppLook {
    enum class Mode { TIME, DAY, NIGHT }
    var mode = Mode.TIME; var night = false
    fun set(c: Context, m: Mode) { mode = m }
    fun nowMinute(): Float = fake.Clock.time().let { it.hour * 60 + it.minute + it.second / 60f }
}
enum class Pal { PAN_LOOK, PAN_READ, PAN_WAVE, PAN_CHEER, PAN_TEA, PAN_SHRUG, PAN_THINK, PAN_LOVE, TOKI_WHISTLE, TOKI_JOYFUL, TOKI_STRICT, TOKI_PUSH, FUKU_SLEEP, FUKU_TEA, KURO_LIE, KURO_SHOCK, KON_LEAD, KON_LOOK, KON_READ, KON_WAVE, KON_CHEER, KON_TEA, KON_SHRUG, KON_THINK, POKO_LOOK, YUZU_TEA, TOKI_SLEEP;
    val sheet = 1; companion object { const val COLUMNS = 8 } }

class MainActivity : android.app.Activity()
class PushupGateActivity : android.app.Activity() { companion object {
    fun intent(c: Context) = Intent(c, PushupGateActivity::class.java); fun test(c: Context) = intent(c).putExtra("test", true); fun only(c: Context, w: String) = test(c).putExtra("only", w) } }
class SleepTestActivity : android.app.Activity() { companion object { fun intent(c: Context) = Intent(c, SleepTestActivity::class.java) } }
/** The page that says what will be read. The test says Agree or Not now, and what Android's own question gets. */
class AskFirstActivity : android.app.Activity()
class GoOnActivity : android.app.Activity() { companion object { fun intent(c: Context, id: String, i: Int) = Intent(c, GoOnActivity::class.java).putExtra("block", id).putExtra("index", i) } }

/** The check-in page. Whether it opens is written down; what is answered comes from the test. */
class CheckInActivity : android.app.Activity() { companion object {
    const val EXTRA_BLOCK = "block"; const val EXTRA_INDEX = "index"; const val EXTRA_TEST = "test"; const val EXTRA_FIRST = "first"
    fun timed(c: Context, id: String, i: Int) = Intent(c, CheckInActivity::class.java).putExtra(EXTRA_BLOCK, id).putExtra(EXTRA_INDEX, i)
    fun test(c: Context) = Intent(c, CheckInActivity::class.java).putExtra(EXTRA_TEST, true) } }
object BackToDark { @Volatile var wasOff = false }
