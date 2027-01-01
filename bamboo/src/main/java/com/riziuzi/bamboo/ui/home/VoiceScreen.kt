package com.riziuzi.bamboo.ui.home

import com.riziuzi.bamboo.ui.backdrop
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.mlkit.genai.common.FeatureStatus
import com.riziuzi.bamboo.text.Hinglish
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.LocalGoTo
import com.riziuzi.bamboo.ui.MenuButton
import com.riziuzi.bamboo.ui.Tab
import com.riziuzi.bamboo.voice.Earcons
import com.riziuzi.bamboo.voice.SilentVoice
import com.riziuzi.bamboo.voice.CheckInCommands
import com.riziuzi.bamboo.voice.VoiceInput
import com.riziuzi.bamboo.voice.VoiceLang
import com.riziuzi.bamboo.voice.VoiceRecognizer
import com.riziuzi.bamboo.voice.VoiceSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

private object V {
    val Bg get() = dayNight(Color(0xFFF4F5F2), Color(0xFF000000))
    val Line get() = dayNight(Color(0xFFF0F2F1), Color(0xFF1A2622))
    val Ink get() = dayNight(Color(0xFF1D2A24), Color(0xFFE3ECE7))
    val Soft get() = dayNight(Color(0xFF7A8882), Color(0xFF7F918A))
    val Label get() = dayNight(Color(0xFF4D5C56), Color(0xFF9FB0A9))
    val Icon get() = dayNight(Color(0xFF4B5A54), Color(0xFF9FB0A9))
    val Green get() = dayNight(Color(0xFF2F9E73), Color(0xFF3FBF8F))
    val GreenDeep get() = dayNight(Color(0xFF257A57), Color(0xFF7FE0B0))
    val GreenPale get() = dayNight(Color(0xFFEEF8F3), Color(0xFF0F2C21))
    val Chip get() = dayNight(Color(0xFFF2F5F4), Color(0xFF16221F))
    val Seg get() = dayNight(Color(0xFFEEF1EF), Color(0xFF111C19))
    val Red get() = dayNight(Color(0xFFD95B50), Color(0xFFFF8A7E))
    val RedPale get() = dayNight(Color(0xFFFDECEB), Color(0xFF3A1714))
    val Gold = Color(0xFFE0B23D)
    val Card get() = dayNight(Color.White, Color(0xFF0F1A18))
}

/** An offline speech pack: null while unknown, else ML Kit's [FeatureStatus], with download progress. */
data class Pack(val status: Int?, val progress: Int? = null)

