package tests

import com.riziuzi.bamboo.desk.CheckPhoto
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.phone.AskFirst
import com.riziuzi.bamboo.phone.KuroOverlay
import com.riziuzi.bamboo.phone.KuroSit
import com.riziuzi.bamboo.phone.KuroWatch
import com.riziuzi.bamboo.phone.Quiet
import com.riziuzi.bamboo.phone.Videos
import com.riziuzi.bamboo.phone.What
import com.riziuzi.bamboo.focus.Notifications
import fake.Clock
import fake.Phone

private const val INSTA = "com.instagram.android"
private const val HOME = "com.android.launcher"
private const val CAMERA = "android.permission.CAMERA"
private fun Day.cam() = state().getJSONObject("set").let { it.opt("cam") == true || it.opt("cam") == 1 }
/** A block from 09:00 with a check-in every 30 minutes, and the photo switch on. */
private fun Day.photos(until: String = "10:00") { phone("08:50"); act("set", "k" to "cam", "v" to 1); agree(What.PHOTO); plan(study("Maths", "09:00", until)) }
private val Day.kept get() = DeskPhotos.all(app)
private fun Day.watched() = (Videos.all(app)[Clock.date()]?.ms ?: 0L) / 1000
private val watcher get() = Phone.services.containsKey(KuroWatch::class.java)

