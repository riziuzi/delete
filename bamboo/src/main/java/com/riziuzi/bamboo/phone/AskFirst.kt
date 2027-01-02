package com.riziuzi.bamboo.phone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.riziuzi.bamboo.desk.CheckPhoto
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.morning.Place
import com.riziuzi.bamboo.ui.AskFirstActivity
import com.riziuzi.bamboo.ui.FloatHelper
import com.riziuzi.bamboo.ui.Trip
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.launch

/**
 * Something that Bamboo uses only after a yes. [text] says what happens with it, before Android asks; [later] is what is
 * different after "Not now". [trip]: the switch lies in the phone's settings; without one, Android asks on the screen.
 */
enum class What(val title: String, val text: List<String>, val later: String, val trip: Trip? = null, val backup: Boolean = false) {
    MIC("Answer check-ins by voice?", listOf(
        "At each check-in time, Bamboo opens by itself, also on a locked phone, and listens for about {s} seconds. It turns your words into text on this phone and keeps only the text.",
        "If you switch on reading aloud, it also listens on that morning page.",
    ), "You type your check-ins."),
    CAMERA("Count push-ups with the camera?", listOf(
        "The camera counts your push-ups when the alarm rings. The pictures are checked on this phone and not kept.",
        "If you switch on Morning photo, Bamboo keeps one photo of you each morning on this phone.",
    ), "You count by touching the screen."),
    PHOTO("Photo at check-ins", listOf(
        "With this on, Bamboo takes one photo with the front camera each time a check-in opens. It shows whether you are at your desk.",
        "The photo stays on this phone and is not uploaded. For a clear photo, stand the phone so that it faces you.",
        "You can switch this off at any time in Settings, under Photo at check-ins.",
    ), "Check-ins work without a photo."),
    USAGE("Let Bamboo see which app is open?", listOf(
        "While a study block or your sleep runs, Bamboo sees which app is open, to cover the ones you block.",
        "To show what pulls you away, it also keeps the names of the apps you opened in your last 40 blocks, when you picked up the phone, and whether a message had just come. It doesn’t read messages. We never receive any of this.",
    ), "Apps are not blocked.", Trip.USAGE, backup = true),
    KURO("Let Kuro come when a video app opens?", listOf(
        "While Kuro is on, Bamboo checks which app is open, also when you are not using Bamboo, but only while the screen is on. When you open Instagram, YouTube, TikTok, Facebook or Snapchat, Kuro sits on top and shows your minutes. All time in these apps counts, chats too. After 16 minutes Kuro covers the screen and suggests a break.",
        "Bamboo keeps only the minutes of each day, for 60 days, on this phone. A notification shows that Kuro is on, and you can stop it there.",
    ), "Kuro comes only when you open a video app from Kuro’s page.", Trip.USAGE, backup = true),
    POP_UP("Let Bamboo open by itself?", listOf(
        "Bamboo opens your check-ins and covers a blocked app with its own page. With Kuro on, the counter sits on top of the video.",
        "The page only covers the other app and can’t read it.",
    ), "You open check-ins from the notification. Apps are not covered.", Trip.POP_UP),
    LOCK_SCREEN("Open on a locked phone?", listOf("Your alarm and your check-ins open over the lock screen."), "They come as a notification.", Trip.LOCK_SCREEN),
    DND("Silence the phone while you study?", listOf("Bamboo switches Do Not Disturb on when a block starts and off when it ends. Your own exceptions stay, and alarms still ring."), "Notifications are not silenced.", Trip.DND),
    STEPS("Count your steps?", listOf("Bamboo reads the phone’s step counter about once an hour and keeps the last 14 days on this phone, to show your steps."), "No steps are shown.", backup = true),
    PLACE("Ask when you sleep somewhere else?", listOf(
        "In the evening, while Bamboo is open, it compares your rough place with where you usually sleep, and asks whether the alarm should ring there.",
        "The places of your last 21 evenings stay on this phone.",
    ), "The question doesn’t come.", backup = true),
    WEATHER("Show the weather where you are?", listOf("Bamboo sends your rough place, rounded to about ten kilometres, to the weather service Open-Meteo, and receives the weather."), "You can type a town instead."),
    NOTIFICATIONS("Show timer and check-ins?", listOf("Bamboo shows the running timer, check-ins, your alarm and the reminders you choose."), "You see the timer only inside Bamboo.", Trip.NOTIFICATIONS),
}