/** ☰ › Voice (round 3): language, offline packs, Google voice, mic test, writing, commands, mic sound, timing, tune it. */
@Composable
fun VoiceScreen(onBack: () -> Unit = {}) {
    val ctx = LocalContext.current
    val goTo = LocalGoTo.current
    val scope = rememberCoroutineScope()
    val s = VoiceSettings.state(ctx).collectAsState().value
    var tunedV by remember { mutableIntStateOf(0) }
    val learned by produceState(emptyList<String>(), tunedV) { value = runCatching { Subjects.learnedWords(ctx) }.getOrDefault(emptyList()) }
    val tuned = remember(tunedV) { VoiceSettings.tuned(ctx) }
    val packs = remember { mutableStateListOf(Pack(null), Pack(null)) } // English, Hindi
    androidx.compose.runtime.LaunchedEffect(Unit) {
        packs[0] = Pack(SilentVoice.mlKitStatus(VoiceLang.ENGLISH))
        packs[1] = Pack(SilentVoice.mlKitStatus(VoiceLang.HINDI))
    }
    fun download(i: Int) {
        val lang = if (i == 0) VoiceLang.ENGLISH else VoiceLang.HINDI
        packs[i] = Pack(FeatureStatus.DOWNLOADING, 0)
        SilentVoice.download(lang, scope, progress = { p -> packs[i] = Pack(FeatureStatus.DOWNLOADING, p) }, done = { ok ->
            packs[i] = Pack(if (ok) FeatureStatus.AVAILABLE else FeatureStatus.DOWNLOADABLE)
        })
    }

    // The mic test: the real recogniser in the chosen language, for five seconds.
    var testing by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    val pieces = remember { mutableStateListOf<String>() }
    var partial by remember { mutableStateOf("") }
    var testDone by remember { mutableStateOf(false) }
    val input = remember(s.lang) {
        VoiceInput(ctx, s.lang, object : VoiceRecognizer.Listener {
            override fun onListening() { Earcons.play(ctx, open = true, key = VoiceSettings.earcon(ctx)) }
            override fun onPartial(text: String) { partial = text }
            override fun onSegment(text: String) { pieces += text; partial = "" }
            @Suppress("PARAMETER_NAME_CHANGED_ON_OVERRIDE")
            override fun onLevel(v: Float) { level = v }
            override fun onProblem(problem: VoiceRecognizer.Problem, code: Int) { testing = false }
            override fun onFinished() {
                testing = false
                testDone = true
                Earcons.play(ctx, open = false, key = VoiceSettings.earcon(ctx))
            }
        })
    }
    DisposableEffect(input) { onDispose { runCatching { input.destroy() } } }
    fun startTest() {
        if (testing) return
        pieces.clear(); partial = ""; testDone = false; testing = true
        input.start()
        scope.launch {
            delay(5_000)
            if (testing) input.stop()
        }
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) startTest() }
    var askPage by remember { mutableStateOf(false) }
    fun test() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startTest()
        else askPage = true
    }
    val heard = (pieces + listOf(partial)).filter { it.isNotBlank() }.let { if (it.isEmpty()) "" else VoiceSettings.note(ctx, it) }

    VoiceContent(
        s = s, packs = packs, learned = learned, tuneWord = learned.firstOrNull { it !in tuned },
        testing = testing, level = level, heard = heard, testDone = testDone,
        onSet = { f -> VoiceSettings.set(ctx, f) },
        onDownload = ::download,
        onTest = ::test,
        onSound = { k -> VoiceSettings.set(ctx) { it.copy(earcon = k) }; Earcons.play(ctx, open = true, key = k) },
        onTune = { w, right -> VoiceSettings.tune(ctx, w, right); tunedV++ },
        onCheckToday = { goTo(Tab.CHECK_TODAY) },
        menu = { BackButton(onBack) },
    )
    if (askPage) com.riziuzi.bamboo.ui.AskPage(com.riziuzi.bamboo.phone.What.MIC, onYes = { askPage = false; askMic.launch(Manifest.permission.RECORD_AUDIO) }, onNo = { askPage = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceContent(
    s: VoiceSettings.State,
    packs: List<Pack>,
    learned: List<String>,
    tuneWord: String?,
    testing: Boolean,
    level: Float,
    heard: String,
    testDone: Boolean,
    onSet: ((VoiceSettings.State) -> VoiceSettings.State) -> Unit,
    onDownload: (Int) -> Unit,
    onTest: () -> Unit,
    onSound: (String) -> Unit,
    onTune: (String, Boolean) -> Unit,
    onCheckToday: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().backdrop(V.Bg).statusBarsPadding().navigationBarsPadding().testTag("voice")) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            menu()
            Spacer(Modifier.width(4.dp))
            Text("Voice", style = MaterialTheme.typography.titleLarge, color = V.Ink)
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            com.riziuzi.bamboo.ui.FriendSays(com.riziuzi.bamboo.ui.Pal.PAN_LOOK, if (testing) "I am listening." else "I ask, you just speak.")
            Lbl("Language")
            Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(CircleShape).background(V.Seg).padding(3.dp)) {
                listOf(VoiceLang.ENGLISH to "English (India)", VoiceLang.MIX to "Hinglish", VoiceLang.HINDI to "हिंदी").forEach { (l, t) ->
                    val on = s.lang == l
                    val bg by animateColorAsState(if (on) V.Card else Color.Transparent, tween(200), label = "seg")
                    Box(
                        Modifier.weight(1f).height(36.dp).clip(CircleShape).background(bg).clickable { onSet { it.copy(lang = l) } }
                            .testTag("voice-lang-${l.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) { Text(t, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) V.GreenDeep else V.Icon) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Card {
                PackRow("English (India)", packs.getOrNull(0)) { onDownload(0) }
                Divider()
                PackRow("हिंदी", packs.getOrNull(1)) { onDownload(1) }
                if (!com.riziuzi.bamboo.web.Choices.store(androidx.compose.ui.platform.LocalContext.current)) {
                    Divider()
                    SwitchRow(Icons.Rounded.Public, "Google voice when online", "Google then receives the sound", s.googleVoice, "voice-google") { v -> onSet { it.copy(googleVoice = v) } }
                }
            }

            Lbl("Mic test")
            Card {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RowIcon(Icons.Rounded.Mic)
                    Spacer(Modifier.width(12.dp))
                    Text("Speak", fontSize = 14.5.sp, color = V.Ink, modifier = Modifier.weight(1f))
                    Meter(if (testing) level else 0f, testing)
                    Spacer(Modifier.width(10.dp))
                    Pill(if (testing) "···" else "Try", V.GreenPale, V.GreenDeep, Modifier.clickable(enabled = !testing, onClick = onTest).testTag("voice-test"))
                }
                if (heard.isNotEmpty() || testDone) {
                    Text(
                        buildAnnotatedString {
                            append(heard)
                            if (testDone) withStyle(SpanStyle(color = V.Green)) { append(if (heard.isEmpty()) "–" else "  ✓") }
                        },
                        fontSize = 14.sp, color = V.Ink, modifier = Modifier.padding(start = 48.dp, end = 14.dp, bottom = 12.dp).testTag("voice-heard"),
                    )
                }
            }

            Lbl("Writing")
            Card {
                SwitchRow(null, "Hinglish writing", null, s.hinglishWriting, "voice-hinglish", glyph = "अ→a",
                    example = { Example("मैंने पढ़ा", Hinglish.convert("मैंने पढ़ा")) }) { v -> onSet { it.copy(hinglishWriting = v) } }
                Divider()
                SwitchRow(Icons.Rounded.GraphicEq, "Fix sound-alikes", null, s.soundAlikes, "voice-alikes",
                    example = { Example("pollity", "polity", strike = true) }) { v -> onSet { it.copy(soundAlikes = v) } }
                Divider()
                SwitchRow(null, "Auto punctuation", null, s.punctuation, "voice-punct", glyph = ".,?") { v -> onSet { it.copy(punctuation = v) } }
                Divider()
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Glyph("M")
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Words it learns from you", fontSize = 14.5.sp, color = V.Ink)
                        Text("from your tags and what you fix", fontSize = 11.5.sp, color = V.Soft)
                    }
                    Pill("${learned.size}", V.Seg, V.Icon)
                }
                if (learned.isNotEmpty()) {
                    FlowRow(Modifier.padding(start = 48.dp, end = 14.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        learned.take(6).forEach { Chip(it) }
                        if (learned.size > 6) Chip("+${learned.size - 6}")
                    }
                }
            }

            Lbl("Voice commands")
            Card {
                SwitchRow(Icons.Rounded.GraphicEq, "Say a command in a check-in", null, s.commands, "voice-commands") { v -> onSet { it.copy(commands = v) } }
                FlowRow(Modifier.padding(start = 48.dp, end = 14.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    CheckInCommands.SAID.forEach { Chip("\"$it\"") }
                }
            }

            Lbl("Mic on / off sound")
            Card {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RowIcon(Icons.AutoMirrored.Rounded.VolumeUp)
                    Spacer(Modifier.width(12.dp))
                    Text("Played as the mic opens and closes", fontSize = 14.5.sp, color = V.Ink)
                }
                Row(Modifier.padding(start = 48.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VoiceSettings.EARCONS.forEach { k -> SoundTile(k, s.earcon == k) { onSound(k) } }
                }
            }

            Lbl("Check-in timing")
            Card {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("Listen for", fontSize = 14.sp, color = V.Ink, modifier = Modifier.weight(1f))
                        Text("${s.listenSec} s", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = V.GreenDeep)
                    }
                    Slider(
                        value = s.listenSec.toFloat(), onValueChange = { v -> onSet { it.copy(listenSec = v.toInt()) } },
                        valueRange = VoiceSettings.LISTEN.first.toFloat()..VoiceSettings.LISTEN.last.toFloat(),
                        steps = VoiceSettings.LISTEN.last - VoiceSettings.LISTEN.first - 1,
                        colors = SliderDefaults.colors(thumbColor = V.Green, activeTrackColor = V.Green, inactiveTrackColor = V.Seg, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                        modifier = Modifier.testTag("voice-listen"),
                    )
                }
            }

            if (tuneWord != null) {
                Lbl("Tune it · one question at a time")
                Column(
                    Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(V.Card).padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Mic, null, tint = V.Green, modifier = Modifier.size(20.dp))
                    Text(
                        buildAnnotatedString {
                            append("Did you say ")
                            withStyle(SpanStyle(textDecoration = TextDecoration.Underline, color = V.Ink)) { append(tuneWord) }
                            append("?")
                        },
                        fontSize = 21.sp, fontWeight = FontWeight.Light, color = V.Ink, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp).testTag("voice-tune"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundMark("✓", V.GreenPale, V.Green) { onTune(tuneWord, true) }
                        RoundMark("✕", V.RedPale, V.Red) { onTune(tuneWord, false) }
                    }
                }
            }

            Lbl("More")
            Card {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onCheckToday).heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp).testTag("voice-check-today"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckTodayGlyph(V.Icon)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Check today", fontSize = 14.5.sp, color = V.Ink)
                        Text("what each check-in heard", fontSize = 11.5.sp, color = V.Soft)
                    }
                    Text("›", fontSize = 18.sp, color = Color(0xFF9AA6A1))
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun Lbl(t: String) = Text(t, fontSize = 12.sp, color = V.Label, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp))

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(V.Card)) { content() }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(V.Line))