/** What Bamboo may use: it explains first, goes on without it, and uses it only for what it said. */
fun askingCases() = area("Permissions, photo, Kuro") {
    case("R-02", "Each permission refused, one after the other: a block still runs, asks and ends, and one line says what is missing") {
        class Row(val what: What, val off: () -> Unit, val look: () -> Unit = {})
        listOf(
            Row(What.USAGE, { Phone.usageAccess = false }) { Phone.unlock(); use(INSTA); seconds(5); same(0, page("HoldActivity").size, "covered without the permission") },
            Row(What.POP_UP, { Phone.overlay = false }),
            Row(What.NOTIFICATIONS, { Phone.notesAllowed = false; Phone.denied += "android.permission.POST_NOTIFICATIONS" }),
            Row(What.LOCK_SCREEN, { Phone.fullScreen = false }),
            Row(What.DND, { Phone.notes.isNotificationPolicyAccessGranted = false }) { yes(!Quiet.on(app)) { "Do Not Disturb without the permission" } },
            Row(What.MIC, { Phone.denied += "android.permission.RECORD_AUDIO"; fake.Setup.typesOnly = true }),
            Row(What.CAMERA, { Phone.denied += CAMERA }),
            Row(What.PHOTO, { Phone.denied += CAMERA }),
            Row(What.STEPS, { Phone.denied += "android.permission.ACTIVITY_RECOGNITION" }),
            Row(What.PLACE, { Phone.denied += "android.permission.ACCESS_COARSE_LOCATION" }),
        ).forEach { r ->
            val n = r.what.name
            phone("08:50"); r.off(); plan(study("Maths", "09:00", "09:30")); go("09:02")
            yes(running != null) { "$n: the block did not begin" }; r.look()
            go("09:30"); asked(); yes(!photo()) { "$n: a photo without a yes" }; say("maths")
            same("COMPLETED", runOf("Maths")?.status, n); same(30, runOf("Maths")!!.kept, "$n minutes")
            state()
            yes(r.what.later.isNotBlank() && '\n' !in r.what.later && r.what.later.length < 75) { "$n: no short line" }
        }
    }
    case("R-03", "The explanation stands on the screen before Android's own question or switch; Not now asks nothing") {
        phone("10:00"); openBamboo()
        fun way(what: What, settings: String?, go: () -> Unit) {
            val from = Clock.ms; go(); yes(Phone.said("settings:", from).isEmpty()) { "${what.name}: the phone's settings came first" }
            agree(what, ok = false); yes(Phone.said("settings:", from).isEmpty() && !AskFirst.agreed(app, what)) { "${what.name}: Not now went on" }
            go(); agree(what)
            if (settings != null) yes(Phone.said("settings:$settings", from).isNotEmpty()) { "${what.name}: Agree did not lead to the switch" }
            yes(AskFirst.text(app, what).all { it.isNotBlank() && "{" !in it }) { "${what.name}: text" }; seconds(5)
        }
        Phone.usageAccess = false
        way(What.USAGE, "USAGE") { act("open", "w" to "usage") }
        way(What.POP_UP, "POP_UP") { act("open", "w" to "overlay") }
        way(What.DND, "DND") { act("open", "w" to "dnd") }
        way(What.KURO, "USAGE") { act("open", "w" to "kurousage") }
        Phone.denied += listOf(CAMERA, "android.permission.ACCESS_COARSE_LOCATION")
        way(What.PHOTO, null) { act("set", "k" to "cam", "v" to 1) }
        way(What.PLACE, null) { act("set", "k" to "place", "v" to 1) }
        // The microphone and the camera of the push-ups are asked on their own pages: AskFirstTest.
    }

    // ------------------------------------------------------------ the photo at check-ins
    case("D-10", "The photo switch goes on only after Agree, also if the camera was allowed earlier, and also if the older desk camera was on") {
        phone("10:00"); app.getSharedPreferences("desk", 0).edit().putBoolean("wanted", true).apply()
        yes(!cam()) { "on from the older switch, without Agree" }
        act("set", "k" to "cam", "v" to 1); yes(!cam()) { "on before Agree" }; agree(What.PHOTO, ok = false); yes(!cam()) { "on after Not now" }
        act("set", "k" to "cam", "v" to 1); agree(What.PHOTO); yes(cam()) { "off after Agree" }
        act("set", "k" to "cam", "v" to 0); yes(!cam()) { "still on" }
        Phone.denied += CAMERA; act("set", "k" to "cam", "v" to 1); agree(What.PHOTO, then = false); yes(!cam()) { "on although Android said no" }
    }
    case("D-11", "One photo for each check-in, and never at another time: page open, opened twice, answered in the notification, camera refused, camera fails, switch off, photo later than the answer") {
        var coins: Int? = null
        fun row(name: String, want: Int, set: () -> Unit = {}, ask: () -> Unit) {
            photos(); set(); go("09:29"); yes(Phone.said("camera").isEmpty()) { "$name: the camera before the check-in" }; go("09:30"); asked()
            ask(); if (asking) say("maths")
            same(want, kept.size, "$name: photos"); val s = db.sessions.values.single { it.blockId == runOf("Maths")!!.clientEventId }
            same(30, s.minutes, "$name: minutes"); if (coins == null) coins = s.coinsAwarded; same(coins, s.coinsAwarded, "$name: coins")
            if (want == 1) { same(0, kept[0].index, name); same(at(Day.MON, "09:30"), kept[0].timeMs, "$name: time") }
        }
        row("page open", 1) { yes(photo()) }
        row("opened twice", 1) { yes(photo()); yes(!photo()) { "a second photo" } }
        row("answered in the notification", 0) { say("maths") }
        row("camera refused", 0, { Phone.denied += CAMERA }) { yes(!photo()) }
        row("camera fails once", 1) { yes(photo(null)); yes(photo()) }
        row("switch off", 0, { act("set", "k" to "cam", "v" to 0) }) { yes(!photo()) }
        row("later than the answer", 1) {
            val a = db.act!!; yes(CheckPhoto.begin(app, a.blockId, a.sessionIndex)); say("maths")
            run { CheckPhoto.taken(app, a.blockId, a.sessionIndex, a.sessionEndsAtUtc, "yes", android.graphics.Bitmap(), null) }
            yes(db.sessions.values.single { it.blockId == a.blockId }.cameraVerified) { "not seen" }
        }
        row("nobody in the picture", 1) { yes(photo("no")) }
    }
    case("D-12", "A photo belongs to its own check-in, a cancelled check-in takes its photo along, and Delete removes it everywhere") {
        photos("11:00"); go("09:30"); asked(); photo("yes"); say("maths"); go("10:00"); asked(); wait(2); photo("no"); say("maths")
        val id = running!!.clientEventId
        same("yes", DeskPhotos.of(app, id, 0)?.result); same("no", DeskPhotos.of(app, id, 1)?.result)
        same(0, DeskPhotos.beside(kept, id, 0, at(Day.MON, "09:00"), at(Day.MON, "09:30"))?.index, "beside the first part"); same(1, DeskPhotos.beside(kept, id, 1, at(Day.MON, "09:30"), at(Day.MON, "10:00"))?.index, "beside the second part")
        same(null, DeskPhotos.beside(kept, id, 2, at(Day.MON, "10:00"), at(Day.MON, "10:30")), "beside a part without a photo")
        go("10:30"); asked(); photo(); cancelCheckIn(); same(2, kept.size, "after the cancelled one")
        // Delete: the record, the file, and nothing of the study time.
        val before = db.sessions.values.sumOf { it.coinsAwarded } to db.sessions.values.sumOf { it.minutes }
        val p = DeskPhotos.of(app, id, 0)!!; yes(p.file!!.exists()); DeskPhotos.delete(app, p)
        yes(!p.file!!.exists() && DeskPhotos.of(app, id, 0) == null && DeskPhotos.of(app, id, 1) != null) { "the deleted one, or another" }
        DeskPhotos.deleteAll(app); same(0, kept.size, "after Delete all")
        same(before, db.sessions.values.sumOf { it.coinsAwarded } to db.sessions.values.sumOf { it.minutes }, "minutes and coins")
        // Cancelled while the photo is being taken: it is not kept.
        photos(); go("09:30"); asked(); val a = db.act!!; yes(CheckPhoto.begin(app, a.blockId, a.sessionIndex)); cancelCheckIn()
        run { CheckPhoto.taken(app, a.blockId, a.sessionIndex, a.sessionEndsAtUtc, "yes", android.graphics.Bitmap(), null) }; same(0, kept.size, "taken after Cancel")
    }

    // ------------------------------------------------------------ Kuro and the video apps
    case("U-01", "Kuro comes when Instagram opens from the home screen, counts only what is looked at, and stops with the switch") {
        phone("10:00"); openBamboo(); act("videos", "on" to 1); agree(What.KURO, ok = false); leaveBamboo(HOME); use(INSTA); seconds(5); yes(!KuroOverlay.showing() && !watcher) { "he came without Agree" }
        openBamboo(); kuro(); yes(watcher); leaveBamboo(HOME); wait(1); yes(!KuroOverlay.showing()) { "on the home screen" }
        use("com.whatsapp"); seconds(6); yes(!KuroOverlay.showing()) { "on another app" }
        use(INSTA); seconds(3); yes(KuroOverlay.showing()) { "he did not come" }; val a = watched(); wait(5); yes(watched() - a in 295..305) { "5 minutes were ${watched() - a} s" }
        yes(KuroOverlay.size in 10..13) { "size ${KuroOverlay.size} after five minutes" }
        // In the pocket nothing counts.
        val b = watched(); Phone.lock(); wait(20); yes(watched() - b <= 3) { "${watched() - b} s with a dark screen" }; Phone.unlock(); wait(1); yes(watched() - b in 55..64) { "after it: ${watched() - b} s" }
        use(HOME); seconds(5); yes(!KuroOverlay.showing()) { "still there on the home screen" }; val c = watched(); wait(3); same(c, watched(), "counted on the home screen")
        openBamboo(); act("videos", "on" to 0); leaveBamboo(HOME); use(INSTA); seconds(8); yes(!KuroOverlay.showing() && !watcher) { "he came although he is off" }; yes(KuroWatch.ID !in Phone.notes.showing) { "his note stayed" }
        // "Stop counting for today" ends at midnight.
        openBamboo(); act("videos", "on" to 1); seconds(1); KuroWatch.quiet(app); seconds(2); yes(!watcher) { "still looking" }; putDown(); go("00:01"); yes(watcher) { "not back after midnight" }
    }
    case("U-03", "Kuro comes by himself on each of the five video apps, goes with from one to the next, and the minutes of all of them are one number") {
        phone("10:00"); openBamboo(); kuro(); leaveBamboo(HOME); wait(1)
        val five = listOf(INSTA, "com.google.android.youtube", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.facebook.katana", "com.snapchat.android"); val a = watched()
        for (p in five) { use(p); seconds(5); yes(KuroOverlay.showing()) { "he did not come on $p" }; same(p, KuroOverlay.on); wait(2); use(HOME); seconds(5); yes(!KuroOverlay.showing()) { "he stayed after $p" } }
        yes(watched() - a in 720..780) { "six times two minutes were ${watched() - a} s" }
        // Straight from one video app into the next: he leaves the first and sits on the second.
        use(INSTA); wait(3); use("com.google.android.youtube"); seconds(8); yes(KuroOverlay.showing()) { "he did not go along" }; same("com.google.android.youtube", KuroOverlay.on)
        // A browser, a messenger and a music app are none of them.
        for (p in listOf("com.android.chrome", "com.whatsapp", "com.google.android.apps.youtube.music", "com.instagram.barcelona")) { use(p); seconds(6); yes(!KuroOverlay.showing()) { "he came on $p" } }
    }
    case("U-04", "After 16 minutes Kuro is as large as after 40 videos, and the closing page says 16 min, not 40") {
        phone("10:00"); openBamboo(); kuro(); leaveBamboo(HOME); use("com.google.android.youtube"); wait(15); yes(KuroSit.size < 40) { "covered too early: ${KuroSit.size}" }
        wait(2); yes(KuroSit.size >= 40) { "not covered after 16 minutes: ${KuroSit.size}" }; val m = KuroSit.minutes; yes(m in 16..17) { "$m minutes" }
        same("$m min", KuroSit.told(true, KuroSit.size)); same("40", KuroSit.told(false, 40))
    }
    case("U-02", "Kuro and a study block: the app is covered once, no minute counts twice, and only one note is seen") {
        phone("10:00"); openBamboo(); kuro(); leaveBamboo(HOME); plan(study("Maths", "10:05", "10:35")); use(INSTA); go("10:04"); yes(KuroOverlay.showing()); go("10:06")
        yes(!KuroOverlay.showing()) { "Kuro stayed in the block" }; same(1, page("HoldActivity").size, "covered"); yes(KuroWatch.ID !in Phone.notes.showing && Notifications.FOCUS_ID in Phone.notes.showing) { "notes: ${Phone.notes.showing.keys}" }
        val n = watched(); use(INSTA); wait(10); same(n, watched(), "counted in the block"); yes(!KuroOverlay.showing())
        // The five free minutes: Instagram is open in the block, and Kuro still rests.
        run { com.riziuzi.bamboo.phone.AppGuard.pass(app, INSTA, running!!.clientEventId) }; use(INSTA); for (k in 1..8) { seconds(15); yes(!KuroOverlay.showing()) { "Kuro came within the five minutes of a block" } }; same(n, watched(), "counted within the five minutes")
        use(HOME); go("10:35"); asked(); say("maths"); leaveBamboo(HOME); seconds(3); same("COMPLETED", runOf("Maths")?.status)
        yes(KuroWatch.ID in Phone.notes.showing && Notifications.FOCUS_ID !in Phone.notes.showing) { "notes after the block: ${Phone.notes.showing.keys}" }
        use(INSTA); seconds(4); yes(KuroOverlay.showing()) { "he did not come after the block" }
    }
}
