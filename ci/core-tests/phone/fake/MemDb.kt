@file:Suppress("unused", "FunctionName")
package fake

import com.riziuzi.bamboo.data.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** The tables of the app, kept in memory. Each function does what the SQL line of Db.kt says. */
class MemDb : BambooDb() {
    override fun dao(): BambooDao = shared
    companion object { private var shared = MemDao(); fun fresh() { shared = MemDao() }; val dao get() = shared }
}

class MemDao : BambooDao() {
    val blocks = LinkedHashMap<String, BlockRow>()
    val sessions = LinkedHashMap<Pair<String, Int>, SessionRow>()
    val coins = LinkedHashMap<String, CoinRow>()
    val plan = LinkedHashMap<String, PlanItem>()
    val tags = LinkedHashMap<String, TagRow>()
    val planned = LinkedHashMap<String, PlannedBlock>()
    val changes = LinkedHashMap<Pair<String, String>, DayChange>()
    val alarms = LinkedHashMap<Int, AlarmRow>()
    val out = ArrayList<OutboxRow>()
    val worlds = LinkedHashMap<String, WorldRow>()
    var act: ActiveRow? = null
    private val tick = MutableStateFlow(0)
    private fun touch() { tick.value++ }
    private fun <T> live(f: () -> T): Flow<T> = tick.map { f() }

