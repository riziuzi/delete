package com.riziuzi.bamboo.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.phone.AskFirst
import com.riziuzi.bamboo.phone.What
import com.riziuzi.bamboo.web.Choices

/**
 * The page before Android's own question ([AskFirst]). After "Agree" the question comes, or the phone's settings open where
 * Android has no question for it. "Not now" and going back leave everything as it was.
 */
class AskFirstActivity : ComponentActivity() {
    private var what = What.MIC
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        AskFirst.done(applicationContext, what, ok)
        if (!ok) AskFirst.refused = what
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val none = android.graphics.Color.TRANSPARENT
        AppLook.start(this)
        enableEdgeToEdge(if (AppLook.night) SystemBarStyle.dark(none) else SystemBarStyle.light(none, none), if (AppLook.night) SystemBarStyle.dark(none) else SystemBarStyle.light(none, none))
        super.onCreate(savedInstanceState)
        what = runCatching { What.valueOf(intent.getStringExtra(AskFirst.WHAT).orEmpty()) }.getOrNull() ?: return finish()
        val lines = AskFirst.text(this, what)
        setContent { FollowLook(); BambooTheme { AskPage(what, lines, friends = Choices.friends(this), onYes = ::yes, onNo = { AskFirst.refused = what; finish() }) } }
    }

    private fun yes() {
        AskFirst.agree(this, what)
        val p = AskFirst.question(this, what)
        when {
            p == null -> { AskFirst.done(applicationContext, what, true); finish() }
            canAsk(this, p) -> ask.launch(p)
            // After two times "Don't allow", Android shows no question any more.
            else -> { if (what == What.PHOTO) AskFirst.done(applicationContext, what, true); AskFirst.settings(this, what); finish() }
        }
    }
}

/** Whether Android still shows its question for [permission]. It is remembered that it was asked now. */
internal fun canAsk(a: android.app.Activity, permission: String): Boolean {
    val p = a.getSharedPreferences("gate", Context.MODE_PRIVATE)
    val before = p.getBoolean(permission, false)
    p.edit().putBoolean(permission, true).apply()
    return !before || a.shouldShowRequestPermissionRationale(permission)
}

/** The same page inside of a screen that has to stay open behind it (the alarm, a test of the microphone). */
@Composable
internal fun AskPage(what: What, onYes: () -> Unit, onNo: () -> Unit) {
    val ctx = LocalContext.current
    // The clock and the signs at the top: dark on this light page, and as they were when it goes.
    DisposableEffect(AppLook.night) {
        val w = (ctx as? android.app.Activity)?.window ?: return@DisposableEffect onDispose { }
        val bar = androidx.core.view.WindowCompat.getInsetsController(w, w.decorView)
        val before = bar.isAppearanceLightStatusBars
        bar.isAppearanceLightStatusBars = !AppLook.night
        onDispose { bar.isAppearanceLightStatusBars = before }
    }
    AskPage(what, AskFirst.text(ctx, what), Choices.friends(ctx), onYes = { AskFirst.agree(ctx, what); onYes() }, onNo = {
        // "You type your check-ins": from now on, so an empty field is no answer, and not a fault of the phone.
        if (what == What.MIC) goWithout(ctx, setOf(What.MIC.name))
        onNo()
    })
}

@Composable
internal fun AskPage(what: What, lines: List<String>, friends: Boolean, onYes: () -> Unit, onNo: () -> Unit) {
    val ink = dayNight(Color(0xFF1E2B26), Color(0xFFEDF3F0))
    val soft = dayNight(Color(0xFF4A5A53), Color(0xFFB4C2BC))
    BackHandler(onBack = onNo)
    Column(
        Modifier.fillMaxSize().background(dayNight(Color(0xFFF4FAF5), Color(0xFF000000)))
            .pointerInput(Unit) { detectTapGestures { } } // nothing behind it is pressed through the page
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp).testTag("ask-${what.name}"),
    ) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            Spacer(Modifier.height(24.dp))
            if (friends) Friend(if (what == What.KURO) Pal.KURO_LIE else Pal.PAN_LOOK, Modifier.size(132.dp).align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(18.dp))
            Text(what.title, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.testTag("ask-title"))
            lines.forEach {
                Spacer(Modifier.height(12.dp))
                Text(it, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, color = soft)
            }
            Spacer(Modifier.height(20.dp))
        }
        AskButton("Agree", Color(0xFF23956C), Color.White, "ask-yes", onYes)
        Spacer(Modifier.height(10.dp))
        AskButton("Not now", dayNight(Color(0xFFE3EDE6), Color(0xFF1C2622)), ink, "ask-no", onNo)
        Text(what.later, fontSize = 13.5.sp, lineHeight = 18.sp, color = soft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp))
    }
}

@Composable
private fun AskButton(words: String, color: Color, ink: Color, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(color).clickable(role = Role.Button, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(words, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ink) }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AskPagePreview() { AskPage(What.PHOTO, What.PHOTO.text, friends = true, onYes = {}, onNo = {}) }

@Preview(widthDp = 400)
@Composable
private fun AskButtonPreview() { AskButton("Agree", Color(0xFF23956C), Color.White, "ask-yes") {} }
