package tests

import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.plan.Sessions
import fake.Clock
import fake.Memory
import fake.Phone
import fake.Queue
import org.json.JSONArray
import org.json.JSONObject

/**
 * The pretended phone as the other half of the real pages: a browser shows Bamboo's own pages, and what is tapped there
 * comes here line by line (one JSON object each way). So a finger on the glass, the page, the app's own Kotlin code and
 * the way back are tested together.
 */
object Serve {
    private var d = Day()
    private var from = 0

    fun loop() {
        while (true) {
            val line = readLine() ?: return
            if (line.isBlank()) continue
            val out = runCatching { one(JSONObject(line)) }.getOrElse { JSONObject().put("error", it.toString() + it.stackTrace.take(6).joinToString("") { s -> "\n  $s" }) }
            println("@" + out.toString()); System.out.flush()
        }
    }

    private fun item(o: JSONObject): PlanItem {
        val a = o.getInt("a"); val b = o.getInt("b"); val k = o.optString("k", "focus")
        return PlanItem(o.getString("id"), if (k == "focus") "FOCUS" else "SLEEP_WAKE", Math.floorMod(a, 1440), b - a, k == "nap", 1L, subject = o.optString("n").takeIf { k == "focus" && it.isNotEmpty() }, brk = o.optInt("brk", 0), days = o.optInt("days", 127))
    }

    private fun one(o: JSONObject): JSONObject {
        val r = JSONObject()
        // The page's clock and the phone's clock are one: first everything happens that was due meanwhile.
        if (o.has("now") && o.getLong("now") > Clock.ms) Queue.runTo(o.getLong("now"))
        val mark = Phone.diary.size
        d.truth = false
        when (o.getString("c")) {
            "new" -> {
                Memory.forget(); fake.zone("Asia/Kolkata"); d = Day(); if (o.optInt("first") == 1) { d.newPhone(o.getString("time"), o.optString("day", Day.MON)); if (o.optInt("bare") == 1) { Phone.usageAccess = false; Phone.overlay = false }; from = 0; Queue.idle() } else d.phone(o.getString("time"), o.optString("day", Day.MON))
                if (o.optInt("first") != 1) { val l = o.getJSONArray("plan"); d.plan(*Array(l.length()) { item(l.getJSONObject(it)) }); d.openBamboo(); from = 0 }
            }
            "act" -> d.act(o.getString("n"), *o.getJSONObject("a").let { a -> a.keys().asSequence().map { k -> k to a.get(k) }.toList().toTypedArray() })
            "pass" -> Queue.runTo(Clock.ms + o.getLong("ms"))
            "leave" -> d.leaveBamboo()
            "open" -> d.openBamboo()
            "kill" -> d.killed()
            "down" -> d.putDown()
            "tap" -> d.tapCircle()
            "say" -> d.say(o.getString("w"))
            "push" -> {}
        }
        Queue.idle()
        r.put("now", Clock.ms).put("state", com.riziuzi.bamboo.web.Json.of(d.run { com.riziuzi.bamboo.web.WebState.read(d.app) } + ("top" to 24))).put("truth", d.truth)
        r.put("js", JSONArray(Phone.diary.drop(mark).filter { it.what.startsWith("js:") }.map { it.what.removePrefix("js:") }))
        r.put("plan", JSONArray(d.db.plan.values.sortedBy { it.startMinute }.map { JSONObject().put("id", it.id).put("n", it.subject ?: "").put("a", it.startMinute).put("m", it.minutes).put("brk", it.brk).put("days", it.days).put("k", if (it.blockType == "FOCUS") "focus" else if (it.nap) "nap" else "sleep") }))
        r.put("groups", JSONArray(Sessions.of(d.db.plan.values.toList()).map { u -> u.joinToString("+") { it.id } }))
        r.put("run", d.running?.let { "${it.blockType} ${it.planRef.orEmpty()}" } ?: "").put("alarm", d.alarmAt() ?: "").put("next", d.nextAlarm() ?: "").put("editing", com.riziuzi.bamboo.plan.OneDay.editing(d.app))
        r.put("diary", JSONArray(Phone.diary.drop(mark).map { it.what }.filter { !it.startsWith("js:") }))
        return r
    }
}