    override suspend fun insertBlock(b: BlockRow): Long { if (b.clientEventId in blocks) return -1; blocks[b.clientEventId] = b; touch(); return 1 }
    override suspend fun updateBlock(b: BlockRow) { if (b.clientEventId in blocks) blocks[b.clientEventId] = b; touch() }
    override suspend fun block(id: String) = blocks[id]
    override fun blockFlow(id: String) = live { blocks[id] }
    private fun open() = blocks.values.filter { it.status == "IN_PROGRESS" }.sortedByDescending { it.startedAtUtc }
    override suspend fun runningBlock() = open().firstOrNull()
    override suspend fun runningBlockOf(type: String) = open().firstOrNull { it.blockType == type }
    override fun blocksOn(day: String) = live { blocks.values.filter { it.habitDay == day }.sortedBy { it.startedAtUtc } }
    override suspend fun runsForPlan(ref: String) = blocks.values.filter { it.planRef == ref }.sortedBy { it.startedAtUtc }
    override suspend fun runForPlan(ref: String) = blocks.values.filter { it.planRef == ref && it.status != "MISSED" }.maxByOrNull { it.startedAtUtc }
    override suspend fun linkPlan(id: String, ref: String) { blocks[id]?.let { if (it.planRef == null) blocks[id] = it.copy(planRef = ref) }; touch() }
    override suspend fun putDayChange(c: DayChange) { changes[c.planRef to c.kind] = c; touch() }
    override suspend fun dropDayChange(ref: String, kind: String) { changes.remove(ref to kind); touch() }
    override suspend fun dayChanges(day: String) = changes.values.filter { it.day == day }
    override suspend fun dayChangesBetween(fromDay: String, toDay: String) = changes.values.filter { it.day in fromDay..toDay }
    override fun blocksSince(fromDay: String) = live { blocks.values.filter { it.habitDay >= fromDay }.sortedBy { it.startedAtUtc } }
    override fun latestBlock() = live { open().firstOrNull() ?: blocks.values.maxByOrNull { it.endedAtUtc ?: it.startedAtUtc } }
    override suspend fun insertSession(s: SessionRow): Long { val k = s.blockId to s.sessionIndex; if (k in sessions) return -1; sessions[k] = s; touch(); return 1 }
    override suspend fun sessionsOf(blockId: String) = sessions.values.filter { it.blockId == blockId }.sortedBy { it.sessionIndex }
    override fun sessionsOfFlow(blockId: String) = live { sessions.values.filter { it.blockId == blockId }.sortedBy { it.sessionIndex } }
    override fun sessionsSince(fromDay: String) = live { sessions.values.filter { (blocks[it.blockId]?.habitDay ?: "") >= fromDay }.sortedBy { it.completedAtUtc } }
    override suspend fun halvesBySubject() = sessions.values.filter { it.subjectTag != null }.groupBy { it.subjectTag!! }.map { SubjectHalves(it.key, it.value.size) }
    override suspend fun confirmedSessions() = sessions.values.filter { it.subjectConfirmed && it.subjectTag != null }.sortedByDescending { it.completedAtUtc }.take(600)
    override suspend fun setActive(a: ActiveRow) { act = a; touch() }
    override suspend fun active() = act
    override fun activeFlow() = live { act }
    override suspend fun clearActive() { act = null; touch() }
    override suspend fun putAlarm(a: AlarmRow) { alarms[a.requestCode] = a }
    override suspend fun dropAlarm(code: Int) { alarms.remove(code) }
    override suspend fun insertCoin(c: CoinRow): Long { if (c.id in coins) return -1; coins[c.id] = c; touch(); return 1 }
    override fun coinBalance() = live { coins.values.sumOf { it.amount } }
    override suspend fun coinsNow() = coins.values.sumOf { it.amount }
    override suspend fun completedFocusCount() = blocks.values.count { it.blockType == "FOCUS" && it.status == "COMPLETED" }
    override fun recentCoins(limit: Int) = live { coins.values.sortedByDescending { it.createdAtUtc }.take(limit) }
    override suspend fun enqueue(o: OutboxRow): Long { out += o.copy(id = out.size + 1L); return out.size.toLong() }
    override suspend fun outboxCount() = out.size
    override suspend fun outbox() = out.toList()
    override suspend fun putPlanned(p: PlannedBlock) { planned[p.id] = p; touch() }
    override fun plannedOn(day: String) = live { planned.values.filter { it.habitDay == day }.sortedBy { it.plannedStartUtc } }
    override suspend fun planned(id: String) = planned[id]
    private fun sorted() = plan.values.sortedBy { it.startMinute }
    override fun planFlow() = live { sorted() }
    override suspend fun plan() = sorted()
    override suspend fun planItem(id: String) = plan[id]
    override suspend fun putPlanItem(p: PlanItem) { plan[p.id] = p; touch() }
    override suspend fun dropPlanItem(id: String) { plan.remove(id); touch() }
    private fun live() = tags.values.filter { !it.archived }.sortedWith(compareBy({ it.sortOrder }, { it.createdAtUtc }))
    override fun tagsFlow() = live { live() }
    override suspend fun activeTags() = live()
    override suspend fun allTags() = tags.values.toList()
    override suspend fun putTag(t: TagRow) { tags[t.id] = t; touch() }
    override suspend fun renameSessionsTag(oldName: String, newName: String) { sessions.entries.forEach { if (it.value.subjectTag == oldName) it.setValue(it.value.copy(subjectTag = newName)) } }
    override suspend fun deleteBlock(id: String) { blocks.remove(id); touch() }
    override suspend fun dropLetter(id: String, kind: String): Int { val n = out.size; out.removeAll { it.clientEventId == id && it.kind == kind }; return n - out.size }
    override suspend fun finishedTests() = blocks.values.filter { it.status != "IN_PROGRESS" && it.clientEventId.startsWith("tried-") }.map { it.clientEventId }
    override suspend fun markSeen(id: String, index: Int) { sessions[id to index]?.let { sessions[id to index] = it.copy(cameraVerified = true); touch() } }
    override suspend fun dropSessionsOf(id: String) { sessions.keys.removeAll { it.first == id }; touch() }
    override suspend fun dropCoinsOf(id: String) { coins.values.removeAll { it.refId?.startsWith("$id#") == true }; touch() }
    override suspend fun activeWorld() = worlds.values.firstOrNull { it.status == "ACTIVE" }
    override fun activeWorldFlow() = live { worlds.values.firstOrNull { it.status == "ACTIVE" } }
    override suspend fun putWorld(w: WorldRow) { worlds[w.worldId] = w }
    override suspend fun retireWorlds() { worlds.clear() }
    override suspend fun firstHabitDay() = blocks.values.minOfOrNull { it.habitDay }
    private fun days(a: String, b: String) = sessions.values.mapNotNull { s -> blocks[s.blockId]?.takeIf { it.habitDay in a..b }?.let { DaySession(it.habitDay, s.blockId, s.sessionIndex, s.completedAtUtc, s.cameraVerified) } }.sortedBy { it.completedAtUtc }
    override suspend fun daySessions(fromDay: String, toDay: String) = days(fromDay, toDay)
    override suspend fun daySessionCount(fromDay: String, toDay: String) = days(fromDay, toDay).size
    override fun daySessionsFlow(fromDay: String) = live { days(fromDay, "9999") }
    override suspend fun blocksBetween(fromDay: String, toDay: String) = blocks.values.filter { it.habitDay in fromDay..toDay }
    override fun blocksFromFlow(fromDay: String) = live { blocks.values.filter { it.habitDay >= fromDay } }
    override suspend fun plannedBetween(fromDay: String, toDay: String) = planned.values.filter { it.habitDay in fromDay..toDay }
    override fun plannedFromFlow(fromDay: String) = live { planned.values.filter { it.habitDay >= fromDay } }
    override suspend fun climateBasis(fromDay: String, toDay: String) = ""
    override suspend fun climateDays(worldId: String) = emptyList<ClimateRow>()
    override fun climateDaysFlow(worldId: String) = live { emptyList<ClimateRow>() }
    override suspend fun putClimate(rows: List<ClimateRow>) {}
    override suspend fun clearClimate(worldId: String) {}
    override suspend fun insertBlocks(b: List<BlockRow>) = b.forEach { insertBlock(it) }
    override suspend fun insertSessions(s: List<SessionRow>) = s.forEach { insertSession(it) }
    override suspend fun insertCoins(c: List<CoinRow>) = c.forEach { insertCoin(it) }
    override fun sessionCount() = live { sessions.size }
    override suspend fun wipe_schedule_blocks() { blocks.clear() }
    override suspend fun wipe_focus_sessions() { sessions.clear() }
    override suspend fun wipe_local_active_sessions() { act = null }
    override suspend fun wipe_local_schedule_queue() { planned.clear() }
    override suspend fun wipe_day_plan() { plan.clear() }
    override suspend fun wipe_tags() { tags.clear() }
    override suspend fun wipe_local_alarm_state() { alarms.clear() }
    override suspend fun wipe_daily_climate_log() {}
    override suspend fun wipe_coin_entries() { coins.clear() }
    override suspend fun wipe_outbox_sync_queue() { out.clear() }
    override suspend fun wipe_world() { worlds.clear() }
    override suspend fun shiftBlocks(offset: String, ms: Long) {}
    override suspend fun shiftSessions(ms: Long) {}
    override suspend fun shiftCoins(offset: String, ms: Long) {}
    override suspend fun shiftPlanned(offset: String, ms: Long) {}
    override suspend fun shiftWorlds(offset: String, checkpoint: String) {}
    override suspend fun clearAllClimate() {}
    override suspend fun touchWorlds(checkpoint: String, now: Long) {}
    override suspend fun deleteBlocksLike(prefix: String) { blocks.keys.removeAll { it.startsWith(prefix) } }
    override suspend fun deletePlannedLike(prefix: String) { planned.keys.removeAll { it.startsWith(prefix) } }
    override suspend fun deleteFinishedBlocksFrom(fromDay: String) { blocks.values.removeAll { it.habitDay >= fromDay && it.status != "IN_PROGRESS" } }
    override suspend fun deletePlannedFrom(fromDay: String) { planned.values.removeAll { it.habitDay >= fromDay } }
    override suspend fun deleteSessions(blockId: String) { sessions.keys.removeAll { it.first == blockId } }
}
