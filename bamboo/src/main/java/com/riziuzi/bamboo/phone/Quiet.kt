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
 * Do Not Disturb during a study block. Kuro switches it on when the block begins, off in a pause, and off at its end.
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
    private fun nm(ctx: Context): NotificationManager = ctx.getSystemService(NotificationManager::class.java)

    /** The switch in Settings: on from the start. */
    fun wanted(ctx: Context) = Choices.on(ctx, "dnd")

    /** Android lets Bamboo change Do Not Disturb. */
    fun allowed(ctx: Context): Boolean = runCatching { nm(ctx).isNotificationPolicyAccessGranted }.getOrDefault(false)

    /** Switched on by Bamboo, and really on. */
    fun on(ctx: Context): Boolean = prefs(ctx).getBoolean(ON, false) && filter(ctx) > INTERRUPTION_FILTER_ALL

    private fun filter(ctx: Context) = runCatching { nm(ctx).currentInterruptionFilter }.getOrDefault(INTERRUPTION_FILTER_ALL)

    /** Silent because the student wants it so, and not only because of the block: then Bamboo's own small sounds are silent too. */
    fun silent(ctx: Context): Boolean = filter(ctx) > INTERRUPTION_FILTER_ALL && !(prefs(ctx).getBoolean(ON, false) && prefs(ctx).getInt(BEFORE, INTERRUPTION_FILTER_ALL) <= INTERRUPTION_FILTER_ALL)

    /** Asked for once in this process: whoever switches Do Not Disturb off by hand during a block keeps it off. */
    @Volatile private var asked = false

    /** A block begins or goes on. Does nothing without the permission, or with the switch off. */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        if (!wanted(app)) { stop(app); return }
        if (!allowed(app)) return
        val p = prefs(app)
        if (asked && p.getBoolean(ON, false)) return
        asked = true
        if (!p.getBoolean(ON, false)) p.edit().putBoolean(ON, true).putInt(BEFORE, filter(app)).putBoolean(PLAIN, false).apply()
        if (Build.VERSION.SDK_INT < 29) { plain(app); return }
        val id = rule(app)
        // Switched off for Bamboo in the phone's own settings: that is the student's word.
        if (id != null && nm(app).getAutomaticZenRule(id)?.isEnabled == false) { p.edit().putBoolean(ON, false).apply(); VoiceLog.add("quiet:rule-off"); return }
        if (id == null || runCatching { nm(app).setAutomaticZenRuleState(id, state(app, true)) }.isFailure) { plain(app); return }
        VoiceLog.add("quiet:on")
        CheckIns.scope.launch {
            delay(LOOK_MS)
            if (p.getBoolean(ON, false) && filter(app) <= INTERRUPTION_FILTER_ALL) plain(app)
        }
    }

    /** A pause, or the end of the block. */
    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        val p = prefs(app)
        if (!p.getBoolean(ON, false)) return
        p.edit().putBoolean(ON, false).apply()
        if (Build.VERSION.SDK_INT >= 29) p.getString(RULE, null)?.let { id -> runCatching { nm(app).setAutomaticZenRuleState(id, state(app, false)) } }
        if (p.getBoolean(PLAIN, false) && filter(app) == INTERRUPTION_FILTER_PRIORITY) runCatching { nm(app).setInterruptionFilter(INTERRUPTION_FILTER_ALL) }
        VoiceLog.add("quiet:off")
    }

    /** The one switch of the whole phone. Left alone when the student had it on before the block. */
    private fun plain(ctx: Context) {
        val p = prefs(ctx)
        if (p.getInt(BEFORE, INTERRUPTION_FILTER_ALL) > INTERRUPTION_FILTER_ALL) return
        val done = runCatching { nm(ctx).setInterruptionFilter(INTERRUPTION_FILTER_PRIORITY) }.isSuccess
        p.edit().putBoolean(PLAIN, done).apply()
        VoiceLog.add("quiet:plain:$done")
    }

    private fun uri(ctx: Context): Uri = Uri.Builder().scheme(Condition.SCHEME).authority(ctx.packageName).appendPath("study").build()

    @RequiresApi(29)
    private fun state(ctx: Context, on: Boolean) = Condition(uri(ctx), if (on) "Study block" else "", if (on) Condition.STATE_TRUE else Condition.STATE_FALSE)

    /** Bamboo's own rule: made once, and made again if somebody deleted it. */
    @RequiresApi(29)
    private fun rule(ctx: Context): String? {
        val p = prefs(ctx)
        p.getString(RULE, null)?.let { id -> if (runCatching { nm(ctx).getAutomaticZenRule(id) }.getOrNull() != null) return id }
        val policy = ZenPolicy.Builder().allowAlarms(true).allowMedia(true).allowSystem(false).allowReminders(false).allowEvents(false)
            .showPeeking(false).showFullScreenIntent(false).showLights(false).showInAmbientDisplay(false).build()
        return runCatching {
            nm(ctx).addAutomaticZenRule(AutomaticZenRule("Study blocks", null, ComponentName(ctx, MainActivity::class.java), uri(ctx), policy, INTERRUPTION_FILTER_PRIORITY, true))
        }.onFailure { VoiceLog.add("quiet:no-rule:${it.javaClass.simpleName}") }.getOrNull()?.also { p.edit().putString(RULE, it).apply() }
    }
}
