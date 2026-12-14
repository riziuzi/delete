package com.riziuzi.bamboo.`data`

import androidx.room.InvalidationTracker
import androidx.room.RoomOpenDelegate
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.room.util.TableInfo
import androidx.room.util.TableInfo.Companion.read
import androidx.room.util.dropFtsSyncTriggers
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import javax.`annotation`.processing.Generated
import kotlin.Lazy
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.MutableList
import kotlin.collections.MutableMap
import kotlin.collections.MutableSet
import kotlin.collections.Set
import kotlin.collections.mutableListOf
import kotlin.collections.mutableMapOf
import kotlin.collections.mutableSetOf
import kotlin.reflect.KClass

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class BambooDb_Impl : BambooDb() {
  private val _bambooDao: Lazy<BambooDao> = lazy {
    BambooDao_Impl(this)
  }

  protected override fun createOpenDelegate(): RoomOpenDelegate {
    val _openDelegate: RoomOpenDelegate = object : RoomOpenDelegate(6, "bdfdaeea0ef1d0bd79da5a3ca6522957", "3af6a7f694d2d6606550db2c5b86ad4a") {
      public override fun createAllTables(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS `local_schedule_queue` (`id` TEXT NOT NULL, `blockType` TEXT NOT NULL, `habitDay` TEXT NOT NULL, `slotBucket` TEXT NOT NULL, `plannedStartUtc` INTEGER NOT NULL, `plannedEndUtc` INTEGER NOT NULL, `targetSessions` INTEGER NOT NULL, `timezone` TEXT NOT NULL, `createdAtUtc` INTEGER NOT NULL, `uploaded` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `day_plan` (`id` TEXT NOT NULL, `blockType` TEXT NOT NULL, `startMinute` INTEGER NOT NULL, `minutes` INTEGER NOT NULL, `nap` INTEGER NOT NULL, `createdAtUtc` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `tags` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAtUtc` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `schedule_blocks` (`clientEventId` TEXT NOT NULL, `queueId` TEXT, `blockType` TEXT NOT NULL, `habitDay` TEXT NOT NULL, `slotBucket` TEXT NOT NULL, `plannedMinutes` INTEGER NOT NULL, `targetSessions` INTEGER NOT NULL, `completedSessions` INTEGER NOT NULL, `status` TEXT NOT NULL, `endReason` TEXT, `startedAtUtc` INTEGER NOT NULL, `endedAtUtc` INTEGER, `timezone` TEXT NOT NULL, `sessionMs` INTEGER NOT NULL, `wakeDelaySeconds` INTEGER, `lockBreachCount` INTEGER NOT NULL, `schemaVersion` INTEGER NOT NULL, `ruleVersion` INTEGER NOT NULL, `syncState` TEXT NOT NULL, PRIMARY KEY(`clientEventId`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `focus_sessions` (`blockId` TEXT NOT NULL, `sessionIndex` INTEGER NOT NULL, `subjectTag` TEXT, `heardText` TEXT, `cameraVerified` INTEGER NOT NULL, `responseLatencyMs` INTEGER, `mood` INTEGER, `subjectConfirmed` INTEGER NOT NULL DEFAULT 0, `coinsAwarded` INTEGER NOT NULL, `completedAtUtc` INTEGER NOT NULL, `schemaVersion` INTEGER NOT NULL, `ruleVersion` INTEGER NOT NULL, `syncState` TEXT NOT NULL, PRIMARY KEY(`blockId`, `sessionIndex`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `local_active_sessions` (`slot` INTEGER NOT NULL, `blockId` TEXT NOT NULL, `sessionIndex` INTEGER NOT NULL, `sessionEndsAtUtc` INTEGER NOT NULL, `awaitingVoiceReply` INTEGER NOT NULL, `askedAtUtc` INTEGER, PRIMARY KEY(`slot`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `local_alarm_state` (`requestCode` INTEGER NOT NULL, `blockId` TEXT, `queueId` TEXT, `fireAtUtc` INTEGER NOT NULL, `kind` TEXT NOT NULL, PRIMARY KEY(`requestCode`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `daily_climate_log` (`worldId` TEXT NOT NULL, `habitDay` TEXT NOT NULL, `sunVal` REAL, `rainVal` REAL, `coolVal` REAL, `outcome` TEXT NOT NULL, `stress` TEXT NOT NULL, `facts` TEXT NOT NULL, `basis` TEXT NOT NULL, `ruleVersion` INTEGER NOT NULL, `evaluatedAtUtc` INTEGER NOT NULL, `confirmed` INTEGER NOT NULL, PRIMARY KEY(`worldId`, `habitDay`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `coin_entries` (`id` TEXT NOT NULL, `amount` INTEGER NOT NULL, `reason` TEXT NOT NULL, `refId` TEXT, `habitDay` TEXT NOT NULL, `createdAtUtc` INTEGER NOT NULL, `ruleVersion` INTEGER NOT NULL, `confirmed` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `outbox_sync_queue` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `clientEventId` TEXT NOT NULL, `kind` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `attempts` INTEGER NOT NULL, `nextRetryAtUtc` INTEGER NOT NULL, `createdAtUtc` INTEGER NOT NULL)")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `world` (`worldId` TEXT NOT NULL, `worldSeed` INTEGER NOT NULL, `status` TEXT NOT NULL, `firstDay` TEXT NOT NULL, `islandTier` INTEGER NOT NULL, `speciesTier` INTEGER NOT NULL, `checkpoint` TEXT NOT NULL, `checkpointAtUtc` INTEGER NOT NULL, `createdAtUtc` INTEGER NOT NULL, PRIMARY KEY(`worldId`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        connection.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'bdfdaeea0ef1d0bd79da5a3ca6522957')")
      }

      public override fun dropAllTables(connection: SQLiteConnection) {
        connection.execSQL("DROP TABLE IF EXISTS `local_schedule_queue`")
        connection.execSQL("DROP TABLE IF EXISTS `day_plan`")
        connection.execSQL("DROP TABLE IF EXISTS `tags`")
        connection.execSQL("DROP TABLE IF EXISTS `schedule_blocks`")
        connection.execSQL("DROP TABLE IF EXISTS `focus_sessions`")
        connection.execSQL("DROP TABLE IF EXISTS `local_active_sessions`")
        connection.execSQL("DROP TABLE IF EXISTS `local_alarm_state`")
        connection.execSQL("DROP TABLE IF EXISTS `daily_climate_log`")
        connection.execSQL("DROP TABLE IF EXISTS `coin_entries`")
        connection.execSQL("DROP TABLE IF EXISTS `outbox_sync_queue`")
        connection.execSQL("DROP TABLE IF EXISTS `world`")
      }

      public override fun onCreate(connection: SQLiteConnection) {
      }

      public override fun onOpen(connection: SQLiteConnection) {
        internalInitInvalidationTracker(connection)
      }

      public override fun onPreMigrate(connection: SQLiteConnection) {
        dropFtsSyncTriggers(connection)
      }

      public override fun onPostMigrate(connection: SQLiteConnection) {
      }

      public override fun onValidateSchema(connection: SQLiteConnection): RoomOpenDelegate.ValidationResult {
        val _columnsLocalScheduleQueue: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsLocalScheduleQueue.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("blockType", TableInfo.Column("blockType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("habitDay", TableInfo.Column("habitDay", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("slotBucket", TableInfo.Column("slotBucket", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("plannedStartUtc", TableInfo.Column("plannedStartUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("plannedEndUtc", TableInfo.Column("plannedEndUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("targetSessions", TableInfo.Column("targetSessions", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("timezone", TableInfo.Column("timezone", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("createdAtUtc", TableInfo.Column("createdAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalScheduleQueue.put("uploaded", TableInfo.Column("uploaded", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysLocalScheduleQueue: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesLocalScheduleQueue: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoLocalScheduleQueue: TableInfo = TableInfo("local_schedule_queue", _columnsLocalScheduleQueue, _foreignKeysLocalScheduleQueue, _indicesLocalScheduleQueue)
        val _existingLocalScheduleQueue: TableInfo = read(connection, "local_schedule_queue")
        if (!_infoLocalScheduleQueue.equals(_existingLocalScheduleQueue)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |local_schedule_queue(com.riziuzi.bamboo.data.PlannedBlock).
              | Expected:
              |""".trimMargin() + _infoLocalScheduleQueue + """
              |
              | Found:
              |""".trimMargin() + _existingLocalScheduleQueue)
        }
        val _columnsDayPlan: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsDayPlan.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDayPlan.put("blockType", TableInfo.Column("blockType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDayPlan.put("startMinute", TableInfo.Column("startMinute", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDayPlan.put("minutes", TableInfo.Column("minutes", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDayPlan.put("nap", TableInfo.Column("nap", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDayPlan.put("createdAtUtc", TableInfo.Column("createdAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysDayPlan: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesDayPlan: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoDayPlan: TableInfo = TableInfo("day_plan", _columnsDayPlan, _foreignKeysDayPlan, _indicesDayPlan)
        val _existingDayPlan: TableInfo = read(connection, "day_plan")
        if (!_infoDayPlan.equals(_existingDayPlan)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |day_plan(com.riziuzi.bamboo.data.PlanItem).
              | Expected:
              |""".trimMargin() + _infoDayPlan + """
              |
              | Found:
              |""".trimMargin() + _existingDayPlan)
        }
        val _columnsTags: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsTags.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTags.put("name", TableInfo.Column("name", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTags.put("color", TableInfo.Column("color", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTags.put("archived", TableInfo.Column("archived", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTags.put("sortOrder", TableInfo.Column("sortOrder", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsTags.put("createdAtUtc", TableInfo.Column("createdAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysTags: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesTags: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoTags: TableInfo = TableInfo("tags", _columnsTags, _foreignKeysTags, _indicesTags)
        val _existingTags: TableInfo = read(connection, "tags")
        if (!_infoTags.equals(_existingTags)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |tags(com.riziuzi.bamboo.data.TagRow).
              | Expected:
              |""".trimMargin() + _infoTags + """
              |
              | Found:
              |""".trimMargin() + _existingTags)
        }
        val _columnsScheduleBlocks: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsScheduleBlocks.put("clientEventId", TableInfo.Column("clientEventId", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("queueId", TableInfo.Column("queueId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("blockType", TableInfo.Column("blockType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("habitDay", TableInfo.Column("habitDay", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("slotBucket", TableInfo.Column("slotBucket", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("plannedMinutes", TableInfo.Column("plannedMinutes", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("targetSessions", TableInfo.Column("targetSessions", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("completedSessions", TableInfo.Column("completedSessions", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("status", TableInfo.Column("status", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("endReason", TableInfo.Column("endReason", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("startedAtUtc", TableInfo.Column("startedAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("endedAtUtc", TableInfo.Column("endedAtUtc", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("timezone", TableInfo.Column("timezone", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("sessionMs", TableInfo.Column("sessionMs", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("wakeDelaySeconds", TableInfo.Column("wakeDelaySeconds", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("lockBreachCount", TableInfo.Column("lockBreachCount", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("schemaVersion", TableInfo.Column("schemaVersion", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("ruleVersion", TableInfo.Column("ruleVersion", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsScheduleBlocks.put("syncState", TableInfo.Column("syncState", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysScheduleBlocks: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesScheduleBlocks: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoScheduleBlocks: TableInfo = TableInfo("schedule_blocks", _columnsScheduleBlocks, _foreignKeysScheduleBlocks, _indicesScheduleBlocks)
        val _existingScheduleBlocks: TableInfo = read(connection, "schedule_blocks")
        if (!_infoScheduleBlocks.equals(_existingScheduleBlocks)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |schedule_blocks(com.riziuzi.bamboo.data.BlockRow).
              | Expected:
              |""".trimMargin() + _infoScheduleBlocks + """
              |
              | Found:
              |""".trimMargin() + _existingScheduleBlocks)
        }
        val _columnsFocusSessions: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsFocusSessions.put("blockId", TableInfo.Column("blockId", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("sessionIndex", TableInfo.Column("sessionIndex", "INTEGER", true, 2, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("subjectTag", TableInfo.Column("subjectTag", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("heardText", TableInfo.Column("heardText", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("cameraVerified", TableInfo.Column("cameraVerified", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("responseLatencyMs", TableInfo.Column("responseLatencyMs", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("mood", TableInfo.Column("mood", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("subjectConfirmed", TableInfo.Column("subjectConfirmed", "INTEGER", true, 0, "0", TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("coinsAwarded", TableInfo.Column("coinsAwarded", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("completedAtUtc", TableInfo.Column("completedAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("schemaVersion", TableInfo.Column("schemaVersion", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("ruleVersion", TableInfo.Column("ruleVersion", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsFocusSessions.put("syncState", TableInfo.Column("syncState", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysFocusSessions: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesFocusSessions: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoFocusSessions: TableInfo = TableInfo("focus_sessions", _columnsFocusSessions, _foreignKeysFocusSessions, _indicesFocusSessions)
        val _existingFocusSessions: TableInfo = read(connection, "focus_sessions")
        if (!_infoFocusSessions.equals(_existingFocusSessions)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |focus_sessions(com.riziuzi.bamboo.data.SessionRow).
              | Expected:
              |""".trimMargin() + _infoFocusSessions + """
              |
              | Found:
              |""".trimMargin() + _existingFocusSessions)
        }
        val _columnsLocalActiveSessions: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsLocalActiveSessions.put("slot", TableInfo.Column("slot", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalActiveSessions.put("blockId", TableInfo.Column("blockId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalActiveSessions.put("sessionIndex", TableInfo.Column("sessionIndex", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalActiveSessions.put("sessionEndsAtUtc", TableInfo.Column("sessionEndsAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalActiveSessions.put("awaitingVoiceReply", TableInfo.Column("awaitingVoiceReply", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalActiveSessions.put("askedAtUtc", TableInfo.Column("askedAtUtc", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysLocalActiveSessions: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesLocalActiveSessions: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoLocalActiveSessions: TableInfo = TableInfo("local_active_sessions", _columnsLocalActiveSessions, _foreignKeysLocalActiveSessions, _indicesLocalActiveSessions)
        val _existingLocalActiveSessions: TableInfo = read(connection, "local_active_sessions")
        if (!_infoLocalActiveSessions.equals(_existingLocalActiveSessions)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |local_active_sessions(com.riziuzi.bamboo.data.ActiveRow).
              | Expected:
              |""".trimMargin() + _infoLocalActiveSessions + """
              |
              | Found:
              |""".trimMargin() + _existingLocalActiveSessions)
        }
        val _columnsLocalAlarmState: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsLocalAlarmState.put("requestCode", TableInfo.Column("requestCode", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalAlarmState.put("blockId", TableInfo.Column("blockId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalAlarmState.put("queueId", TableInfo.Column("queueId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalAlarmState.put("fireAtUtc", TableInfo.Column("fireAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsLocalAlarmState.put("kind", TableInfo.Column("kind", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysLocalAlarmState: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesLocalAlarmState: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoLocalAlarmState: TableInfo = TableInfo("local_alarm_state", _columnsLocalAlarmState, _foreignKeysLocalAlarmState, _indicesLocalAlarmState)
        val _existingLocalAlarmState: TableInfo = read(connection, "local_alarm_state")
        if (!_infoLocalAlarmState.equals(_existingLocalAlarmState)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |local_alarm_state(com.riziuzi.bamboo.data.AlarmRow).
              | Expected:
              |""".trimMargin() + _infoLocalAlarmState + """
              |
              | Found:
              |""".trimMargin() + _existingLocalAlarmState)
        }
        val _columnsDailyClimateLog: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsDailyClimateLog.put("worldId", TableInfo.Column("worldId", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("habitDay", TableInfo.Column("habitDay", "TEXT", true, 2, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("sunVal", TableInfo.Column("sunVal", "REAL", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("rainVal", TableInfo.Column("rainVal", "REAL", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("coolVal", TableInfo.Column("coolVal", "REAL", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("outcome", TableInfo.Column("outcome", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("stress", TableInfo.Column("stress", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("facts", TableInfo.Column("facts", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("basis", TableInfo.Column("basis", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("ruleVersion", TableInfo.Column("ruleVersion", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("evaluatedAtUtc", TableInfo.Column("evaluatedAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsDailyClimateLog.put("confirmed", TableInfo.Column("confirmed", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysDailyClimateLog: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesDailyClimateLog: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoDailyClimateLog: TableInfo = TableInfo("daily_climate_log", _columnsDailyClimateLog, _foreignKeysDailyClimateLog, _indicesDailyClimateLog)
        val _existingDailyClimateLog: TableInfo = read(connection, "daily_climate_log")
        if (!_infoDailyClimateLog.equals(_existingDailyClimateLog)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |daily_climate_log(com.riziuzi.bamboo.data.ClimateRow).
              | Expected:
              |""".trimMargin() + _infoDailyClimateLog + """
              |
              | Found:
              |""".trimMargin() + _existingDailyClimateLog)
        }
        val _columnsCoinEntries: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsCoinEntries.put("id", TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoinEntries.put("amount", TableInfo.Column("amount", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoinEntries.put("reason", TableInfo.Column("reason", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoinEntries.put("refId", TableInfo.Column("refId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoinEntries.put("habitDay", TableInfo.Column("habitDay", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoinEntries.put("createdAtUtc", TableInfo.Column("createdAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoinEntries.put("ruleVersion", TableInfo.Column("ruleVersion", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsCoinEntries.put("confirmed", TableInfo.Column("confirmed", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysCoinEntries: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesCoinEntries: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoCoinEntries: TableInfo = TableInfo("coin_entries", _columnsCoinEntries, _foreignKeysCoinEntries, _indicesCoinEntries)
        val _existingCoinEntries: TableInfo = read(connection, "coin_entries")
        if (!_infoCoinEntries.equals(_existingCoinEntries)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |coin_entries(com.riziuzi.bamboo.data.CoinRow).
              | Expected:
              |""".trimMargin() + _infoCoinEntries + """
              |
              | Found:
              |""".trimMargin() + _existingCoinEntries)
        }
        val _columnsOutboxSyncQueue: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsOutboxSyncQueue.put("id", TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsOutboxSyncQueue.put("clientEventId", TableInfo.Column("clientEventId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsOutboxSyncQueue.put("kind", TableInfo.Column("kind", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsOutboxSyncQueue.put("payloadJson", TableInfo.Column("payloadJson", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsOutboxSyncQueue.put("attempts", TableInfo.Column("attempts", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsOutboxSyncQueue.put("nextRetryAtUtc", TableInfo.Column("nextRetryAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsOutboxSyncQueue.put("createdAtUtc", TableInfo.Column("createdAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysOutboxSyncQueue: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesOutboxSyncQueue: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoOutboxSyncQueue: TableInfo = TableInfo("outbox_sync_queue", _columnsOutboxSyncQueue, _foreignKeysOutboxSyncQueue, _indicesOutboxSyncQueue)
        val _existingOutboxSyncQueue: TableInfo = read(connection, "outbox_sync_queue")
        if (!_infoOutboxSyncQueue.equals(_existingOutboxSyncQueue)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |outbox_sync_queue(com.riziuzi.bamboo.data.OutboxRow).
              | Expected:
              |""".trimMargin() + _infoOutboxSyncQueue + """
              |
              | Found:
              |""".trimMargin() + _existingOutboxSyncQueue)
        }
        val _columnsWorld: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsWorld.put("worldId", TableInfo.Column("worldId", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWorld.put("worldSeed", TableInfo.Column("worldSeed", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWorld.put("status", TableInfo.Column("status", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWorld.put("firstDay", TableInfo.Column("firstDay", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWorld.put("islandTier", TableInfo.Column("islandTier", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWorld.put("speciesTier", TableInfo.Column("speciesTier", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWorld.put("checkpoint", TableInfo.Column("checkpoint", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWorld.put("checkpointAtUtc", TableInfo.Column("checkpointAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsWorld.put("createdAtUtc", TableInfo.Column("createdAtUtc", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysWorld: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesWorld: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoWorld: TableInfo = TableInfo("world", _columnsWorld, _foreignKeysWorld, _indicesWorld)
        val _existingWorld: TableInfo = read(connection, "world")
        if (!_infoWorld.equals(_existingWorld)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |world(com.riziuzi.bamboo.data.WorldRow).
              | Expected:
              |""".trimMargin() + _infoWorld + """
              |
              | Found:
              |""".trimMargin() + _existingWorld)
        }
        return RoomOpenDelegate.ValidationResult(true, null)
      }
    }
    return _openDelegate
  }

  protected override fun createInvalidationTracker(): InvalidationTracker {
    val _shadowTablesMap: MutableMap<String, String> = mutableMapOf()
    val _viewTables: MutableMap<String, Set<String>> = mutableMapOf()
    return InvalidationTracker(this, _shadowTablesMap, _viewTables, "local_schedule_queue", "day_plan", "tags", "schedule_blocks", "focus_sessions", "local_active_sessions", "local_alarm_state", "daily_climate_log", "coin_entries", "outbox_sync_queue", "world")
  }

  public override fun clearAllTables() {
    super.performClear(false, "local_schedule_queue", "day_plan", "tags", "schedule_blocks", "focus_sessions", "local_active_sessions", "local_alarm_state", "daily_climate_log", "coin_entries", "outbox_sync_queue", "world")
  }

  protected override fun getRequiredTypeConverterClasses(): Map<KClass<*>, List<KClass<*>>> {
    val _typeConvertersMap: MutableMap<KClass<*>, List<KClass<*>>> = mutableMapOf()
    _typeConvertersMap.put(BambooDao::class, BambooDao_Impl.getRequiredConverters())
    return _typeConvertersMap
  }

  public override fun getRequiredAutoMigrationSpecClasses(): Set<KClass<out AutoMigrationSpec>> {
    val _autoMigrationSpecsSet: MutableSet<KClass<out AutoMigrationSpec>> = mutableSetOf()
    return _autoMigrationSpecsSet
  }

  public override fun createAutoMigrations(autoMigrationSpecs: Map<KClass<out AutoMigrationSpec>, AutoMigrationSpec>): List<Migration> {
    val _autoMigrations: MutableList<Migration> = mutableListOf()
    return _autoMigrations
  }

  public override fun dao(): BambooDao = _bambooDao.value
}
