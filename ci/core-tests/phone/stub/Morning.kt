@file:Suppress("UNUSED_PARAMETER", "unused")
package com.riziuzi.bamboo.morning

import android.content.Context
import android.content.Intent
import fake.Phone

enum class SoftSet { MINE, RIVER, OCEAN, DAWN; companion object { fun of(s: String) = entries.firstOrNull { it.name == s } ?: MINE } }
class SoftMusic(c: Context, set: SoftSet, step: Int) {
    var playing = false; var call = false; var calmer = 0
    fun start(w: () -> Double) { playing = true; Phone.log("music:on") }
    fun softer(): Int { if (calmer < 4) calmer++; return calmer }
    fun stop(ms: Long = 0) { if (playing) { playing = false; Phone.log("music:off") } }
    fun release() = stop()
}
object SoftTaste { fun play(c: Context, s: SoftSet, v: Int) {}; fun stop() {} }
class SoftWakeActivity : android.app.Activity() { companion object { fun intent(c: Context) = Intent(c, SoftWakeActivity::class.java); fun root(i: Intent?) = false } }
class AskPlaceActivity : android.app.Activity() { companion object { fun intent(c: Context, weather: Boolean = false) = Intent(c, AskPlaceActivity::class.java) } }
object Place { fun allowed(c: Context) = true; fun look(c: Context) {}; fun choose(c: Context, quiet: Boolean) {}; fun state(c: Context): Any? = null; fun asks(c: Context) = false; fun say(c: Context) = ""; fun on(c: Context) = false; fun away(c: Context) = false }
