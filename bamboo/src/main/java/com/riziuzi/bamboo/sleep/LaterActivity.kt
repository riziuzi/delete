package com.riziuzi.bamboo.sleep

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.LateRule
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.Friend
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.ui.TabularDigits
import com.riziuzi.bamboo.ui.clockTime
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * "When should we wake you up?" It opens for a student who is still awake when only little of the night is left: from the
 * note of the night, right after "Good night" was pressed so late, or from the page of the running night. The new time
 * counts for this one morning only.
 */
class LaterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val none = android.graphics.Color.TRANSPARENT
        AppLook.start(this)
        enableEdgeToEdge(SystemBarStyle.dark(none), SystemBarStyle.dark(none))
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        Notes.hideLate(this)
        val test = intent.getBooleanExtra(TEST, false)
        val zone = ZoneId.systemDefault()
        val midnight = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        // A test always plays at half past one in the morning, so that the page looks as it will be.
        val now = if (test) midnight + 94 * 60_000L else System.currentTimeMillis()
        val wake = if (test) midnight + 390 * 60_000L else SleepEngine.state(this)?.takeIf { !it.nap && !it.ringing && !it.soft }?.wakeAtUtc
        if (wake == null) { finish(); return }
        val app = applicationContext
        setContent {
            BambooTheme {
                var at by remember { mutableLongStateOf(LateRule.first(now, wake)) }
                val out by produceState(emptyList<String>(), at) { value = SleepEngine.missed(app, now, at).map { DayPlan.title(it) } }
                LaterScreen(
                    now, wake, at, out, onAt = { at = it },
                    onSet = {
                        if (test) android.widget.Toast.makeText(app, "Test only. Your alarm has not changed.", android.widget.Toast.LENGTH_LONG).show()
                        else CheckIns.scope.launch { SleepEngine.later(app, at); SleepService.later(app) }
                        finish()
                    },
                    onKeep = { if (!test) SleepEngine.markAsked(app); finish() },
                )
            }
        }
    }

    /** Left for the start screen or another app: the window of Bamboo goes as it would from the page below. */
    override fun onStop() {
        super.onStop()
        if (!isTaskRoot) AlarmGuard.leave(this)
    }

    companion object {
        private const val TEST = "test"

        /** From a page of Bamboo it opens on top of that page and leads back to it. From a note it is a window of its own. */
        fun intent(ctx: Context, test: Boolean = false): Intent = Intent(ctx, LaterActivity::class.java).putExtra(TEST, test)
            .addFlags(if (page(ctx)) Intent.FLAG_ACTIVITY_SINGLE_TOP else Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        private tailrec fun page(ctx: Context?): Boolean = when (ctx) {
            is android.app.Activity -> true
            is android.content.ContextWrapper -> page(ctx.baseContext)
            else -> false
        }
    }
}

private val Moonlight = Color(0xFFD9E2F7)
private val Gold = Color(0xFFFFD65A)