/**
 * Before every question of Android, and before every way into the phone's settings, stands a page of Bamboo that says what
 * will be read, when, and where it stays. Only "Agree" goes on. "Not now" and going back are both a no.
 */
object AskFirst {
    const val WHAT = "what"

    /** What was refused last, for the page that asked (it then shows the way on without it). */
    @Volatile var refused: What? = null
    private const val BACKUP = "If you use Android’s backup, a copy lies in your own Google account."

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("askfirst", Context.MODE_PRIVATE)

    /** "Agree" was tapped on this page before. */
    fun agreed(ctx: Context, what: What) = prefs(ctx).getBoolean(what.name, false)

    fun text(ctx: Context, what: What): List<String> =
        what.text.map { it.replace("{s}", "${FocusTiming.listenMs(ctx) / 1000}") } + listOfNotNull(BACKUP.takeIf { what.backup })

    /** Android's name for what it asks on the screen; null where the switch lies in the phone's settings. */
    fun permission(what: What): String? = when (what) {
        What.MIC -> Manifest.permission.RECORD_AUDIO
        What.CAMERA, What.PHOTO -> Manifest.permission.CAMERA
        What.STEPS -> if (Build.VERSION.SDK_INT >= 29) Manifest.permission.ACTIVITY_RECOGNITION else null
        What.PLACE, What.WEATHER -> Manifest.permission.ACCESS_COARSE_LOCATION
        What.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
        else -> null
    }

    fun has(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** Opens the explanation. Android's own question or page comes only after it. */
    fun go(ctx: Context, what: What) {
        VoiceLog.add("ask:${what.name}")
        ctx.startActivity(Intent(ctx, AskFirstActivity::class.java).putExtra(WHAT, what.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** What still has to be asked on the screen after "Agree"; null: nothing, and [done] can follow at once. */
    fun question(ctx: Context, what: What): String? = permission(what)?.takeIf { !has(ctx, it) }

    /** "Agree" was tapped. */
    fun agree(ctx: Context, what: What) = prefs(ctx).edit().putBoolean(what.name, true).apply()

    /** Android's question is answered ([ok]), or nothing had to be asked: the switch follows, or the phone's settings open. */
    fun done(ctx: Context, what: What, ok: Boolean) {
        when (what) {
            What.PHOTO -> CheckPhoto.setWanted(ctx, ok)
            What.STEPS -> if (ok) Steps.set(ctx, true) else Steps.changed.value++
            What.PLACE -> { Choices.set(ctx, "place", ok); if (ok) Choices.setText(ctx, "placeday", ""); Place.changed.value++ }
            What.WEATHER -> { if (ok) CheckIns.scope.launch { Weather.here(ctx) }; Place.changed.value++ }
            What.KURO -> { Choices.set(ctx, "videos", true); Choices.setText(ctx, "videosquiet", ""); if (!AppGuard.allowed(ctx)) FloatHelper.go(ctx, Trip.USAGE) else KuroWatch.ensure(ctx) }
            // On the screen it was answered already; only where the whole app is switched off in the phone's settings a page is needed.
            What.NOTIFICATIONS -> if (ok && !ctx.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) FloatHelper.go(ctx, Trip.NOTIFICATIONS)
            else -> what.trip?.let { FloatHelper.go(ctx, it) }
        }
    }

    /** Android does not show its question any more: the way through the phone's settings. */
    fun settings(ctx: Context, what: What) = when (what) {
        What.MIC -> FloatHelper.go(ctx, Trip.MIC)
        What.CAMERA, What.PHOTO -> FloatHelper.go(ctx, Trip.CAMERA)
        What.NOTIFICATIONS -> FloatHelper.go(ctx, Trip.NOTIFICATIONS)
        else -> Unit
    }
}