@Composable
private fun RowIcon(icon: ImageVector) = Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
    Icon(icon, null, tint = V.Icon, modifier = Modifier.size(19.dp))
}

@Composable
private fun Glyph(t: String) = Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
    if (t == "M") Canvas(Modifier.size(18.dp)) {
        val u = size.width / 20f
        drawPath(Path().apply { moveTo(4 * u, 15 * u); lineTo(4 * u, 5 * u); lineTo(10 * u, 9 * u); lineTo(16 * u, 5 * u); lineTo(16 * u, 15 * u) }, V.Icon, style = Stroke(1.6f * u))
    } else Text(t, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = V.Icon)
}

@Composable
private fun Pill(t: String, bg: Color, fg: Color, modifier: Modifier = Modifier) =
    Text(t, fontSize = 12.sp, color = fg, modifier = Modifier.clip(CircleShape).background(bg).then(modifier).padding(horizontal = 11.dp, vertical = 4.dp))

@Composable
private fun Chip(t: String) = Text(t, fontSize = 11.5.sp, color = V.Icon, modifier = Modifier.clip(CircleShape).background(V.Chip).padding(horizontal = 9.dp, vertical = 3.dp))

@Composable
private fun Example(from: String, to: String, strike: Boolean = false) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = if (strike) Color(0xFFC0645A) else V.Soft, textDecoration = if (strike) TextDecoration.LineThrough else null)) { append(from) }
            withStyle(SpanStyle(color = V.Soft)) { append("  →  ") }
            withStyle(SpanStyle(color = V.GreenDeep, fontWeight = FontWeight.Medium)) { append(to) }
        },
        fontSize = 12.sp,
    )
}