/** [out]: the blocks that begin before the new time, and are left out on this day. */
@Composable
internal fun LaterScreen(now: Long, wake: Long, at: Long, out: List<String>, onAt: (Long) -> Unit, onSet: () -> Unit, onKeep: () -> Unit) {
    val touch = LocalHapticFeedback.current
    fun go(t: Long) { if (t != at) { touch.performHapticFeedback(HapticFeedbackType.TextHandleMove); onAt(t) } }
    val changed = at > wake
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF050913), Color(0xFF14204A), Color(0xFF2B2F63)))).testTag("later")) {
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0 until 46) {
                val x = ((kotlin.math.sin(i * 127.1f) * 43758.547f) % 1f + 1f) % 1f
                val y = ((kotlin.math.sin((i + 40) * 127.1f) * 43758.547f) % 1f + 1f) % 1f
                drawCircle(Moonlight.copy(alpha = .16f + .3f * ((i * 7) % 5) / 5f), (1f + (i % 3) * .5f).dp.toPx(), Offset(x * size.width, y * size.height * .62f))
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp)) {
        val friend = if (maxHeight < 600.dp) 0.dp else if (maxHeight < 720.dp) 96.dp else 150.dp
        val middle = minOf(206.dp, maxWidth - 124.dp)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // The two buttons below always stay in sight; on a very low screen what stands above them can be pushed.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(22.dp))
            if (friend > 0.dp) { Friend(Pal.FUKU_TEA, Modifier.size(friend)); Spacer(Modifier.height(10.dp)) }
            Words("When should we wake you up?", 27, Color.White)
            Spacer(Modifier.height(8.dp))
            Words("Alarm: ${short(wake)}. Sleep from now: ${LateRule.span(LateRule.left(now, wake))}.", 17, Moonlight, FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Round("−", "15 minutes earlier", changed) { go(LateRule.step(at, -1, wake)) }
                Column(Modifier.width(middle), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(large(at), style = TabularDigits.copy(fontSize = with(LocalDensity.current) { (middle * (62f / 206f)).toSp() }, fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1)
                    Words("${LateRule.span(LateRule.left(now, at))} of sleep", 18, Gold)
                }
                Round("+", "15 minutes later", at < wake + LateRule.MOST * 60_000L) { go(LateRule.step(at, 1, wake)) }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally)) {
                LateRule.offers(now, wake).forEach { o ->
                    val on = o.at == at
                    Box(
                        Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(18.dp)).background(if (on) Gold else Color.White.copy(alpha = .11f)).clickable { go(o.at) }.testTag("later-${o.hours}"),
                        contentAlignment = Alignment.Center,
                    ) { Words("${o.hours} h", 19, if (on) Color(0xFF4A3204) else Color.White) }
                }
            }
            }
            Words(
                when {
                    !changed -> ""
                    out.isEmpty() -> "Only for this morning."
                    else -> "Only for this morning. Skipped: ${listed(out)}."
                },
                16, Moonlight, FontWeight.SemiBold, lines = 2,
            )
            } }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(22.dp)).background(Gold).clickable { if (changed) onSet() else onKeep() }.testTag("later-set"),
                contentAlignment = Alignment.Center,
            ) { Words("Set alarm: ${short(at)}", 22, Color(0xFF4A3204)) }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .11f)).clickable { onKeep() }.testTag("later-keep"),
                contentAlignment = Alignment.Center,
            ) { Words("Keep ${short(wake)}", 19, Color.White) }
            Spacer(Modifier.height(18.dp))
        } }
    }
}

/** "Maths", "Maths and Polity", "Maths, Polity and History". */
private fun listed(l: List<String>): String = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + " and " + l.last()

private fun short(utc: Long) = clockTime(utc)

/** The big time: the digits, and a small am or pm. */
private fun large(utc: Long) = clockTime(utc).split(' ').let { p -> androidx.compose.ui.text.buildAnnotatedString { append(p[0]); pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = .355.em)); append(" " + p.last()); pop() } }

@Composable
private fun Words(s: String, size: Int, color: Color, weight: FontWeight = FontWeight.ExtraBold, lines: Int = Int.MAX_VALUE) =
    Text(s, color = color, fontSize = size.sp, lineHeight = (size * 1.28f).sp, fontWeight = weight, fontFamily = AppFont, textAlign = TextAlign.Center, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
private fun Round(sign: String, what: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(62.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) .16f else .06f)).clickable(enabled = on, onClick = onClick).semantics { contentDescription = what },
    contentAlignment = Alignment.Center,
) { Words(sign, 30, Color.White.copy(alpha = if (on) 1f else .35f)) }

private const val P_NOW = 1_799_956_800_000L

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun LaterScreenPreview() = BambooTheme { LaterScreen(P_NOW, P_NOW + 296 * 60_000L, P_NOW + 371 * 60_000L, listOf("Maths"), {}, {}, {}) }

@Preview
@Composable
private fun WordsPreview() = BambooTheme { Words("Wake me at 7:45", 22, Color(0xFF4A3204)) }

@Preview
@Composable
private fun RoundPreview() = BambooTheme { Round("+", "15 minutes later", true) {} }
