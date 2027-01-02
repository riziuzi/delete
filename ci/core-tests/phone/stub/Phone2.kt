@file:Suppress("UNUSED_PARAMETER", "unused")
package com.riziuzi.bamboo.phone

import android.content.Context
import android.content.Intent

/** The page over a blocked app. It closes by itself in a test when Phone's owner leaves. */
class HoldActivity : android.app.Activity() { companion object {
    @Volatile var shown = false
    fun intent(c: Context, pkg: String, block: String?) = Intent(c, HoldActivity::class.java).putExtra("pkg", pkg).putExtra("block", block)
    fun test(c: Context, night: Boolean = false) = Intent(c, HoldActivity::class.java).putExtra("test", true)
    fun door(c: Context, pkg: String, before: String?, block: String?, test: Boolean = false) = Intent(c, HoldActivity::class.java).putExtra("pkg", pkg).putExtra("door", true) } }
/** Kuro's window is only written down. What is counted while it lies there is the app's own: KuroSit, once a second, until another app is in front for two looks. */
object KuroOverlay {
    private val main = android.os.Handler(); private var sits: Context? = null; private var away = 0; private var front: String? = null; private var from = 0L
    var size = 0; private set
    /** The app he sits on. */
    var on = ""; private set
    fun showing() = sits != null
    fun stoppedAt(c: Context) = ""
    fun sitMinutes(c: Context, p: String) { KuroSit.begin(); if (sits == null) fake.Phone.log("kuro:sits"); sits = c; on = p; away = 0; size = 0; from = fake.Clock.ms - 60_000L; front = p; main.removeCallbacks(watch); main.postDelayed(watch, 1_000L) }
    fun leave() { if (sits != null) { sits = null; fake.Phone.log("kuro:leaves") } }
    private val watch: Runnable = object : Runnable { override fun run() {
        val c = sits ?: return; val now = fake.Clock.ms
        val lit = fake.Phone.screenOn && !fake.Phone.locked
        if (lit) { front = AppGuard.front(c, from, now, front); from = now - 5_000L; away = if (front == on) 0 else away + 1 }
        if (away >= 2) { leave(); return }
        KuroSit.look(c, now, lit && front == on); size = KuroSit.size
        main.postDelayed(this, 1_000L)
    } }
}
class VideoTestActivity : android.app.Activity() { companion object { fun intent(c: Context) = Intent(c, VideoTestActivity::class.java) } }
object Steps { val changed = kotlinx.coroutines.flow.MutableStateFlow(0); fun can(c: Context) = false; fun on(c: Context) = false; fun all(c: Context) = emptyMap<java.time.LocalDate, Int>(); fun set(c: Context, on: Boolean) {}; fun refresh(c: Context) {}; fun hourly(c: Context) {} }
object Weather { fun town(c: Context) = ""; fun now(c: Context, t: Long): String? = null; fun choose(c: Context, v: String, say: (String) -> Unit) {}; fun here(c: Context, say: (String) -> Unit = {}) {} }
class VideoWatch

