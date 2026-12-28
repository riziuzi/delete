package com.riziuzi.bamboo.rest

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import kotlinx.coroutines.launch

/** Settings › Test: every state of the small widget, also when it is not on the home screen. The widget itself opens no page of its own. */
class OnActivity : ComponentActivity() {
    private var pct by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLook.start(this)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        val app = applicationContext
        CheckIns.scope.launch { pct = runCatching { DayShare.today(app) }.getOrDefault(0) }
        setContent { BambooTheme { StatesScreen(pct, NextWidget.ids(app).isNotEmpty(), { k -> NextWidget.show(app, k) }, { go(it) }, { NextWidget.show(app, null); finish() }) } }
    }

    private fun go(route: String) {
        startActivity(Intent(this, com.riziuzi.bamboo.ui.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("open", route))
        finish()
    }

    companion object {
        fun intent(ctx: Context): Intent = Intent(ctx, OnActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

/** The widget as it looks on the home screen, twice as large, with a light red button for each of its states. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatesScreen(pct: Int, placed: Boolean, pick: (NextKind) -> Unit, go: (String) -> Unit, close: () -> Unit) {
    var kind by remember { mutableStateOf(NextKind.NEXT) }
    var on by remember { mutableStateOf(true) }
    val up = remember(kind) { NextWidget.sample(kind) }
    Box(Modifier.fillMaxSize().background(Color(0xD9101A17)).pointerInput(Unit) { detectTapGestures { close() } }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            LidPicture(pct, up, on, 2f, { on = !on }) { go(up.route) }
            Text(if (placed) "The widget on your home screen shows it for 10 minutes." else "The widget is not on your home screen yet.", color = Color(0xCCFFFFFF), fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 15.sp, textAlign = TextAlign.Center)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, n) in STATE_NAMES) Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(if (k == kind) Color(0xFFFF9A8C) else Color(0xFFFCE4E1)).clickable { kind = k; on = true; pick(k) }.padding(horizontal = 14.dp, vertical = 11.dp),
                ) { Text(n, color = Color(0xFF8E2E25), fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
            }
        }
    }
}

/** The opening and its lid, [k] times as large as on the home screen. */
@Composable
internal fun LidPicture(pct: Int, up: NextUp, on: Boolean, k: Float, turn: () -> Unit, open: () -> Unit) {
    val ctx = LocalContext.current
    val well = remember(up) { NextFace.well(ctx, 3f * k, up, still = false).asImageBitmap() }
    val film = remember(up) { NextFace.film(ctx, 2f * k, up).map { it.asImageBitmap() } }
    var at by remember { mutableIntStateOf(0) }
    LaunchedEffect(up) { while (true) { delay((NextFace.ROUND * 1000 / NextFace.PICTURES).toLong()); at = (at + 1) % NextFace.PICTURES } }
    val lid = remember(pct, on) { NextFace.lid(ctx, 3f * k, pct, on).asImageBitmap() }
    val x by animateDpAsState((if (on) 3f else NextFace.WELL_W - NextFace.LID_W - 3f).dp * k, label = "lid")
    val still = remember { MutableInteractionSource() }
    Box(Modifier.size(NextFace.WELL_W.dp * k, NextFace.WELL_H.dp * k).clickable(still, null) { if (on) open() else turn() }) {
        Image(well, up.word, Modifier.fillMaxSize())
        if (on) Image(film[at], null, Modifier.offset((NextFace.WELL_W - NextFace.FILM_W - 12f).dp * k, 1.dp * k).size(NextFace.FILM_W.dp * k, NextFace.FILM_H.dp * k))
        Image(lid, if (on) "On, $pct percent" else "Off", Modifier.offset(x, 3.dp * k).size(NextFace.LID_W.dp * k, NextFace.LID_H.dp * k).clickable(still, null, onClick = turn))
    }
}

private val STATE_NAMES = listOf(
    NextKind.NEXT to "A block comes later", NextKind.ASK to "A check-in waits", NextKind.SOON to "A block starts soon", NextKind.RUN to "A block is running", NextKind.BACK to "A friend has a message", NextKind.RED to "Half hours have no answer", NextKind.SLEEP to "It is time to sleep",
    NextKind.LOOK to "The phone was used too much", NextKind.STORY to "A story is ready", NextKind.PLAN to "Nothing is planned",
)

@Preview(widthDp = 390, heightDp = 780)
@Composable
private fun StatesScreenPreview() { BambooTheme { StatesScreen(72, placed = false, pick = {}, go = {}, close = {}) } }

@Preview(widthDp = 320, heightDp = 1500)
@Composable
private fun LidPicturePreview() = BambooTheme {
    Column(Modifier.background(Color(0xFF6F8FA8)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NextKind.entries.forEach { LidPicture(72, NextWidget.sample(it), true, 1f, {}, {}) }
        LidPicture(72, NextWidget.sample(NextKind.NEXT), false, 1f, {}, {})
    }
}