@Composable
private fun SwitchRow(
    icon: ImageVector?, title: String, sub: String?, on: Boolean, tag: String, glyph: String? = null,
    example: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!on) }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) RowIcon(icon) else Glyph(glyph ?: "")
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.5.sp, color = V.Ink)
            if (sub != null) Text(sub, fontSize = 11.5.sp, color = V.Soft)
            example?.invoke()
        }
        Switch(on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = V.Green, checkedThumbColor = Color.White))
    }
}

@Composable
private fun PackRow(name: String, p: Pack?, onDownload: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RowIcon(Icons.Rounded.Download)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 14.5.sp, color = V.Ink)
            Text("offline", fontSize = 11.5.sp, color = V.Soft)
        }
        when (p?.status) {
            FeatureStatus.AVAILABLE -> Pill("✓", V.GreenPale, V.GreenDeep)
            FeatureStatus.DOWNLOADING -> Pill(p.progress?.let { "$it%" } ?: "···", V.Seg, V.Icon)
            FeatureStatus.DOWNLOADABLE -> Pill("↓", V.Seg, V.Icon, Modifier.clickable(onClick = onDownload).testTag("voice-pack-${name.take(3)}"))
            null -> Pill("···", V.Seg, V.Soft)
            else -> Pill("–", V.Seg, V.Soft)
        }
    }
}

