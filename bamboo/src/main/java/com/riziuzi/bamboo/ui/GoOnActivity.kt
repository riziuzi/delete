package com.riziuzi.bamboo.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.Back
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.voice.Earcons
import com.riziuzi.bamboo.voice.VoiceSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The check-in at the end of the ten minutes ([Back]). It opens by itself, like the usual one, and has one question: go on
 * or end here. Nothing listens here, and it does not say so. The usual check-in is not touched by it.
 */
class GoOnActivity : ComponentActivity() {
    private var key: String? = null
    private var subject by mutableStateOf("")
    private var dark by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (keyOf(intent) == key) return
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val none = android.graphics.Color.TRANSPARENT
        AppLook.start(this)
        enableEdgeToEdge(if (AppLook.night) SystemBarStyle.dark(none) else SystemBarStyle.light(none, none), if (AppLook.night) SystemBarStyle.dark(none) else SystemBarStyle.light(none, none))
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        BackToDark.bare(this)
        CheckIns.cancel(this)
        val block = intent.getStringExtra(CheckInActivity.EXTRA_BLOCK) ?: return finish()
        val index = intent.getIntExtra(CheckInActivity.EXTRA_INDEX, 0)
        val app = applicationContext
        key = keyOf(intent)
        CheckIns.shownKey = key
        if (savedInstanceState == null) Earcons.play(this, open = true, key = VoiceSettings.earcon(this))
        lifecycleScope.launch {
            val dao = BambooDb.get(app).dao()
            subject = dao.block(block)?.title?.takeIf { !FocusEngine.isTest(app, block) }.orEmpty()
            // Answered somewhere else, or no longer waiting: this page has nothing to ask any more.
            while (dao.active()?.blockId == block) {
                delay(700)
                // A phone call: the question comes back after it.
                if (com.riziuzi.bamboo.sleep.AlarmLoud.calls(app) && CheckIns.typed != key) { CheckIns.later = key; break }
            }
            leave()
        }
        setContent { FollowLook(); BambooTheme { if (dark) DarkPage { finish() } else GoOnScreen(subject) { on -> CheckIns.scope.launch { Back.answer(app, block, index, on) }; leave() } } }
    }

    /** As after a check-in: a phone that was locked goes dark again. */
    private fun leave() {
        if (dark || isFinishing) return
        if (BackToDark.due(this)) { dark = true; BackToDark.begin(this) } else finish()
    }

    override fun onDestroy() {
        // Closed without an answer: from now on the service waits as for a check-in that was never seen.
        if (isFinishing && CheckIns.shownKey == key) CheckIns.shownKey = null
        super.onDestroy()
    }

    private fun keyOf(i: Intent) = "${i.getStringExtra(CheckInActivity.EXTRA_BLOCK)}#${i.getIntExtra(CheckInActivity.EXTRA_INDEX, 0)}"

    companion object {
        fun intent(ctx: Context, blockId: String, index: Int): Intent = Intent(ctx, GoOnActivity::class.java)
            .putExtra(CheckInActivity.EXTRA_BLOCK, blockId).putExtra(CheckInActivity.EXTRA_INDEX, index)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

/** "10 minutes of Maths are done." and two buttons. */
@Composable
internal fun GoOnScreen(subject: String, answer: (Boolean) -> Unit) {
    val ink = dayNight(Color(0xFF3B2413), Color(0xFFFBE9D6))
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(dayNight(Color(0xFFFFE9CF), Color(0xFF15100B)), dayNight(Color(0xFFF9CFA0), Color(0xFF000000)))))
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp).testTag("go-on"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Line(if (subject.isBlank()) "10 minutes completed" else "10 minutes of $subject completed", 28, ink)
        Spacer(Modifier.height(10.dp))
        Line("Continue or stop?", 19, ink.copy(alpha = .8f), FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Friend(Pal.KON_LOOK, Modifier.size(240.dp)) }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF23956C)).clickable { answer(true) }.padding(vertical = 14.dp).testTag("go-on-yes"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { Line("Continue", 22, Color.White); Line("30 more minutes", 15, Color.White.copy(alpha = .85f), FontWeight.SemiBold) }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(22.dp)).background(dayNight(Color(0x99FFFFFF), Color(0x1FFFFFFF))).clickable { answer(false) }.testTag("go-on-no"),
            contentAlignment = Alignment.Center,
        ) { Line("Stop", 20, ink) }
        Spacer(Modifier.height(22.dp))
    }
}

@Composable
private fun Line(s: String, size: Int, color: Color, weight: FontWeight = FontWeight.ExtraBold) =
    Text(s, color = color, fontSize = size.sp, lineHeight = (size * 1.22f).sp, fontWeight = weight, fontFamily = AppFont, textAlign = TextAlign.Center)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun GoOnScreenPreview() = BambooTheme { GoOnScreen("Maths") {} }

@Preview
@Composable
private fun LinePreview() = BambooTheme { Line("Go on", 22, Color(0xFF23956C)) }
