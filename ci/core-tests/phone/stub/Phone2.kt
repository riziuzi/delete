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
object KuroOverlay { fun leave() {}; fun sitMinutes(c: Context, p: String) {}; fun stoppedAt(c: Context) = 0; fun start(c: Context) {} }
class VideoTestActivity : android.app.Activity() { companion object { fun intent(c: Context) = Intent(c, VideoTestActivity::class.java) } }
object Steps { fun can(c: Context) = false; fun on(c: Context) = false; fun all(c: Context) = emptyMap<java.time.LocalDate, Int>(); fun set(c: Context, on: Boolean) {}; fun refresh(c: Context) {}; fun hourly(c: Context) {} }
object Weather { fun town(c: Context) = ""; fun now(c: Context, t: Long): String? = null; fun choose(c: Context, v: String, say: (String) -> Unit) {}; fun here(c: Context, say: (String) -> Unit) {} }
class VideoWatch

