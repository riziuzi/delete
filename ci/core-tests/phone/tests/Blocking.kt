package tests

import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.HoldActivity
import com.riziuzi.bamboo.phone.Quiet
import fake.Phone

private const val INSTA = "com.instagram.android"
private const val YT = "com.google.android.youtube"
private const val CHAT = "com.whatsapp"
private fun Day.covers(since: Long = 0) = page("HoldActivity", since).size
/** In a block, the phone unlocked in the hand, on the home screen. */
private fun Day.studying(min: Int = 60) { phone("08:59"); plan(study("Maths", "09:00", "10:00").copy(minutes = min)); wait(2); Phone.unlock(); use("com.android.launcher"); seconds(3) }
private fun Day.open(pkg: String): Boolean { val n = covers(); use(pkg); seconds(5); return covers() > n }

/** Apps that are closed in a block, the way out, and Do Not Disturb. */
fun blockingCases() = area("App blocking") {
    case("B-01", "In a block every app with an icon is covered: Instagram, YouTube, WhatsApp, Chrome (from the start: all apps)") { for (p in listOf(INSTA, YT, CHAT, "com.android.chrome")) { studying(); yes(open(p)) { "$p was not covered" } } }
    case("B-02", "Phone, settings, home screen and Bamboo stay open") { studying(); for (p in listOf("com.android.launcher", "com.android.settings", "com.android.dialer", "com.riziuzi.bamboo")) yes(!open(p)) { "$p was covered" } }
    case("B-03", "An app that was allowed stays open, the others not") { studying(); AppGuard.setFree(app, setOf(CHAT)); yes(!open(CHAT)) { "WhatsApp was covered" }; yes(open(INSTA)) { "Instagram was not" } }
    case("B-04", "Only chosen apps: these are covered, the others stay open") { studying(); act("set", "k" to "blockall", "v" to 0); AppGuard.setApps(app, setOf(INSTA)); yes(open(INSTA)) { "Instagram was not" }; HoldActivity.shown = false; yes(!open("com.android.chrome")) { "Chrome was covered" } }
    case("B-05", "'Block apps' switched off: nothing is covered") { studying(); act("set", "k" to "block", "v" to 0); yes(!open(INSTA)) }
    case("B-06", "No block runs: nothing is covered") { phone("08:00"); plan(study("Maths", "09:00", "10:00")); Phone.unlock(); yes(!open(INSTA)) }
    case("B-07", "Somebody who leaves the page and opens the app again is covered again") { studying(); yes(open(INSTA)); use("com.android.launcher"); seconds(3); yes(open(INSTA)) { "the second time it stayed open" } }
    case("B-08", "The app was already open when the block begins: it is covered too") { phone("08:58"); plan(study("Maths", "09:00", "10:00")); Phone.unlock(); use(INSTA); wait(2); seconds(10); yes(covers() > 0) { "Instagram stayed open" } }
    case("B-10", "After ten seconds of holding, the blocked apps are open for five minutes, free the first time in a block; then covered again") { studying(); yes(open(INSTA)); val t = fake.Clock.ms; run { AppGuard.pass(app, INSTA, running!!.clientEventId) }; use(INSTA); wait(4); same(0, covers(t + 1), "covered within the five minutes"); wait(2); yes(covers(t + 1) > 0) { "still open after six minutes" } }
    case("B-11", "The second five minutes in the same block cost 20 coins, without 20 coins they are refused; in the next block the first are free again") {
        studying(); val b = running!!.clientEventId; run { AppGuard.pass(app, INSTA, b) }; yes(!run { AppGuard.pass(app, INSTA, b) }) { "given without coins" }
        run { db.insertCoin(com.riziuzi.bamboo.data.CoinRow("x", 50, "test", null, Day.MON, fake.Clock.ms, 1)) }; yes(run { AppGuard.pass(app, INSTA, b) }); same(30, db.coins.values.sumOf { it.amount })
        studying(30); run { AppGuard.pass(app, INSTA, running!!.clientEventId) }; go("09:30"); asked(); say("maths"); yes(AppGuard.freeLeft(app, "another")) { "the next block" }
    }
    case("B-13", "In a pause nothing is covered; after it everything is again") { studying(); act("pause"); seconds(3); yes(!open(INSTA)) { "covered in the pause" }; use("com.android.launcher"); act("resume"); seconds(4); yes(open(INSTA)) { "open after the pause" } }
    case("B-14", "After the block all apps are open") { studying(); act("stop"); seconds(3); yes(!open(INSTA)) }
    case("B-15", "In the check-in nothing covers Bamboo's own page") { studying(30); go("09:30"); asked(); yes(!open("com.riziuzi.bamboo")) }
    ask("B-17", "The permission to see the app in front is missing. Does anything say in the block that blocking does not work? Decided on 31 December: only Settings says it, for now.") { phone("08:55"); Phone.usageAccess = false; plan(study("Maths", "09:00", "10:00")); go("09:02"); Phone.unlock(); open(INSTA); if (notes().any { "ermission" in it.text || "usage" in it.text.lowercase() }) "Yes, a note." else "No note in the block. It is only visible in Settings." }
    case("B-18", "The phone closed Bamboo: in a block apps are covered again, and after it Kuro comes again when Instagram opens") {
        studying(); kuro(); killed(); wait(1); openBamboo(); leaveBamboo(); yes(open(INSTA)) { "Instagram stayed open" }
        use("com.android.launcher"); openBamboo(); act("stop"); seconds(12); killed(); wait(1); openBamboo(); leaveBamboo(); seconds(3); use(INSTA); seconds(4); yes(com.riziuzi.bamboo.phone.KuroOverlay.showing()) { "Kuro did not come" }
    }
    case("B-19", "The five minutes open all blocked apps, not only the chosen one (decided on 31 December), and afterwards all are covered again") { studying(); yes(open(INSTA)); run { AppGuard.pass(app, INSTA, running!!.clientEventId) }; use(INSTA); seconds(20); yes(!open(YT)) { "YouTube is covered" }; go("09:06"); seconds(5); yes(open(YT)) { "YouTube is still open after the five minutes" } }
    // ------------------------------------------------------------ Do Not Disturb
    case("B-20", "Do Not Disturb goes on with the block and off at its end") { studying(30); yes(Quiet.on(app)) { "not on" }; go("09:30"); asked(); say("maths"); seconds(5); yes(!Quiet.on(app)) { "still on after the block" } }
    case("B-26", "Do Not Disturb is allowed in the middle of a block, or of the night: back in Bamboo it is on at once, and it goes off at the end. Allowed in a pause, it waits for the end of the pause") {
        fun without() { Phone.notes.isNotificationPolicyAccessGranted = false }; fun allow() { use("com.android.settings"); Phone.notes.isNotificationPolicyAccessGranted = true; Phone.use("com.riziuzi.bamboo"); Quiet.look(app); seconds(3) }
        phone("08:55"); without(); plan(study("Maths", "09:00", "10:00")); go("09:05"); yes(!Quiet.on(app)) { "on without the permission" }; allow(); yes(Quiet.on(app)) { "not on in the block" }; act("stop"); seconds(3); yes(!Quiet.on(app)) { "still on after the block" }
        phone("08:55"); without(); plan(study("Maths", "09:00", "10:00")); go("09:05"); act("pause"); seconds(2); allow(); yes(!Quiet.on(app)) { "on in the pause" }; act("resume"); seconds(3); yes(Quiet.on(app)) { "not on after the pause" }
        phone("21:50"); without(); plan(sleep("22:00", "06:00")); putDown(); go("22:10"); yes(!Quiet.on(app)); allow(); yes(Quiet.on(app)) { "not on in the night" }
    }
    case("B-21", "In a pause it is off, after the pause on again") { studying(); act("pause"); seconds(2); yes(!Quiet.on(app)); act("resume"); seconds(3); yes(Quiet.on(app)) }
    case("B-22", "'Do Not Disturb' switched off in Settings: Bamboo leaves it alone") { phone("08:59"); act("set", "k" to "dnd", "v" to 0); plan(study("Maths", "09:00", "10:00")); wait(3); yes(!Quiet.on(app)) }
    case("B-23", "The person had Do Not Disturb on before the block: it is still on afterwards") { phone("08:59"); Phone.dndByHand = 2; plan(study("Maths", "09:00", "09:30")); go("09:30"); asked(); say("maths"); seconds(5); same(2, Phone.dndByHand) }
    case("B-24", "Between two blocks of a session Do Not Disturb is on in both and does not stay on after the last") { phone("08:59"); plan(study("a", "09:00", "09:30"), study("b", "09:30", "10:00")); go("09:30"); asked(); say("maths"); wait(1); yes(Quiet.on(app)) { "off in the second block" }; go("09:59"); asked(); say("maths"); seconds(5); yes(!Quiet.on(app)) }
    case("B-25", "The phone closed Bamboo in the block and the block is over by then: Do Not Disturb does not stay on") { studying(30); go("09:20"); killed(); Phone.on = true; go("09:45"); openBamboo(); wait(1); yes(!Quiet.on(app) || running != null) { "Do Not Disturb is still on, and no block runs" } }
}
