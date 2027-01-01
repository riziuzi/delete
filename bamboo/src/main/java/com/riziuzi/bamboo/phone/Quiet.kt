package com.riziuzi.bamboo.phone

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.NotificationManager.INTERRUPTION_FILTER_ALL
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import androidx.annotation.RequiresApi
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Do Not Disturb during a study block, and in the night. Kuro switches it on when the block begins, off in a pause, and
 * off at its end; in the night it is on from bedtime until the alarm rings, or until the night ends. Each has its own rule.
 *
 * From Android 10 on this is a rule of Bamboo's own: what the student has set for Do Not Disturb stays as it is, and so
 * does a Do Not Disturb that was on before. Alarms, the focus sound and Bamboo's own check-ins get through; calls and
 * messages follow the exceptions that the student has chosen in the phone's settings.
 */
object Quiet {
    private const val ON = "on"
    private const val BEFORE = "before"
    private const val RULE = "rule"
    private const val PLAIN = "plain"

    /** A phone that takes no notice of the rule gets the plain switch instead, after this long. */
    private const val LOOK_MS = 1_500L

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("quiet", Context.MODE_PRIVATE)
    /** The night keeps its own notes beside those of the study block: one may end while the other goes on. */
    private fun key(k: String, night: Boolean) = if (night) "$k.night" else k
    private fun nm(ctx: Context): NotificationManager = ctx.getSystemService(NotificationManager::class.java)

    /** The switch in Settings: on from the start. */
    fun wanted(ctx: Context) = Choices.on(ctx, "dnd")

    /** Android lets Bamboo change Do Not Disturb. */
    fun allowed(ctx: Context): Boolean = runCatching { nm(ctx).isNotificationPolicyAccessGranted }.getOrDefault(false)

    /** Switched on by Bamboo, and really on. */
    fun on(ctx: Context): Boolean = owner(ctx) != null && filter(ctx) > INTERRUPTION_FILTER_ALL

    /** Who has switched it on: false a study block, true the night, null nobody. */
    private fun owner(ctx: Context): Boolean? = listOf(false, true).firstOrNull { prefs(ctx).getBoolean(key(ON, it), false) }

    private fun filter(ctx: Context) = runCatching { nm(ctx).currentInterruptionFilter }.getOrDefault(INTERRUPTION_FILTER_ALL)

    /** Silent because the student wants it so, and not only because of the block: then Bamboo's own small sounds are silent too. */
    fun silent(ctx: Context): Boolean = filter(ctx) > INTERRUPTION_FILTER_ALL && owner(ctx)?.let { prefs(ctx).getInt(key(BEFORE, it), INTERRUPTION_FILTER_ALL) <= INTERRUPTION_FILTER_ALL } != true

    /** Asked for once in this process: whoever switches Do Not Disturb off by hand during a block keeps it off. */
    private val asked = java.util.Collections.synchronizedSet(HashSet<Boolean>())

    /** What runs now and would be quiet, if Android allowed it: false a study block, true the night. */
    private val missing = java.util.Collections.synchronizedSet(HashSet<Boolean>())

    /** Bamboo is opened again, perhaps with the permission that was missing: then it is quiet now, not only at the next check-in. */
    fun look(ctx: Context) { if (missing.isNotEmpty() && allowed(ctx)) missing.toList().forEach { missing.remove(it); start(ctx, it) } }

