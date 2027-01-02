package com.riziuzi.bamboo

import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.ui.OldHome
import com.riziuzi.bamboo.voice.FakeVoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Walks the new screens inside the real app: they draw, they follow the phone's data, and their buttons do what they say. */
@RunWith(AndroidJUnit4::class)
class FrontTour {
    @get:Rule
    val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
    }

    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private val dao get() = BambooDb.get(ctx).dao()

    private fun web(v: View): WebView? = when (v) {
        is WebView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { web(v.getChildAt(it)) }
        else -> null
    }

    /** What the page answers to a line of its own language (as JSON). */
    private fun ActivityScenario<MainActivity>.ask(line: String): String {
        val l = CountDownLatch(1)
        var r = "null"
        onActivity { a -> web(a.window.decorView)?.evaluateJavascript(line) { r = it; l.countDown() } ?: l.countDown() }
        l.await(20, TimeUnit.SECONDS)
        return r
    }

    private fun ActivityScenario<MainActivity>.until(what: String, line: String, ms: Long = 60_000) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (ask("!!($line)") == "true") return; Thread.sleep(300) }
        throw AssertionError("Timed out waiting for: $what (${ask("JSON.stringify([window.APP&&APP.cur,window.BB&&BB.s&&BB.s.run])")})")
    }

    private fun waitFor(what: String, ms: Long = 40_000, check: suspend () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (runBlocking { check() }) return; Thread.sleep(300) }
        throw AssertionError("Timed out waiting for: $what")
    }

    private fun shot(name: String, wait: Long = 2_500) {
        Thread.sleep(wait)
        val b: Bitmap = instr.uiAutomation.takeScreenshot() ?: return
        val dir = File(ctx.getExternalFilesDir(null), "screens").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Before
    fun quiet() {
        OldHome.only = false
        DayPlan.alarmsOff = true
        ReadyPhone.prepare(instr)
        runBlocking { dao.runningBlockOf("FOCUS")?.let { FocusEngine.end(ctx, it.clientEventId, com.riziuzi.bamboo.core.EndReason.APP_STOPPED) } }
    }

    @Test
    fun screensAndABlock() {
        FocusTiming.sessionMsOverride = 25_000
        FocusTiming.listenMsOverride = 5_000
        FakeVoice.script = listOf(1_200L to "modern history")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { s ->
                s.until("the screens to load", "window.APP&&window.BB&&BB.s&&APP.cur")
                // A page without a height draws nothing at all.
                assertEquals("true", s.ask("document.getElementById('app').clientHeight>300"))
                for (k in listOf("hello", "home", "schedule", "world", "analytics", "coach/pan", "settings", "house")) {
                    val p = k.split("/")
                    s.ask("APP.go('${p[0]}'${p.getOrNull(1)?.let { ",'$it'" } ?: ""})")
                    s.until("the screen $k", "APP.cur==='${p[0]}'")
                    shot("new-${p[0]}")
                }
                s.ask("APP.go('home')")
                // "History" is said at the check-in. The time still belongs to the subject of the block.
                com.riziuzi.bamboo.text.Subjects.choose(ctx, "Maths")
                s.ask("BB.act('start',{min:60})")
                waitFor("the block to start") { dao.active() != null }
                s.until("home to show the block", "BB.s.run")
                shot("new-focus")
                waitFor("the check-in to be answered", 70_000) { (dao.latestBlock().first()?.completedSessions ?: 0) >= 1 }
                val b = runBlocking { dao.latestBlock().first() }!!
                assertEquals("Maths", runBlocking { dao.sessionsOf(b.clientEventId) }.first().subjectTag)
                Thread.sleep(6_000)
                s.ask("BB.act('stop')")
                waitFor("the block to end") { dao.active() == null }
                s.until("home to show the end", "!BB.s.run")
                shot("new-result")
                assertTrue(s.ask("BB.s.coins").toInt() >= 10)
            }
        } finally {
            FakeVoice.script = null
            FocusTiming.sessionMsOverride = null
            FocusTiming.listenMsOverride = null
        }
    }
}
