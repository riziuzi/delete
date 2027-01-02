package com.riziuzi.bamboo.web

import android.content.Context

/** The choices that came with the new screens (the older ones stay where they were: sounds, look, push-ups, voice). */
object Choices {
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("choices", Context.MODE_PRIVATE)

    /** On or off, by name: aloud, block, blocksleep, nplan, nend, nworld, nday, pan, sfx. All start on, except asking aloud: the
     * check-in opens with its bowl and listens at once, as it always did. */
    fun on(ctx: Context, key: String): Boolean = if (key == "tests" && store(ctx)) false else prefs(ctx).getBoolean(key, key !in OFF_AT_FIRST)

    /** The build for the Play Store: nothing in it is there only to try things out. */
    fun store(ctx: Context): Boolean = ctx.resources.getBoolean(com.riziuzi.bamboo.R.bool.store_build)

    /** Everything a person switches on by themselves: nothing here begins without being asked for. */
    private val OFF_AT_FIRST = setOf("aloud", "offalarm", "game", "videos", "weather", "place", "nboth", "steps", "voicefree", "tests")
    fun set(ctx: Context, key: String, on: Boolean) = prefs(ctx).edit().putBoolean(key, on).apply()

    fun flag(ctx: Context, key: String): Boolean = prefs(ctx).getBoolean("is:$key", false)
    fun setFlag(ctx: Context, key: String, on: Boolean) = prefs(ctx).edit().putBoolean("is:$key", on).apply()

    fun text(ctx: Context, key: String, otherwise: String = ""): String = prefs(ctx).getString("t:$key", null) ?: otherwise
    fun setText(ctx: Context, key: String, v: String) = prefs(ctx).edit().putString("t:$key", v).apply()

    fun int(ctx: Context, key: String, otherwise: Int): Int = prefs(ctx).getInt("n:$key", otherwise)
    fun setInt(ctx: Context, key: String, v: Int) = prefs(ctx).edit().putInt("n:$key", v).apply()

    fun time(ctx: Context, key: String): Long = prefs(ctx).getLong("at:$key", 0L)
    fun setTime(ctx: Context, key: String, v: Long) = prefs(ctx).edit().putLong("at:$key", v).apply()

    /** Once, with build 99: the red Test buttons are hidden, also where the switch had been used before. Later it stays as it is set. */
    fun hideTests(ctx: Context) { if (!flag(ctx, "tests99")) { setFlag(ctx, "tests99", true); set(ctx, "tests", false) } }

    /** Whether the friends are shown at all (one switch removes them everywhere). */
    fun friends(ctx: Context) = on(ctx, "pan")
}