/** Fourteen thin bars that follow the mic level. */
@Composable
private fun Meter(level: Float, live: Boolean) {
    val t by rememberInfiniteTransition(label = "meter").animateFloat(0f, 100f, androidx.compose.animation.core.infiniteRepeatable(tween(100_000, easing = androidx.compose.animation.core.LinearEasing)), label = "t")
    val lv by animateFloatAsState(level.coerceIn(0f, 1f), tween(80), label = "lv")
    Canvas(Modifier.width(54.dp).height(22.dp)) {
        val w = 3.dp.toPx()
        val gap = (size.width - 14 * w) / 13f
        for (i in 0 until 14) {
            val wob = if (live) abs(sin(t * 9f + i * 0.7f)) else 0f
            val h = 3.dp.toPx() + wob * lv * 17.dp.toPx()
            drawRoundRect(V.Green, Offset(i * (w + gap), (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
    }
}

@Composable
private fun SoundTile(key: String, on: Boolean, onClick: () -> Unit) {
    val ink = if (on) V.Green else V.Icon
    Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(if (on) V.GreenPale else Color.Transparent)
            .border(1.5.dp, if (on) V.Green else V.Line, RoundedCornerShape(12.dp)).clickable(onClick = onClick).testTag("voice-sound-$key"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val u = size.width / 22f
            val st = Stroke(1.6f * u, cap = StrokeCap.Round)
            when (key) {
                // A drop of water.
                "water" -> drawPath(Path().apply { moveTo(11 * u, 2 * u); cubicTo(9 * u, 6 * u, 6 * u, 9 * u, 6 * u, 13 * u); cubicTo(6 * u, 19.5f * u, 16 * u, 19.5f * u, 16 * u, 13 * u); cubicTo(16 * u, 9 * u, 13 * u, 6 * u, 11 * u, 2 * u); close() }, ink, style = st)
                // A small bird: two wings in flight.
                "bird" -> drawPath(Path().apply { moveTo(2 * u, 9 * u); quadraticTo(6.5f * u, 5 * u, 11 * u, 12 * u); quadraticTo(15.5f * u, 5 * u, 20 * u, 9 * u) }, ink, style = st)
                // A woodblock, and its slit.
                "wood" -> {
                    drawRoundRect(ink, Offset(3 * u, 6 * u), androidx.compose.ui.geometry.Size(16 * u, 10 * u), androidx.compose.ui.geometry.CornerRadius(3 * u), style = st)
                    drawLine(ink, Offset(7 * u, 11 * u), Offset(15 * u, 11 * u), 1.6f * u, StrokeCap.Round)
                }
                // A bamboo flute: the tube and its holes.
                "flute" -> {
                    drawLine(ink, Offset(3 * u, 17 * u), Offset(19 * u, 5 * u), 3.2f * u, StrokeCap.Round)
                    listOf(0.35f, 0.5f, 0.65f).forEach { k -> drawCircle(if (on) V.GreenPale else V.Card, 0.8f * u, Offset((3 + 16 * k) * u, (17 - 12 * k) * u)) }
                }
                "bowl" -> drawPath(Path().apply { moveTo(2 * u, 8 * u); lineTo(20 * u, 8 * u); cubicTo(20 * u, 14 * u, 16 * u, 17 * u, 11 * u, 17 * u); cubicTo(6 * u, 17 * u, 2 * u, 14 * u, 2 * u, 8 * u); close() }, ink, style = st)
                else -> {
                    drawPath(Path().apply { moveTo(3 * u, 8 * u); lineTo(3 * u, 14 * u); lineTo(7 * u, 14 * u); lineTo(11 * u, 17 * u); lineTo(11 * u, 5 * u); lineTo(7 * u, 8 * u); close() }, ink)
                    drawLine(ink, Offset(14 * u, 9 * u), Offset(18 * u, 13 * u), 1.5f * u, StrokeCap.Round)
                    drawLine(ink, Offset(18 * u, 9 * u), Offset(14 * u, 13 * u), 1.5f * u, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun RoundMark(t: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, fontSize = 18.sp, color = fg)
    }
}

/** Lines with a tick: Check today. */
@Composable
fun CheckTodayGlyph(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val u = size.width / 20f
        val w = 1.6f * u
        drawLine(tint, Offset(4 * u, 10 * u), Offset(16 * u, 10 * u), w, StrokeCap.Round)
        drawLine(tint, Offset(4 * u, 6 * u), Offset(13 * u, 6 * u), w, StrokeCap.Round)
        drawLine(tint, Offset(4 * u, 14 * u), Offset(10 * u, 14 * u), w, StrokeCap.Round)
        drawPath(Path().apply { moveTo(13.5f * u, 14 * u); lineTo(15 * u, 15.5f * u); lineTo(18 * u, 12 * u) }, tint, style = Stroke(w, cap = StrokeCap.Round))
    }
}

@Preview(widthDp = 380, heightDp = 1500)
@Composable
private fun VoiceContentPreview() {
    VoiceContent(
        s = VoiceSettings.State(), packs = listOf(Pack(FeatureStatus.AVAILABLE), Pack(FeatureStatus.DOWNLOADABLE)),
        learned = listOf("leetcode", "polity", "preamble", "mauryan", "integration", "graphs", "dp", "rights"),
        tuneWord = "graphs", testing = false, level = 0f, heard = "Testing the mic, polity and leetcode.", testDone = true,
        onSet = {}, onDownload = {}, onTest = {}, onSound = {}, onTune = { _, _ -> }, onCheckToday = {}, menu = {},
    )
}

@Preview
@Composable
private fun SoundTilePreview() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.background(Color.White).padding(10.dp)) {
        VoiceSettings.EARCONS.forEach { SoundTile(it, it == "water") {} }
    }
}

@Preview
@Composable
private fun MeterPreview() = Box(Modifier.background(Color.White).padding(10.dp)) { Meter(0.7f, true) }

@Preview
@Composable
private fun CheckTodayGlyphPreview() = Box(Modifier.background(Color.White).padding(10.dp)) { CheckTodayGlyph(V.Icon) }

/** Back to Settings (Voice is a page inside Settings). */
@Composable
private fun BackButton(onBack: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onBack).testTag("voice-back"),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Settings",
            tint = V.Ink, modifier = Modifier.size(24.dp),
        )
    }
}

@Preview
@Composable
private fun BackButtonPreview() {
    BackButton {}
}