    /** A block (or the night) begins or goes on. Does nothing without the permission, or with the switch off. */
    fun start(ctx: Context, night: Boolean = false) {
        val app = ctx.applicationContext
        if (!wanted(app)) { stop(app, night); return }
        if (!allowed(app)) { missing.add(night); return }
        val p = prefs(app)
        val on = key(ON, night)
        if (!asked.add(night) && p.getBoolean(on, false)) return
        // Already on for the other one: then what was before that counts.
        val before = owner(app)?.takeIf { it != night }?.let { p.getInt(key(BEFORE, it), INTERRUPTION_FILTER_ALL) } ?: filter(app)
        if (!p.getBoolean(on, false)) p.edit().putBoolean(on, true).putInt(key(BEFORE, night), before).putBoolean(key(PLAIN, night), false).apply()
        if (Build.VERSION.SDK_INT < 29) { plain(app, night); return }
        val id = rule(app, night)
        // Switched off for Bamboo in the phone's own settings: that is the student's word.
        if (id != null && nm(app).getAutomaticZenRule(id)?.isEnabled == false) { p.edit().putBoolean(on, false).apply(); VoiceLog.add("quiet:rule-off"); return }
        if (id == null || runCatching { nm(app).setAutomaticZenRuleState(id, state(app, true, night)) }.isFailure) { plain(app, night); return }
        VoiceLog.add("quiet:on")
        CheckIns.scope.launch {
            delay(LOOK_MS)
            if (p.getBoolean(on, false) && filter(app) <= INTERRUPTION_FILTER_ALL) plain(app, night)
        }
    }

    /** A pause, or the end of the block (or of the night). */
    fun stop(ctx: Context, night: Boolean = false) {
        missing.remove(night)
        val app = ctx.applicationContext
        val p = prefs(app)
        if (!p.getBoolean(key(ON, night), false)) return
        p.edit().putBoolean(key(ON, night), false).apply()
        if (Build.VERSION.SDK_INT >= 29) p.getString(key(RULE, night), null)?.let { id -> runCatching { nm(app).setAutomaticZenRuleState(id, state(app, false, night)) } }
        if (p.getBoolean(key(PLAIN, night), false) && owner(app) == null && filter(app) == INTERRUPTION_FILTER_PRIORITY) runCatching { nm(app).setInterruptionFilter(INTERRUPTION_FILTER_ALL) }
        VoiceLog.add("quiet:off")
    }

    /** The one switch of the whole phone. Left alone when the student had it on before the block. */
    private fun plain(ctx: Context, night: Boolean) {
        val p = prefs(ctx)
        if (p.getInt(key(BEFORE, night), INTERRUPTION_FILTER_ALL) > INTERRUPTION_FILTER_ALL) return
        val done = runCatching { nm(ctx).setInterruptionFilter(INTERRUPTION_FILTER_PRIORITY) }.isSuccess
        p.edit().putBoolean(key(PLAIN, night), done).apply()
        VoiceLog.add("quiet:plain:$done")
    }

    private fun uri(ctx: Context, night: Boolean): Uri = Uri.Builder().scheme(Condition.SCHEME).authority(ctx.packageName).appendPath(if (night) "night" else "study").build()

    @RequiresApi(29)
    private fun state(ctx: Context, on: Boolean, night: Boolean) = Condition(uri(ctx, night), if (!on) "" else if (night) "Night sleep" else "Study block", if (on) Condition.STATE_TRUE else Condition.STATE_FALSE)

    /** Bamboo's own rule: made once, and made again if somebody deleted it. */
    @RequiresApi(29)
    private fun rule(ctx: Context, night: Boolean): String? {
        val p = prefs(ctx)
        p.getString(key(RULE, night), null)?.let { id -> if (runCatching { nm(ctx).getAutomaticZenRule(id) }.getOrNull() != null) return id }
        val policy = ZenPolicy.Builder().allowAlarms(true).allowMedia(true).allowSystem(false).allowReminders(false).allowEvents(false)
            .showPeeking(false).showFullScreenIntent(false).showLights(false).showInAmbientDisplay(false).build()
        return runCatching {
            nm(ctx).addAutomaticZenRule(AutomaticZenRule(if (night) "Night sleep" else "Study blocks", null, ComponentName(ctx, MainActivity::class.java), uri(ctx, night), policy, INTERRUPTION_FILTER_PRIORITY, true))
        }.onFailure { VoiceLog.add("quiet:no-rule:${it.javaClass.simpleName}") }.getOrNull()?.also { p.edit().putString(key(RULE, night), it).apply() }
    }
}
