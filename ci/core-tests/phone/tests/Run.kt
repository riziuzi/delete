package tests

import fake.Memory
import fake.Phone
import java.io.File

/** Runs all cases, writes report/phone.json and report/junit.xml, and tells what is new. */
fun main(a: Array<String>) {
    val report = File(a[0]); val strict = a[1] == "strict"; val only = a.getOrElse(3) { "" }
    val known = File(a[2]).takeIf { it.exists() }?.readLines().orEmpty().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.associate { it.substringBefore(' ') to it.substringAfter(' ', "").trim() }
    java.util.logging.Logger.getGlobal()
    val errors = ArrayList<Throwable>()
    Thread.currentThread().setUncaughtExceptionHandler { _, e -> errors += e }
    Phone.fresh(0L); Memory.start(); Phone.onKill = { Memory.forget() }
    if (a[1] == "serve") { Serve.loop(); return }
    planCases(); sessionCases(); studyCases(); goingOnCases(); checkInCases(); exampleCases(); blockingCases(); askingCases(); alarmCases(); sleepCases(); nightCases(); crossingCases(); firstCases()
    data class R(val c: Case, val ok: Boolean, val why: String, val ms: Long, val today: String? = null)
    val rs = cases.filter { only.isEmpty() || only.split(',').any { o -> it.id.startsWith(o) } }.map { c ->
        val t = System.nanoTime(); errors.clear()
        var today: String? = null
        val e = runCatching { Memory.forget(); fake.zone("Asia/Kolkata"); val d = Day(); if (c.asks != null) today = c.asks.invoke(d) else c.run(d) }.exceptionOrNull() ?: errors.firstOrNull()
        val why = when (e) { null -> ""; is Wrong -> e.message ?: "?"; else -> e.toString() + e.stackTrace.filter { "riziuzi" in it.className || "tests" in it.className }.take(4).joinToString("") { "\n      at $it" } }
        if (System.getenv("DIARY") != null && (e != null || only.isNotEmpty())) { println("---- ${c.id}"); Phone.diary.forEach { println("   $it") } }
        R(c, e == null, why, (System.nanoTime() - t) / 1_000_000, today)
    }
    fun q(s: String) = org.json.JSONObject.quote(s)
    report.mkdirs()
    File(report, "phone.json").writeText(rs.joinToString(",\n", "[\n", "\n]\n") { """{"id":${q(it.c.id)},"area":${q(it.c.area)},"what":${q(it.c.what)},"ok":${it.ok},"known":${q(known[it.c.id].orEmpty())},"why":${q(it.why)}${it.today?.let { t -> ",\"today\":" + q(t) }.orEmpty()}}""" })
    fun x(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    File(report, "junit-phone.xml").writeText(buildString {
        append("<testsuite name=\"phone\" tests=\"${rs.size}\" failures=\"${rs.count { !it.ok && it.c.id !in known }}\" skipped=\"${rs.count { !it.ok && it.c.id in known }}\">\n")
        rs.forEach { r -> append("<testcase classname=\"${x(r.c.area)}\" name=\"${x(r.c.id + " " + r.c.what)}\" time=\"${r.ms / 1000.0}\">"); if (!r.ok) append(if (r.c.id in known) "<skipped message=\"known open: ${x(known[r.c.id]!!)}\"/>" else "<failure>${x(r.why)}</failure>"); append("</testcase>\n") }
        append("</testsuite>\n")
    })
    rs.forEach { r -> if (r.ok && r.c.id !in known) { if (System.getenv("ALL") != null) println("ok      ${r.c.id}  ${r.c.what}") } else println("${if (r.ok) "FIXED  " else if (r.c.id in known) "known  " else "FAILED "} ${r.c.id}  ${r.c.what}${if (r.ok) "  (take it off known-open.txt)" else "\n          ${r.why}"}") }
    rs.filter { it.today != null }.takeIf { it.isNotEmpty() }?.let { l -> println("Open questions (not right or wrong, only what happens today):"); l.forEach { println("        ${it.c.id}  ${it.c.what}  ${it.today}") } }
    val new = rs.count { !it.ok && it.c.id !in known }
    println("${rs.count { it.today == null }} cases: ${rs.count { it.ok && it.today == null }} right, ${rs.count { !it.ok && it.c.id in known }} known open, $new new failures")
    System.exit(if (new > 0 || (strict && rs.any { !it.ok })) 1 else 0)
}
