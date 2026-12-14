package com.riziuzi.bamboo.`data`

import androidx.room.EntityDeleteOrUpdateAdapter
import androidx.room.EntityInsertAdapter
import androidx.room.EntityUpsertAdapter
import androidx.room.RoomDatabase
import androidx.room.coroutines.createFlow
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.getTotalChangedRows
import androidx.room.util.performInTransactionSuspending
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import javax.`annotation`.processing.Generated
import kotlin.Boolean
import kotlin.Double
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.Flow

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class BambooDao_Impl(
  __db: RoomDatabase,
) : BambooDao() {
  private val __db: RoomDatabase

  private val __insertAdapterOfBlockRow: EntityInsertAdapter<BlockRow>

  private val __insertAdapterOfSessionRow: EntityInsertAdapter<SessionRow>

  private val __insertAdapterOfCoinRow: EntityInsertAdapter<CoinRow>

  private val __insertAdapterOfOutboxRow: EntityInsertAdapter<OutboxRow>

  private val __insertAdapterOfPlanItem: EntityInsertAdapter<PlanItem>

  private val __insertAdapterOfTagRow: EntityInsertAdapter<TagRow>

  private val __updateAdapterOfBlockRow: EntityDeleteOrUpdateAdapter<BlockRow>

  private val __upsertAdapterOfActiveRow: EntityUpsertAdapter<ActiveRow>

  private val __upsertAdapterOfAlarmRow: EntityUpsertAdapter<AlarmRow>

  private val __upsertAdapterOfPlannedBlock: EntityUpsertAdapter<PlannedBlock>

  private val __upsertAdapterOfWorldRow: EntityUpsertAdapter<WorldRow>

  private val __upsertAdapterOfClimateRow: EntityUpsertAdapter<ClimateRow>
  init {
    this.__db = __db
    this.__insertAdapterOfBlockRow = object : EntityInsertAdapter<BlockRow>() {
      protected override fun createQuery(): String = "INSERT OR IGNORE INTO `schedule_blocks` (`clientEventId`,`queueId`,`blockType`,`habitDay`,`slotBucket`,`plannedMinutes`,`targetSessions`,`completedSessions`,`status`,`endReason`,`startedAtUtc`,`endedAtUtc`,`timezone`,`sessionMs`,`wakeDelaySeconds`,`lockBreachCount`,`schemaVersion`,`ruleVersion`,`syncState`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: BlockRow) {
        statement.bindText(1, entity.clientEventId)
        val _tmpQueueId: String? = entity.queueId
        if (_tmpQueueId == null) {
          statement.bindNull(2)
        } else {
          statement.bindText(2, _tmpQueueId)
        }
        statement.bindText(3, entity.blockType)
        statement.bindText(4, entity.habitDay)
        statement.bindText(5, entity.slotBucket)
        statement.bindLong(6, entity.plannedMinutes.toLong())
        statement.bindLong(7, entity.targetSessions.toLong())
        statement.bindLong(8, entity.completedSessions.toLong())
        statement.bindText(9, entity.status)
        val _tmpEndReason: String? = entity.endReason
        if (_tmpEndReason == null) {
          statement.bindNull(10)
        } else {
          statement.bindText(10, _tmpEndReason)
        }
        statement.bindLong(11, entity.startedAtUtc)
        val _tmpEndedAtUtc: Long? = entity.endedAtUtc
        if (_tmpEndedAtUtc == null) {
          statement.bindNull(12)
        } else {
          statement.bindLong(12, _tmpEndedAtUtc)
        }
        statement.bindText(13, entity.timezone)
        statement.bindLong(14, entity.sessionMs)
        val _tmpWakeDelaySeconds: Int? = entity.wakeDelaySeconds
        if (_tmpWakeDelaySeconds == null) {
          statement.bindNull(15)
        } else {
          statement.bindLong(15, _tmpWakeDelaySeconds.toLong())
        }
        statement.bindLong(16, entity.lockBreachCount.toLong())
        statement.bindLong(17, entity.schemaVersion.toLong())
        statement.bindLong(18, entity.ruleVersion.toLong())
        statement.bindText(19, entity.syncState)
      }
    }
    this.__insertAdapterOfSessionRow = object : EntityInsertAdapter<SessionRow>() {
      protected override fun createQuery(): String = "INSERT OR IGNORE INTO `focus_sessions` (`blockId`,`sessionIndex`,`subjectTag`,`heardText`,`cameraVerified`,`responseLatencyMs`,`mood`,`subjectConfirmed`,`coinsAwarded`,`completedAtUtc`,`schemaVersion`,`ruleVersion`,`syncState`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: SessionRow) {
        statement.bindText(1, entity.blockId)
        statement.bindLong(2, entity.sessionIndex.toLong())
        val _tmpSubjectTag: String? = entity.subjectTag
        if (_tmpSubjectTag == null) {
          statement.bindNull(3)
        } else {
          statement.bindText(3, _tmpSubjectTag)
        }
        val _tmpHeardText: String? = entity.heardText
        if (_tmpHeardText == null) {
          statement.bindNull(4)
        } else {
          statement.bindText(4, _tmpHeardText)
        }
        val _tmp: Int = if (entity.cameraVerified) 1 else 0
        statement.bindLong(5, _tmp.toLong())
        val _tmpResponseLatencyMs: Int? = entity.responseLatencyMs
        if (_tmpResponseLatencyMs == null) {
          statement.bindNull(6)
        } else {
          statement.bindLong(6, _tmpResponseLatencyMs.toLong())
        }
        val _tmpMood: Int? = entity.mood
        if (_tmpMood == null) {
          statement.bindNull(7)
        } else {
          statement.bindLong(7, _tmpMood.toLong())
        }
        val _tmp_1: Int = if (entity.subjectConfirmed) 1 else 0
        statement.bindLong(8, _tmp_1.toLong())
        statement.bindLong(9, entity.coinsAwarded.toLong())
        statement.bindLong(10, entity.completedAtUtc)
        statement.bindLong(11, entity.schemaVersion.toLong())
        statement.bindLong(12, entity.ruleVersion.toLong())
        statement.bindText(13, entity.syncState)
      }
    }
    this.__insertAdapterOfCoinRow = object : EntityInsertAdapter<CoinRow>() {
      protected override fun createQuery(): String = "INSERT OR IGNORE INTO `coin_entries` (`id`,`amount`,`reason`,`refId`,`habitDay`,`createdAtUtc`,`ruleVersion`,`confirmed`) VALUES (?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: CoinRow) {
        statement.bindText(1, entity.id)
        statement.bindLong(2, entity.amount.toLong())
        statement.bindText(3, entity.reason)
        val _tmpRefId: String? = entity.refId
        if (_tmpRefId == null) {
          statement.bindNull(4)
        } else {
          statement.bindText(4, _tmpRefId)
        }
        statement.bindText(5, entity.habitDay)
        statement.bindLong(6, entity.createdAtUtc)
        statement.bindLong(7, entity.ruleVersion.toLong())
        val _tmp: Int = if (entity.confirmed) 1 else 0
        statement.bindLong(8, _tmp.toLong())
      }
    }
    this.__insertAdapterOfOutboxRow = object : EntityInsertAdapter<OutboxRow>() {
      protected override fun createQuery(): String = "INSERT OR ABORT INTO `outbox_sync_queue` (`id`,`clientEventId`,`kind`,`payloadJson`,`attempts`,`nextRetryAtUtc`,`createdAtUtc`) VALUES (nullif(?, 0),?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: OutboxRow) {
        statement.bindLong(1, entity.id)
        statement.bindText(2, entity.clientEventId)
        statement.bindText(3, entity.kind)
        statement.bindText(4, entity.payloadJson)
        statement.bindLong(5, entity.attempts.toLong())
        statement.bindLong(6, entity.nextRetryAtUtc)
        statement.bindLong(7, entity.createdAtUtc)
      }
    }
    this.__insertAdapterOfPlanItem = object : EntityInsertAdapter<PlanItem>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `day_plan` (`id`,`blockType`,`startMinute`,`minutes`,`nap`,`createdAtUtc`) VALUES (?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: PlanItem) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.blockType)
        statement.bindLong(3, entity.startMinute.toLong())
        statement.bindLong(4, entity.minutes.toLong())
        val _tmp: Int = if (entity.nap) 1 else 0
        statement.bindLong(5, _tmp.toLong())
        statement.bindLong(6, entity.createdAtUtc)
      }
    }
    this.__insertAdapterOfTagRow = object : EntityInsertAdapter<TagRow>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `tags` (`id`,`name`,`color`,`archived`,`sortOrder`,`createdAtUtc`) VALUES (?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: TagRow) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.name)
        statement.bindLong(3, entity.color.toLong())
        val _tmp: Int = if (entity.archived) 1 else 0
        statement.bindLong(4, _tmp.toLong())
        statement.bindLong(5, entity.sortOrder.toLong())
        statement.bindLong(6, entity.createdAtUtc)
      }
    }
    this.__updateAdapterOfBlockRow = object : EntityDeleteOrUpdateAdapter<BlockRow>() {
      protected override fun createQuery(): String = "UPDATE OR ABORT `schedule_blocks` SET `clientEventId` = ?,`queueId` = ?,`blockType` = ?,`habitDay` = ?,`slotBucket` = ?,`plannedMinutes` = ?,`targetSessions` = ?,`completedSessions` = ?,`status` = ?,`endReason` = ?,`startedAtUtc` = ?,`endedAtUtc` = ?,`timezone` = ?,`sessionMs` = ?,`wakeDelaySeconds` = ?,`lockBreachCount` = ?,`schemaVersion` = ?,`ruleVersion` = ?,`syncState` = ? WHERE `clientEventId` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: BlockRow) {
        statement.bindText(1, entity.clientEventId)
        val _tmpQueueId: String? = entity.queueId
        if (_tmpQueueId == null) {
          statement.bindNull(2)
        } else {
          statement.bindText(2, _tmpQueueId)
        }
        statement.bindText(3, entity.blockType)
        statement.bindText(4, entity.habitDay)
        statement.bindText(5, entity.slotBucket)
        statement.bindLong(6, entity.plannedMinutes.toLong())
        statement.bindLong(7, entity.targetSessions.toLong())
        statement.bindLong(8, entity.completedSessions.toLong())
        statement.bindText(9, entity.status)
        val _tmpEndReason: String? = entity.endReason
        if (_tmpEndReason == null) {
          statement.bindNull(10)
        } else {
          statement.bindText(10, _tmpEndReason)
        }
        statement.bindLong(11, entity.startedAtUtc)
        val _tmpEndedAtUtc: Long? = entity.endedAtUtc
        if (_tmpEndedAtUtc == null) {
          statement.bindNull(12)
        } else {
          statement.bindLong(12, _tmpEndedAtUtc)
        }
        statement.bindText(13, entity.timezone)
        statement.bindLong(14, entity.sessionMs)
        val _tmpWakeDelaySeconds: Int? = entity.wakeDelaySeconds
        if (_tmpWakeDelaySeconds == null) {
          statement.bindNull(15)
        } else {
          statement.bindLong(15, _tmpWakeDelaySeconds.toLong())
        }
        statement.bindLong(16, entity.lockBreachCount.toLong())
        statement.bindLong(17, entity.schemaVersion.toLong())
        statement.bindLong(18, entity.ruleVersion.toLong())
        statement.bindText(19, entity.syncState)
        statement.bindText(20, entity.clientEventId)
      }
    }
    this.__upsertAdapterOfActiveRow = EntityUpsertAdapter<ActiveRow>(object : EntityInsertAdapter<ActiveRow>() {
      protected override fun createQuery(): String = "INSERT INTO `local_active_sessions` (`slot`,`blockId`,`sessionIndex`,`sessionEndsAtUtc`,`awaitingVoiceReply`,`askedAtUtc`) VALUES (?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: ActiveRow) {
        statement.bindLong(1, entity.slot.toLong())
        statement.bindText(2, entity.blockId)
        statement.bindLong(3, entity.sessionIndex.toLong())
        statement.bindLong(4, entity.sessionEndsAtUtc)
        val _tmp: Int = if (entity.awaitingVoiceReply) 1 else 0
        statement.bindLong(5, _tmp.toLong())
        val _tmpAskedAtUtc: Long? = entity.askedAtUtc
        if (_tmpAskedAtUtc == null) {
          statement.bindNull(6)
        } else {
          statement.bindLong(6, _tmpAskedAtUtc)
        }
      }
    }, object : EntityDeleteOrUpdateAdapter<ActiveRow>() {
      protected override fun createQuery(): String = "UPDATE `local_active_sessions` SET `slot` = ?,`blockId` = ?,`sessionIndex` = ?,`sessionEndsAtUtc` = ?,`awaitingVoiceReply` = ?,`askedAtUtc` = ? WHERE `slot` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: ActiveRow) {
        statement.bindLong(1, entity.slot.toLong())
        statement.bindText(2, entity.blockId)
        statement.bindLong(3, entity.sessionIndex.toLong())
        statement.bindLong(4, entity.sessionEndsAtUtc)
        val _tmp: Int = if (entity.awaitingVoiceReply) 1 else 0
        statement.bindLong(5, _tmp.toLong())
        val _tmpAskedAtUtc: Long? = entity.askedAtUtc
        if (_tmpAskedAtUtc == null) {
          statement.bindNull(6)
        } else {
          statement.bindLong(6, _tmpAskedAtUtc)
        }
        statement.bindLong(7, entity.slot.toLong())
      }
    })
    this.__upsertAdapterOfAlarmRow = EntityUpsertAdapter<AlarmRow>(object : EntityInsertAdapter<AlarmRow>() {
      protected override fun createQuery(): String = "INSERT INTO `local_alarm_state` (`requestCode`,`blockId`,`queueId`,`fireAtUtc`,`kind`) VALUES (?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: AlarmRow) {
        statement.bindLong(1, entity.requestCode.toLong())
        val _tmpBlockId: String? = entity.blockId
        if (_tmpBlockId == null) {
          statement.bindNull(2)
        } else {
          statement.bindText(2, _tmpBlockId)
        }
        val _tmpQueueId: String? = entity.queueId
        if (_tmpQueueId == null) {
          statement.bindNull(3)
        } else {
          statement.bindText(3, _tmpQueueId)
        }
        statement.bindLong(4, entity.fireAtUtc)
        statement.bindText(5, entity.kind)
      }
    }, object : EntityDeleteOrUpdateAdapter<AlarmRow>() {
      protected override fun createQuery(): String = "UPDATE `local_alarm_state` SET `requestCode` = ?,`blockId` = ?,`queueId` = ?,`fireAtUtc` = ?,`kind` = ? WHERE `requestCode` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: AlarmRow) {
        statement.bindLong(1, entity.requestCode.toLong())
        val _tmpBlockId: String? = entity.blockId
        if (_tmpBlockId == null) {
          statement.bindNull(2)
        } else {
          statement.bindText(2, _tmpBlockId)
        }
        val _tmpQueueId: String? = entity.queueId
        if (_tmpQueueId == null) {
          statement.bindNull(3)
        } else {
          statement.bindText(3, _tmpQueueId)
        }
        statement.bindLong(4, entity.fireAtUtc)
        statement.bindText(5, entity.kind)
        statement.bindLong(6, entity.requestCode.toLong())
      }
    })
    this.__upsertAdapterOfPlannedBlock = EntityUpsertAdapter<PlannedBlock>(object : EntityInsertAdapter<PlannedBlock>() {
      protected override fun createQuery(): String = "INSERT INTO `local_schedule_queue` (`id`,`blockType`,`habitDay`,`slotBucket`,`plannedStartUtc`,`plannedEndUtc`,`targetSessions`,`timezone`,`createdAtUtc`,`uploaded`) VALUES (?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: PlannedBlock) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.blockType)
        statement.bindText(3, entity.habitDay)
        statement.bindText(4, entity.slotBucket)
        statement.bindLong(5, entity.plannedStartUtc)
        statement.bindLong(6, entity.plannedEndUtc)
        statement.bindLong(7, entity.targetSessions.toLong())
        statement.bindText(8, entity.timezone)
        statement.bindLong(9, entity.createdAtUtc)
        val _tmp: Int = if (entity.uploaded) 1 else 0
        statement.bindLong(10, _tmp.toLong())
      }
    }, object : EntityDeleteOrUpdateAdapter<PlannedBlock>() {
      protected override fun createQuery(): String = "UPDATE `local_schedule_queue` SET `id` = ?,`blockType` = ?,`habitDay` = ?,`slotBucket` = ?,`plannedStartUtc` = ?,`plannedEndUtc` = ?,`targetSessions` = ?,`timezone` = ?,`createdAtUtc` = ?,`uploaded` = ? WHERE `id` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: PlannedBlock) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.blockType)
        statement.bindText(3, entity.habitDay)
        statement.bindText(4, entity.slotBucket)
        statement.bindLong(5, entity.plannedStartUtc)
        statement.bindLong(6, entity.plannedEndUtc)
        statement.bindLong(7, entity.targetSessions.toLong())
        statement.bindText(8, entity.timezone)
        statement.bindLong(9, entity.createdAtUtc)
        val _tmp: Int = if (entity.uploaded) 1 else 0
        statement.bindLong(10, _tmp.toLong())
        statement.bindText(11, entity.id)
      }
    })
    this.__upsertAdapterOfWorldRow = EntityUpsertAdapter<WorldRow>(object : EntityInsertAdapter<WorldRow>() {
      protected override fun createQuery(): String = "INSERT INTO `world` (`worldId`,`worldSeed`,`status`,`firstDay`,`islandTier`,`speciesTier`,`checkpoint`,`checkpointAtUtc`,`createdAtUtc`) VALUES (?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: WorldRow) {
        statement.bindText(1, entity.worldId)
        statement.bindLong(2, entity.worldSeed)
        statement.bindText(3, entity.status)
        statement.bindText(4, entity.firstDay)
        statement.bindLong(5, entity.islandTier.toLong())
        statement.bindLong(6, entity.speciesTier.toLong())
        statement.bindText(7, entity.checkpoint)
        statement.bindLong(8, entity.checkpointAtUtc)
        statement.bindLong(9, entity.createdAtUtc)
      }
    }, object : EntityDeleteOrUpdateAdapter<WorldRow>() {
      protected override fun createQuery(): String = "UPDATE `world` SET `worldId` = ?,`worldSeed` = ?,`status` = ?,`firstDay` = ?,`islandTier` = ?,`speciesTier` = ?,`checkpoint` = ?,`checkpointAtUtc` = ?,`createdAtUtc` = ? WHERE `worldId` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: WorldRow) {
        statement.bindText(1, entity.worldId)
        statement.bindLong(2, entity.worldSeed)
        statement.bindText(3, entity.status)
        statement.bindText(4, entity.firstDay)
        statement.bindLong(5, entity.islandTier.toLong())
        statement.bindLong(6, entity.speciesTier.toLong())
        statement.bindText(7, entity.checkpoint)
        statement.bindLong(8, entity.checkpointAtUtc)
        statement.bindLong(9, entity.createdAtUtc)
        statement.bindText(10, entity.worldId)
      }
    })
    this.__upsertAdapterOfClimateRow = EntityUpsertAdapter<ClimateRow>(object : EntityInsertAdapter<ClimateRow>() {
      protected override fun createQuery(): String = "INSERT INTO `daily_climate_log` (`worldId`,`habitDay`,`sunVal`,`rainVal`,`coolVal`,`outcome`,`stress`,`facts`,`basis`,`ruleVersion`,`evaluatedAtUtc`,`confirmed`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: ClimateRow) {
        statement.bindText(1, entity.worldId)
        statement.bindText(2, entity.habitDay)
        val _tmpSunVal: Double? = entity.sunVal
        if (_tmpSunVal == null) {
          statement.bindNull(3)
        } else {
          statement.bindDouble(3, _tmpSunVal)
        }
        val _tmpRainVal: Double? = entity.rainVal
        if (_tmpRainVal == null) {
          statement.bindNull(4)
        } else {
          statement.bindDouble(4, _tmpRainVal)
        }
        val _tmpCoolVal: Double? = entity.coolVal
        if (_tmpCoolVal == null) {
          statement.bindNull(5)
        } else {
          statement.bindDouble(5, _tmpCoolVal)
        }
        statement.bindText(6, entity.outcome)
        statement.bindText(7, entity.stress)
        statement.bindText(8, entity.facts)
        statement.bindText(9, entity.basis)
        statement.bindLong(10, entity.ruleVersion.toLong())
        statement.bindLong(11, entity.evaluatedAtUtc)
        val _tmp: Int = if (entity.confirmed) 1 else 0
        statement.bindLong(12, _tmp.toLong())
      }
    }, object : EntityDeleteOrUpdateAdapter<ClimateRow>() {
      protected override fun createQuery(): String = "UPDATE `daily_climate_log` SET `worldId` = ?,`habitDay` = ?,`sunVal` = ?,`rainVal` = ?,`coolVal` = ?,`outcome` = ?,`stress` = ?,`facts` = ?,`basis` = ?,`ruleVersion` = ?,`evaluatedAtUtc` = ?,`confirmed` = ? WHERE `worldId` = ? AND `habitDay` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: ClimateRow) {
        statement.bindText(1, entity.worldId)
        statement.bindText(2, entity.habitDay)
        val _tmpSunVal: Double? = entity.sunVal
        if (_tmpSunVal == null) {
          statement.bindNull(3)
        } else {
          statement.bindDouble(3, _tmpSunVal)
        }
        val _tmpRainVal: Double? = entity.rainVal
        if (_tmpRainVal == null) {
          statement.bindNull(4)
        } else {
          statement.bindDouble(4, _tmpRainVal)
        }
        val _tmpCoolVal: Double? = entity.coolVal
        if (_tmpCoolVal == null) {
          statement.bindNull(5)
        } else {
          statement.bindDouble(5, _tmpCoolVal)
        }
        statement.bindText(6, entity.outcome)
        statement.bindText(7, entity.stress)
        statement.bindText(8, entity.facts)
        statement.bindText(9, entity.basis)
        statement.bindLong(10, entity.ruleVersion.toLong())
        statement.bindLong(11, entity.evaluatedAtUtc)
        val _tmp: Int = if (entity.confirmed) 1 else 0
        statement.bindLong(12, _tmp.toLong())
        statement.bindText(13, entity.worldId)
        statement.bindText(14, entity.habitDay)
      }
    })
  }

  public override suspend fun insertBlock(b: BlockRow): Long = performSuspending(__db, false, true) { _connection ->
    val _result: Long = __insertAdapterOfBlockRow.insertAndReturnId(_connection, b)
    _result
  }

  public override suspend fun insertSession(s: SessionRow): Long = performSuspending(__db, false, true) { _connection ->
    val _result: Long = __insertAdapterOfSessionRow.insertAndReturnId(_connection, s)
    _result
  }

  public override suspend fun insertCoin(c: CoinRow): Long = performSuspending(__db, false, true) { _connection ->
    val _result: Long = __insertAdapterOfCoinRow.insertAndReturnId(_connection, c)
    _result
  }

  public override suspend fun enqueue(o: OutboxRow): Long = performSuspending(__db, false, true) { _connection ->
    val _result: Long = __insertAdapterOfOutboxRow.insertAndReturnId(_connection, o)
    _result
  }

  public override suspend fun putPlanItem(p: PlanItem): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfPlanItem.insert(_connection, p)
  }

  public override suspend fun putTag(t: TagRow): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfTagRow.insert(_connection, t)
  }

  public override suspend fun insertBlocks(b: List<BlockRow>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfBlockRow.insert(_connection, b)
  }

  public override suspend fun insertSessions(s: List<SessionRow>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfSessionRow.insert(_connection, s)
  }

  public override suspend fun insertCoins(c: List<CoinRow>): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfCoinRow.insert(_connection, c)
  }

  public override suspend fun updateBlock(b: BlockRow): Unit = performSuspending(__db, false, true) { _connection ->
    __updateAdapterOfBlockRow.handle(_connection, b)
  }

  public override suspend fun discardBlock(id: String, now: Long): Unit = performInTransactionSuspending(__db) {
    super@BambooDao_Impl.discardBlock(id, now)
  }

  public override suspend fun insertMade(
    blocks: List<BlockRow>,
    sessions: List<SessionRow>,
    coins: List<CoinRow>,
  ): Unit = performInTransactionSuspending(__db) {
    super@BambooDao_Impl.insertMade(blocks, sessions, coins)
  }

  public override suspend fun resetCopy(
    world: WorldRow,
    plan: List<PlanItem>,
    tags: List<TagRow>,
  ): Unit = performInTransactionSuspending(__db) {
    super@BambooDao_Impl.resetCopy(world, plan, tags)
  }

  public override suspend fun shiftAll(days: Int, emptyCheckpoint: String): Unit = performInTransactionSuspending(__db) {
    super@BambooDao_Impl.shiftAll(days, emptyCheckpoint)
  }

  public override suspend fun replaceClimate(worldId: String, rows: List<ClimateRow>): Unit = performInTransactionSuspending(__db) {
    super@BambooDao_Impl.replaceClimate(worldId, rows)
  }

  public override suspend fun replaceWorld(w: WorldRow): Unit = performInTransactionSuspending(__db) {
    super@BambooDao_Impl.replaceWorld(w)
  }

  public override suspend fun createWorld(w: WorldRow, letter: OutboxRow): Unit = performInTransactionSuspending(__db) {
    super@BambooDao_Impl.createWorld(w, letter)
  }

  public override suspend fun recordSession(
    s: SessionRow,
    coin: CoinRow?,
    block: BlockRow,
    letters: List<OutboxRow>,
  ): Boolean = performInTransactionSuspending(__db) {
    super@BambooDao_Impl.recordSession(s, coin, block, letters)
  }

  public override suspend fun setActive(a: ActiveRow): Unit = performSuspending(__db, false, true) { _connection ->
    __upsertAdapterOfActiveRow.upsert(_connection, a)
  }

  public override suspend fun putAlarm(a: AlarmRow): Unit = performSuspending(__db, false, true) { _connection ->
    __upsertAdapterOfAlarmRow.upsert(_connection, a)
  }

  public override suspend fun putPlanned(p: PlannedBlock): Unit = performSuspending(__db, false, true) { _connection ->
    __upsertAdapterOfPlannedBlock.upsert(_connection, p)
  }

  public override suspend fun putWorld(w: WorldRow): Unit = performSuspending(__db, false, true) { _connection ->
    __upsertAdapterOfWorldRow.upsert(_connection, w)
  }

  public override suspend fun putClimate(rows: List<ClimateRow>): Unit = performSuspending(__db, false, true) { _connection ->
    __upsertAdapterOfClimateRow.upsert(_connection, rows)
  }

  public override suspend fun block(id: String): BlockRow? {
    val _sql: String = "SELECT * FROM schedule_blocks WHERE clientEventId = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: BlockRow?
        if (_stmt.step()) {
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _result = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun blockFlow(id: String): Flow<BlockRow?> {
    val _sql: String = "SELECT * FROM schedule_blocks WHERE clientEventId = ?"
    return createFlow(__db, false, arrayOf("schedule_blocks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: BlockRow?
        if (_stmt.step()) {
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _result = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun runningBlock(): BlockRow? {
    val _sql: String = "SELECT * FROM schedule_blocks WHERE status = 'IN_PROGRESS' ORDER BY startedAtUtc DESC LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: BlockRow?
        if (_stmt.step()) {
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _result = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun runningBlockOf(type: String): BlockRow? {
    val _sql: String = "SELECT * FROM schedule_blocks WHERE status = 'IN_PROGRESS' AND blockType = ? ORDER BY startedAtUtc DESC LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, type)
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: BlockRow?
        if (_stmt.step()) {
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _result = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun blocksOn(day: String): Flow<List<BlockRow>> {
    val _sql: String = "SELECT * FROM schedule_blocks WHERE habitDay = ? ORDER BY startedAtUtc"
    return createFlow(__db, false, arrayOf("schedule_blocks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, day)
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: MutableList<BlockRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: BlockRow
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _item = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun blocksSince(fromDay: String): Flow<List<BlockRow>> {
    val _sql: String = "SELECT * FROM schedule_blocks WHERE habitDay >= ? ORDER BY startedAtUtc"
    return createFlow(__db, false, arrayOf("schedule_blocks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: MutableList<BlockRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: BlockRow
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _item = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun latestBlock(): Flow<BlockRow?> {
    val _sql: String = "SELECT * FROM schedule_blocks ORDER BY (status = 'IN_PROGRESS') DESC, COALESCE(endedAtUtc, startedAtUtc) DESC LIMIT 1"
    return createFlow(__db, false, arrayOf("schedule_blocks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: BlockRow?
        if (_stmt.step()) {
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _result = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun sessionsOf(blockId: String): List<SessionRow> {
    val _sql: String = "SELECT * FROM focus_sessions WHERE blockId = ? ORDER BY sessionIndex"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, blockId)
        val _columnIndexOfBlockId: Int = getColumnIndexOrThrow(_stmt, "blockId")
        val _columnIndexOfSessionIndex: Int = getColumnIndexOrThrow(_stmt, "sessionIndex")
        val _columnIndexOfSubjectTag: Int = getColumnIndexOrThrow(_stmt, "subjectTag")
        val _columnIndexOfHeardText: Int = getColumnIndexOrThrow(_stmt, "heardText")
        val _columnIndexOfCameraVerified: Int = getColumnIndexOrThrow(_stmt, "cameraVerified")
        val _columnIndexOfResponseLatencyMs: Int = getColumnIndexOrThrow(_stmt, "responseLatencyMs")
        val _columnIndexOfMood: Int = getColumnIndexOrThrow(_stmt, "mood")
        val _columnIndexOfSubjectConfirmed: Int = getColumnIndexOrThrow(_stmt, "subjectConfirmed")
        val _columnIndexOfCoinsAwarded: Int = getColumnIndexOrThrow(_stmt, "coinsAwarded")
        val _columnIndexOfCompletedAtUtc: Int = getColumnIndexOrThrow(_stmt, "completedAtUtc")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: MutableList<SessionRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: SessionRow
          val _tmpBlockId: String
          _tmpBlockId = _stmt.getText(_columnIndexOfBlockId)
          val _tmpSessionIndex: Int
          _tmpSessionIndex = _stmt.getLong(_columnIndexOfSessionIndex).toInt()
          val _tmpSubjectTag: String?
          if (_stmt.isNull(_columnIndexOfSubjectTag)) {
            _tmpSubjectTag = null
          } else {
            _tmpSubjectTag = _stmt.getText(_columnIndexOfSubjectTag)
          }
          val _tmpHeardText: String?
          if (_stmt.isNull(_columnIndexOfHeardText)) {
            _tmpHeardText = null
          } else {
            _tmpHeardText = _stmt.getText(_columnIndexOfHeardText)
          }
          val _tmpCameraVerified: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfCameraVerified).toInt()
          _tmpCameraVerified = _tmp != 0
          val _tmpResponseLatencyMs: Int?
          if (_stmt.isNull(_columnIndexOfResponseLatencyMs)) {
            _tmpResponseLatencyMs = null
          } else {
            _tmpResponseLatencyMs = _stmt.getLong(_columnIndexOfResponseLatencyMs).toInt()
          }
          val _tmpMood: Int?
          if (_stmt.isNull(_columnIndexOfMood)) {
            _tmpMood = null
          } else {
            _tmpMood = _stmt.getLong(_columnIndexOfMood).toInt()
          }
          val _tmpSubjectConfirmed: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfSubjectConfirmed).toInt()
          _tmpSubjectConfirmed = _tmp_1 != 0
          val _tmpCoinsAwarded: Int
          _tmpCoinsAwarded = _stmt.getLong(_columnIndexOfCoinsAwarded).toInt()
          val _tmpCompletedAtUtc: Long
          _tmpCompletedAtUtc = _stmt.getLong(_columnIndexOfCompletedAtUtc)
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _item = SessionRow(_tmpBlockId,_tmpSessionIndex,_tmpSubjectTag,_tmpHeardText,_tmpCameraVerified,_tmpResponseLatencyMs,_tmpMood,_tmpSubjectConfirmed,_tmpCoinsAwarded,_tmpCompletedAtUtc,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun sessionsOfFlow(blockId: String): Flow<List<SessionRow>> {
    val _sql: String = "SELECT * FROM focus_sessions WHERE blockId = ? ORDER BY sessionIndex"
    return createFlow(__db, false, arrayOf("focus_sessions")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, blockId)
        val _columnIndexOfBlockId: Int = getColumnIndexOrThrow(_stmt, "blockId")
        val _columnIndexOfSessionIndex: Int = getColumnIndexOrThrow(_stmt, "sessionIndex")
        val _columnIndexOfSubjectTag: Int = getColumnIndexOrThrow(_stmt, "subjectTag")
        val _columnIndexOfHeardText: Int = getColumnIndexOrThrow(_stmt, "heardText")
        val _columnIndexOfCameraVerified: Int = getColumnIndexOrThrow(_stmt, "cameraVerified")
        val _columnIndexOfResponseLatencyMs: Int = getColumnIndexOrThrow(_stmt, "responseLatencyMs")
        val _columnIndexOfMood: Int = getColumnIndexOrThrow(_stmt, "mood")
        val _columnIndexOfSubjectConfirmed: Int = getColumnIndexOrThrow(_stmt, "subjectConfirmed")
        val _columnIndexOfCoinsAwarded: Int = getColumnIndexOrThrow(_stmt, "coinsAwarded")
        val _columnIndexOfCompletedAtUtc: Int = getColumnIndexOrThrow(_stmt, "completedAtUtc")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: MutableList<SessionRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: SessionRow
          val _tmpBlockId: String
          _tmpBlockId = _stmt.getText(_columnIndexOfBlockId)
          val _tmpSessionIndex: Int
          _tmpSessionIndex = _stmt.getLong(_columnIndexOfSessionIndex).toInt()
          val _tmpSubjectTag: String?
          if (_stmt.isNull(_columnIndexOfSubjectTag)) {
            _tmpSubjectTag = null
          } else {
            _tmpSubjectTag = _stmt.getText(_columnIndexOfSubjectTag)
          }
          val _tmpHeardText: String?
          if (_stmt.isNull(_columnIndexOfHeardText)) {
            _tmpHeardText = null
          } else {
            _tmpHeardText = _stmt.getText(_columnIndexOfHeardText)
          }
          val _tmpCameraVerified: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfCameraVerified).toInt()
          _tmpCameraVerified = _tmp != 0
          val _tmpResponseLatencyMs: Int?
          if (_stmt.isNull(_columnIndexOfResponseLatencyMs)) {
            _tmpResponseLatencyMs = null
          } else {
            _tmpResponseLatencyMs = _stmt.getLong(_columnIndexOfResponseLatencyMs).toInt()
          }
          val _tmpMood: Int?
          if (_stmt.isNull(_columnIndexOfMood)) {
            _tmpMood = null
          } else {
            _tmpMood = _stmt.getLong(_columnIndexOfMood).toInt()
          }
          val _tmpSubjectConfirmed: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfSubjectConfirmed).toInt()
          _tmpSubjectConfirmed = _tmp_1 != 0
          val _tmpCoinsAwarded: Int
          _tmpCoinsAwarded = _stmt.getLong(_columnIndexOfCoinsAwarded).toInt()
          val _tmpCompletedAtUtc: Long
          _tmpCompletedAtUtc = _stmt.getLong(_columnIndexOfCompletedAtUtc)
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _item = SessionRow(_tmpBlockId,_tmpSessionIndex,_tmpSubjectTag,_tmpHeardText,_tmpCameraVerified,_tmpResponseLatencyMs,_tmpMood,_tmpSubjectConfirmed,_tmpCoinsAwarded,_tmpCompletedAtUtc,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun sessionsSince(fromDay: String): Flow<List<SessionRow>> {
    val _sql: String = "SELECT s.* FROM focus_sessions s JOIN schedule_blocks b ON b.clientEventId = s.blockId WHERE b.habitDay >= ? ORDER BY s.completedAtUtc"
    return createFlow(__db, false, arrayOf("focus_sessions", "schedule_blocks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        val _columnIndexOfBlockId: Int = getColumnIndexOrThrow(_stmt, "blockId")
        val _columnIndexOfSessionIndex: Int = getColumnIndexOrThrow(_stmt, "sessionIndex")
        val _columnIndexOfSubjectTag: Int = getColumnIndexOrThrow(_stmt, "subjectTag")
        val _columnIndexOfHeardText: Int = getColumnIndexOrThrow(_stmt, "heardText")
        val _columnIndexOfCameraVerified: Int = getColumnIndexOrThrow(_stmt, "cameraVerified")
        val _columnIndexOfResponseLatencyMs: Int = getColumnIndexOrThrow(_stmt, "responseLatencyMs")
        val _columnIndexOfMood: Int = getColumnIndexOrThrow(_stmt, "mood")
        val _columnIndexOfSubjectConfirmed: Int = getColumnIndexOrThrow(_stmt, "subjectConfirmed")
        val _columnIndexOfCoinsAwarded: Int = getColumnIndexOrThrow(_stmt, "coinsAwarded")
        val _columnIndexOfCompletedAtUtc: Int = getColumnIndexOrThrow(_stmt, "completedAtUtc")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: MutableList<SessionRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: SessionRow
          val _tmpBlockId: String
          _tmpBlockId = _stmt.getText(_columnIndexOfBlockId)
          val _tmpSessionIndex: Int
          _tmpSessionIndex = _stmt.getLong(_columnIndexOfSessionIndex).toInt()
          val _tmpSubjectTag: String?
          if (_stmt.isNull(_columnIndexOfSubjectTag)) {
            _tmpSubjectTag = null
          } else {
            _tmpSubjectTag = _stmt.getText(_columnIndexOfSubjectTag)
          }
          val _tmpHeardText: String?
          if (_stmt.isNull(_columnIndexOfHeardText)) {
            _tmpHeardText = null
          } else {
            _tmpHeardText = _stmt.getText(_columnIndexOfHeardText)
          }
          val _tmpCameraVerified: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfCameraVerified).toInt()
          _tmpCameraVerified = _tmp != 0
          val _tmpResponseLatencyMs: Int?
          if (_stmt.isNull(_columnIndexOfResponseLatencyMs)) {
            _tmpResponseLatencyMs = null
          } else {
            _tmpResponseLatencyMs = _stmt.getLong(_columnIndexOfResponseLatencyMs).toInt()
          }
          val _tmpMood: Int?
          if (_stmt.isNull(_columnIndexOfMood)) {
            _tmpMood = null
          } else {
            _tmpMood = _stmt.getLong(_columnIndexOfMood).toInt()
          }
          val _tmpSubjectConfirmed: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfSubjectConfirmed).toInt()
          _tmpSubjectConfirmed = _tmp_1 != 0
          val _tmpCoinsAwarded: Int
          _tmpCoinsAwarded = _stmt.getLong(_columnIndexOfCoinsAwarded).toInt()
          val _tmpCompletedAtUtc: Long
          _tmpCompletedAtUtc = _stmt.getLong(_columnIndexOfCompletedAtUtc)
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _item = SessionRow(_tmpBlockId,_tmpSessionIndex,_tmpSubjectTag,_tmpHeardText,_tmpCameraVerified,_tmpResponseLatencyMs,_tmpMood,_tmpSubjectConfirmed,_tmpCoinsAwarded,_tmpCompletedAtUtc,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun confirmedSessions(): List<SessionRow> {
    val _sql: String = "SELECT * FROM focus_sessions WHERE subjectConfirmed = 1 AND subjectTag IS NOT NULL ORDER BY completedAtUtc DESC LIMIT 600"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfBlockId: Int = getColumnIndexOrThrow(_stmt, "blockId")
        val _columnIndexOfSessionIndex: Int = getColumnIndexOrThrow(_stmt, "sessionIndex")
        val _columnIndexOfSubjectTag: Int = getColumnIndexOrThrow(_stmt, "subjectTag")
        val _columnIndexOfHeardText: Int = getColumnIndexOrThrow(_stmt, "heardText")
        val _columnIndexOfCameraVerified: Int = getColumnIndexOrThrow(_stmt, "cameraVerified")
        val _columnIndexOfResponseLatencyMs: Int = getColumnIndexOrThrow(_stmt, "responseLatencyMs")
        val _columnIndexOfMood: Int = getColumnIndexOrThrow(_stmt, "mood")
        val _columnIndexOfSubjectConfirmed: Int = getColumnIndexOrThrow(_stmt, "subjectConfirmed")
        val _columnIndexOfCoinsAwarded: Int = getColumnIndexOrThrow(_stmt, "coinsAwarded")
        val _columnIndexOfCompletedAtUtc: Int = getColumnIndexOrThrow(_stmt, "completedAtUtc")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: MutableList<SessionRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: SessionRow
          val _tmpBlockId: String
          _tmpBlockId = _stmt.getText(_columnIndexOfBlockId)
          val _tmpSessionIndex: Int
          _tmpSessionIndex = _stmt.getLong(_columnIndexOfSessionIndex).toInt()
          val _tmpSubjectTag: String?
          if (_stmt.isNull(_columnIndexOfSubjectTag)) {
            _tmpSubjectTag = null
          } else {
            _tmpSubjectTag = _stmt.getText(_columnIndexOfSubjectTag)
          }
          val _tmpHeardText: String?
          if (_stmt.isNull(_columnIndexOfHeardText)) {
            _tmpHeardText = null
          } else {
            _tmpHeardText = _stmt.getText(_columnIndexOfHeardText)
          }
          val _tmpCameraVerified: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfCameraVerified).toInt()
          _tmpCameraVerified = _tmp != 0
          val _tmpResponseLatencyMs: Int?
          if (_stmt.isNull(_columnIndexOfResponseLatencyMs)) {
            _tmpResponseLatencyMs = null
          } else {
            _tmpResponseLatencyMs = _stmt.getLong(_columnIndexOfResponseLatencyMs).toInt()
          }
          val _tmpMood: Int?
          if (_stmt.isNull(_columnIndexOfMood)) {
            _tmpMood = null
          } else {
            _tmpMood = _stmt.getLong(_columnIndexOfMood).toInt()
          }
          val _tmpSubjectConfirmed: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfSubjectConfirmed).toInt()
          _tmpSubjectConfirmed = _tmp_1 != 0
          val _tmpCoinsAwarded: Int
          _tmpCoinsAwarded = _stmt.getLong(_columnIndexOfCoinsAwarded).toInt()
          val _tmpCompletedAtUtc: Long
          _tmpCompletedAtUtc = _stmt.getLong(_columnIndexOfCompletedAtUtc)
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _item = SessionRow(_tmpBlockId,_tmpSessionIndex,_tmpSubjectTag,_tmpHeardText,_tmpCameraVerified,_tmpResponseLatencyMs,_tmpMood,_tmpSubjectConfirmed,_tmpCoinsAwarded,_tmpCompletedAtUtc,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun active(): ActiveRow? {
    val _sql: String = "SELECT * FROM local_active_sessions WHERE slot = 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfSlot: Int = getColumnIndexOrThrow(_stmt, "slot")
        val _columnIndexOfBlockId: Int = getColumnIndexOrThrow(_stmt, "blockId")
        val _columnIndexOfSessionIndex: Int = getColumnIndexOrThrow(_stmt, "sessionIndex")
        val _columnIndexOfSessionEndsAtUtc: Int = getColumnIndexOrThrow(_stmt, "sessionEndsAtUtc")
        val _columnIndexOfAwaitingVoiceReply: Int = getColumnIndexOrThrow(_stmt, "awaitingVoiceReply")
        val _columnIndexOfAskedAtUtc: Int = getColumnIndexOrThrow(_stmt, "askedAtUtc")
        val _result: ActiveRow?
        if (_stmt.step()) {
          val _tmpSlot: Int
          _tmpSlot = _stmt.getLong(_columnIndexOfSlot).toInt()
          val _tmpBlockId: String
          _tmpBlockId = _stmt.getText(_columnIndexOfBlockId)
          val _tmpSessionIndex: Int
          _tmpSessionIndex = _stmt.getLong(_columnIndexOfSessionIndex).toInt()
          val _tmpSessionEndsAtUtc: Long
          _tmpSessionEndsAtUtc = _stmt.getLong(_columnIndexOfSessionEndsAtUtc)
          val _tmpAwaitingVoiceReply: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfAwaitingVoiceReply).toInt()
          _tmpAwaitingVoiceReply = _tmp != 0
          val _tmpAskedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfAskedAtUtc)) {
            _tmpAskedAtUtc = null
          } else {
            _tmpAskedAtUtc = _stmt.getLong(_columnIndexOfAskedAtUtc)
          }
          _result = ActiveRow(_tmpSlot,_tmpBlockId,_tmpSessionIndex,_tmpSessionEndsAtUtc,_tmpAwaitingVoiceReply,_tmpAskedAtUtc)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun activeFlow(): Flow<ActiveRow?> {
    val _sql: String = "SELECT * FROM local_active_sessions WHERE slot = 1"
    return createFlow(__db, false, arrayOf("local_active_sessions")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfSlot: Int = getColumnIndexOrThrow(_stmt, "slot")
        val _columnIndexOfBlockId: Int = getColumnIndexOrThrow(_stmt, "blockId")
        val _columnIndexOfSessionIndex: Int = getColumnIndexOrThrow(_stmt, "sessionIndex")
        val _columnIndexOfSessionEndsAtUtc: Int = getColumnIndexOrThrow(_stmt, "sessionEndsAtUtc")
        val _columnIndexOfAwaitingVoiceReply: Int = getColumnIndexOrThrow(_stmt, "awaitingVoiceReply")
        val _columnIndexOfAskedAtUtc: Int = getColumnIndexOrThrow(_stmt, "askedAtUtc")
        val _result: ActiveRow?
        if (_stmt.step()) {
          val _tmpSlot: Int
          _tmpSlot = _stmt.getLong(_columnIndexOfSlot).toInt()
          val _tmpBlockId: String
          _tmpBlockId = _stmt.getText(_columnIndexOfBlockId)
          val _tmpSessionIndex: Int
          _tmpSessionIndex = _stmt.getLong(_columnIndexOfSessionIndex).toInt()
          val _tmpSessionEndsAtUtc: Long
          _tmpSessionEndsAtUtc = _stmt.getLong(_columnIndexOfSessionEndsAtUtc)
          val _tmpAwaitingVoiceReply: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfAwaitingVoiceReply).toInt()
          _tmpAwaitingVoiceReply = _tmp != 0
          val _tmpAskedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfAskedAtUtc)) {
            _tmpAskedAtUtc = null
          } else {
            _tmpAskedAtUtc = _stmt.getLong(_columnIndexOfAskedAtUtc)
          }
          _result = ActiveRow(_tmpSlot,_tmpBlockId,_tmpSessionIndex,_tmpSessionEndsAtUtc,_tmpAwaitingVoiceReply,_tmpAskedAtUtc)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun coinBalance(): Flow<Int> {
    val _sql: String = "SELECT COALESCE(SUM(amount), 0) FROM coin_entries"
    return createFlow(__db, false, arrayOf("coin_entries")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun recentCoins(limit: Int): Flow<List<CoinRow>> {
    val _sql: String = "SELECT * FROM coin_entries ORDER BY createdAtUtc DESC LIMIT ?"
    return createFlow(__db, false, arrayOf("coin_entries")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, limit.toLong())
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfAmount: Int = getColumnIndexOrThrow(_stmt, "amount")
        val _columnIndexOfReason: Int = getColumnIndexOrThrow(_stmt, "reason")
        val _columnIndexOfRefId: Int = getColumnIndexOrThrow(_stmt, "refId")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfConfirmed: Int = getColumnIndexOrThrow(_stmt, "confirmed")
        val _result: MutableList<CoinRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: CoinRow
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpAmount: Int
          _tmpAmount = _stmt.getLong(_columnIndexOfAmount).toInt()
          val _tmpReason: String
          _tmpReason = _stmt.getText(_columnIndexOfReason)
          val _tmpRefId: String?
          if (_stmt.isNull(_columnIndexOfRefId)) {
            _tmpRefId = null
          } else {
            _tmpRefId = _stmt.getText(_columnIndexOfRefId)
          }
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpConfirmed: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfConfirmed).toInt()
          _tmpConfirmed = _tmp != 0
          _item = CoinRow(_tmpId,_tmpAmount,_tmpReason,_tmpRefId,_tmpHabitDay,_tmpCreatedAtUtc,_tmpRuleVersion,_tmpConfirmed)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun outboxCount(): Int {
    val _sql: String = "SELECT COUNT(*) FROM outbox_sync_queue"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun outbox(): List<OutboxRow> {
    val _sql: String = "SELECT * FROM outbox_sync_queue ORDER BY id"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfKind: Int = getColumnIndexOrThrow(_stmt, "kind")
        val _columnIndexOfPayloadJson: Int = getColumnIndexOrThrow(_stmt, "payloadJson")
        val _columnIndexOfAttempts: Int = getColumnIndexOrThrow(_stmt, "attempts")
        val _columnIndexOfNextRetryAtUtc: Int = getColumnIndexOrThrow(_stmt, "nextRetryAtUtc")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: MutableList<OutboxRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: OutboxRow
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpKind: String
          _tmpKind = _stmt.getText(_columnIndexOfKind)
          val _tmpPayloadJson: String
          _tmpPayloadJson = _stmt.getText(_columnIndexOfPayloadJson)
          val _tmpAttempts: Int
          _tmpAttempts = _stmt.getLong(_columnIndexOfAttempts).toInt()
          val _tmpNextRetryAtUtc: Long
          _tmpNextRetryAtUtc = _stmt.getLong(_columnIndexOfNextRetryAtUtc)
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _item = OutboxRow(_tmpId,_tmpClientEventId,_tmpKind,_tmpPayloadJson,_tmpAttempts,_tmpNextRetryAtUtc,_tmpCreatedAtUtc)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun plannedOn(day: String): Flow<List<PlannedBlock>> {
    val _sql: String = "SELECT * FROM local_schedule_queue WHERE habitDay = ? ORDER BY plannedStartUtc"
    return createFlow(__db, false, arrayOf("local_schedule_queue")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, day)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedStartUtc: Int = getColumnIndexOrThrow(_stmt, "plannedStartUtc")
        val _columnIndexOfPlannedEndUtc: Int = getColumnIndexOrThrow(_stmt, "plannedEndUtc")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _columnIndexOfUploaded: Int = getColumnIndexOrThrow(_stmt, "uploaded")
        val _result: MutableList<PlannedBlock> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlannedBlock
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedStartUtc: Long
          _tmpPlannedStartUtc = _stmt.getLong(_columnIndexOfPlannedStartUtc)
          val _tmpPlannedEndUtc: Long
          _tmpPlannedEndUtc = _stmt.getLong(_columnIndexOfPlannedEndUtc)
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          val _tmpUploaded: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfUploaded).toInt()
          _tmpUploaded = _tmp != 0
          _item = PlannedBlock(_tmpId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedStartUtc,_tmpPlannedEndUtc,_tmpTargetSessions,_tmpTimezone,_tmpCreatedAtUtc,_tmpUploaded)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun planned(id: String): PlannedBlock? {
    val _sql: String = "SELECT * FROM local_schedule_queue WHERE id = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedStartUtc: Int = getColumnIndexOrThrow(_stmt, "plannedStartUtc")
        val _columnIndexOfPlannedEndUtc: Int = getColumnIndexOrThrow(_stmt, "plannedEndUtc")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _columnIndexOfUploaded: Int = getColumnIndexOrThrow(_stmt, "uploaded")
        val _result: PlannedBlock?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedStartUtc: Long
          _tmpPlannedStartUtc = _stmt.getLong(_columnIndexOfPlannedStartUtc)
          val _tmpPlannedEndUtc: Long
          _tmpPlannedEndUtc = _stmt.getLong(_columnIndexOfPlannedEndUtc)
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          val _tmpUploaded: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfUploaded).toInt()
          _tmpUploaded = _tmp != 0
          _result = PlannedBlock(_tmpId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedStartUtc,_tmpPlannedEndUtc,_tmpTargetSessions,_tmpTimezone,_tmpCreatedAtUtc,_tmpUploaded)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun planFlow(): Flow<List<PlanItem>> {
    val _sql: String = "SELECT * FROM day_plan ORDER BY startMinute"
    return createFlow(__db, false, arrayOf("day_plan")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfStartMinute: Int = getColumnIndexOrThrow(_stmt, "startMinute")
        val _columnIndexOfMinutes: Int = getColumnIndexOrThrow(_stmt, "minutes")
        val _columnIndexOfNap: Int = getColumnIndexOrThrow(_stmt, "nap")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: MutableList<PlanItem> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlanItem
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpStartMinute: Int
          _tmpStartMinute = _stmt.getLong(_columnIndexOfStartMinute).toInt()
          val _tmpMinutes: Int
          _tmpMinutes = _stmt.getLong(_columnIndexOfMinutes).toInt()
          val _tmpNap: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfNap).toInt()
          _tmpNap = _tmp != 0
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _item = PlanItem(_tmpId,_tmpBlockType,_tmpStartMinute,_tmpMinutes,_tmpNap,_tmpCreatedAtUtc)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun plan(): List<PlanItem> {
    val _sql: String = "SELECT * FROM day_plan ORDER BY startMinute"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfStartMinute: Int = getColumnIndexOrThrow(_stmt, "startMinute")
        val _columnIndexOfMinutes: Int = getColumnIndexOrThrow(_stmt, "minutes")
        val _columnIndexOfNap: Int = getColumnIndexOrThrow(_stmt, "nap")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: MutableList<PlanItem> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlanItem
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpStartMinute: Int
          _tmpStartMinute = _stmt.getLong(_columnIndexOfStartMinute).toInt()
          val _tmpMinutes: Int
          _tmpMinutes = _stmt.getLong(_columnIndexOfMinutes).toInt()
          val _tmpNap: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfNap).toInt()
          _tmpNap = _tmp != 0
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _item = PlanItem(_tmpId,_tmpBlockType,_tmpStartMinute,_tmpMinutes,_tmpNap,_tmpCreatedAtUtc)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun planItem(id: String): PlanItem? {
    val _sql: String = "SELECT * FROM day_plan WHERE id = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfStartMinute: Int = getColumnIndexOrThrow(_stmt, "startMinute")
        val _columnIndexOfMinutes: Int = getColumnIndexOrThrow(_stmt, "minutes")
        val _columnIndexOfNap: Int = getColumnIndexOrThrow(_stmt, "nap")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: PlanItem?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpStartMinute: Int
          _tmpStartMinute = _stmt.getLong(_columnIndexOfStartMinute).toInt()
          val _tmpMinutes: Int
          _tmpMinutes = _stmt.getLong(_columnIndexOfMinutes).toInt()
          val _tmpNap: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfNap).toInt()
          _tmpNap = _tmp != 0
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _result = PlanItem(_tmpId,_tmpBlockType,_tmpStartMinute,_tmpMinutes,_tmpNap,_tmpCreatedAtUtc)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun tagsFlow(): Flow<List<TagRow>> {
    val _sql: String = "SELECT * FROM tags WHERE archived = 0 ORDER BY sortOrder, createdAtUtc"
    return createFlow(__db, false, arrayOf("tags")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfName: Int = getColumnIndexOrThrow(_stmt, "name")
        val _columnIndexOfColor: Int = getColumnIndexOrThrow(_stmt, "color")
        val _columnIndexOfArchived: Int = getColumnIndexOrThrow(_stmt, "archived")
        val _columnIndexOfSortOrder: Int = getColumnIndexOrThrow(_stmt, "sortOrder")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: MutableList<TagRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: TagRow
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpColor: Int
          _tmpColor = _stmt.getLong(_columnIndexOfColor).toInt()
          val _tmpArchived: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfArchived).toInt()
          _tmpArchived = _tmp != 0
          val _tmpSortOrder: Int
          _tmpSortOrder = _stmt.getLong(_columnIndexOfSortOrder).toInt()
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _item = TagRow(_tmpId,_tmpName,_tmpColor,_tmpArchived,_tmpSortOrder,_tmpCreatedAtUtc)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun activeTags(): List<TagRow> {
    val _sql: String = "SELECT * FROM tags WHERE archived = 0 ORDER BY sortOrder, createdAtUtc"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfName: Int = getColumnIndexOrThrow(_stmt, "name")
        val _columnIndexOfColor: Int = getColumnIndexOrThrow(_stmt, "color")
        val _columnIndexOfArchived: Int = getColumnIndexOrThrow(_stmt, "archived")
        val _columnIndexOfSortOrder: Int = getColumnIndexOrThrow(_stmt, "sortOrder")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: MutableList<TagRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: TagRow
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpColor: Int
          _tmpColor = _stmt.getLong(_columnIndexOfColor).toInt()
          val _tmpArchived: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfArchived).toInt()
          _tmpArchived = _tmp != 0
          val _tmpSortOrder: Int
          _tmpSortOrder = _stmt.getLong(_columnIndexOfSortOrder).toInt()
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _item = TagRow(_tmpId,_tmpName,_tmpColor,_tmpArchived,_tmpSortOrder,_tmpCreatedAtUtc)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun allTags(): List<TagRow> {
    val _sql: String = "SELECT * FROM tags"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfName: Int = getColumnIndexOrThrow(_stmt, "name")
        val _columnIndexOfColor: Int = getColumnIndexOrThrow(_stmt, "color")
        val _columnIndexOfArchived: Int = getColumnIndexOrThrow(_stmt, "archived")
        val _columnIndexOfSortOrder: Int = getColumnIndexOrThrow(_stmt, "sortOrder")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: MutableList<TagRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: TagRow
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpName: String
          _tmpName = _stmt.getText(_columnIndexOfName)
          val _tmpColor: Int
          _tmpColor = _stmt.getLong(_columnIndexOfColor).toInt()
          val _tmpArchived: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfArchived).toInt()
          _tmpArchived = _tmp != 0
          val _tmpSortOrder: Int
          _tmpSortOrder = _stmt.getLong(_columnIndexOfSortOrder).toInt()
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _item = TagRow(_tmpId,_tmpName,_tmpColor,_tmpArchived,_tmpSortOrder,_tmpCreatedAtUtc)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun activeWorld(): WorldRow? {
    val _sql: String = "SELECT * FROM world WHERE status = 'ACTIVE' ORDER BY createdAtUtc DESC LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfWorldId: Int = getColumnIndexOrThrow(_stmt, "worldId")
        val _columnIndexOfWorldSeed: Int = getColumnIndexOrThrow(_stmt, "worldSeed")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfFirstDay: Int = getColumnIndexOrThrow(_stmt, "firstDay")
        val _columnIndexOfIslandTier: Int = getColumnIndexOrThrow(_stmt, "islandTier")
        val _columnIndexOfSpeciesTier: Int = getColumnIndexOrThrow(_stmt, "speciesTier")
        val _columnIndexOfCheckpoint: Int = getColumnIndexOrThrow(_stmt, "checkpoint")
        val _columnIndexOfCheckpointAtUtc: Int = getColumnIndexOrThrow(_stmt, "checkpointAtUtc")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: WorldRow?
        if (_stmt.step()) {
          val _tmpWorldId: String
          _tmpWorldId = _stmt.getText(_columnIndexOfWorldId)
          val _tmpWorldSeed: Long
          _tmpWorldSeed = _stmt.getLong(_columnIndexOfWorldSeed)
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpFirstDay: String
          _tmpFirstDay = _stmt.getText(_columnIndexOfFirstDay)
          val _tmpIslandTier: Int
          _tmpIslandTier = _stmt.getLong(_columnIndexOfIslandTier).toInt()
          val _tmpSpeciesTier: Int
          _tmpSpeciesTier = _stmt.getLong(_columnIndexOfSpeciesTier).toInt()
          val _tmpCheckpoint: String
          _tmpCheckpoint = _stmt.getText(_columnIndexOfCheckpoint)
          val _tmpCheckpointAtUtc: Long
          _tmpCheckpointAtUtc = _stmt.getLong(_columnIndexOfCheckpointAtUtc)
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _result = WorldRow(_tmpWorldId,_tmpWorldSeed,_tmpStatus,_tmpFirstDay,_tmpIslandTier,_tmpSpeciesTier,_tmpCheckpoint,_tmpCheckpointAtUtc,_tmpCreatedAtUtc)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun activeWorldFlow(): Flow<WorldRow?> {
    val _sql: String = "SELECT * FROM world WHERE status = 'ACTIVE' ORDER BY createdAtUtc DESC LIMIT 1"
    return createFlow(__db, false, arrayOf("world")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfWorldId: Int = getColumnIndexOrThrow(_stmt, "worldId")
        val _columnIndexOfWorldSeed: Int = getColumnIndexOrThrow(_stmt, "worldSeed")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfFirstDay: Int = getColumnIndexOrThrow(_stmt, "firstDay")
        val _columnIndexOfIslandTier: Int = getColumnIndexOrThrow(_stmt, "islandTier")
        val _columnIndexOfSpeciesTier: Int = getColumnIndexOrThrow(_stmt, "speciesTier")
        val _columnIndexOfCheckpoint: Int = getColumnIndexOrThrow(_stmt, "checkpoint")
        val _columnIndexOfCheckpointAtUtc: Int = getColumnIndexOrThrow(_stmt, "checkpointAtUtc")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _result: WorldRow?
        if (_stmt.step()) {
          val _tmpWorldId: String
          _tmpWorldId = _stmt.getText(_columnIndexOfWorldId)
          val _tmpWorldSeed: Long
          _tmpWorldSeed = _stmt.getLong(_columnIndexOfWorldSeed)
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpFirstDay: String
          _tmpFirstDay = _stmt.getText(_columnIndexOfFirstDay)
          val _tmpIslandTier: Int
          _tmpIslandTier = _stmt.getLong(_columnIndexOfIslandTier).toInt()
          val _tmpSpeciesTier: Int
          _tmpSpeciesTier = _stmt.getLong(_columnIndexOfSpeciesTier).toInt()
          val _tmpCheckpoint: String
          _tmpCheckpoint = _stmt.getText(_columnIndexOfCheckpoint)
          val _tmpCheckpointAtUtc: Long
          _tmpCheckpointAtUtc = _stmt.getLong(_columnIndexOfCheckpointAtUtc)
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          _result = WorldRow(_tmpWorldId,_tmpWorldSeed,_tmpStatus,_tmpFirstDay,_tmpIslandTier,_tmpSpeciesTier,_tmpCheckpoint,_tmpCheckpointAtUtc,_tmpCreatedAtUtc)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun firstHabitDay(): String? {
    val _sql: String = "SELECT MIN(habitDay) FROM schedule_blocks"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: String?
        if (_stmt.step()) {
          val _tmp: String?
          if (_stmt.isNull(0)) {
            _tmp = null
          } else {
            _tmp = _stmt.getText(0)
          }
          _result = _tmp
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun daySessions(fromDay: String, toDay: String): List<DaySession> {
    val _sql: String = "SELECT b.habitDay AS habitDay, s.blockId AS blockId, s.sessionIndex AS sessionIndex, s.completedAtUtc AS completedAtUtc, s.cameraVerified AS cameraVerified FROM focus_sessions s JOIN schedule_blocks b ON b.clientEventId = s.blockId WHERE b.habitDay >= ? AND b.habitDay <= ? ORDER BY s.completedAtUtc"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        _argIndex = 2
        _stmt.bindText(_argIndex, toDay)
        val _columnIndexOfHabitDay: Int = 0
        val _columnIndexOfBlockId: Int = 1
        val _columnIndexOfSessionIndex: Int = 2
        val _columnIndexOfCompletedAtUtc: Int = 3
        val _columnIndexOfCameraVerified: Int = 4
        val _result: MutableList<DaySession> = mutableListOf()
        while (_stmt.step()) {
          val _item: DaySession
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpBlockId: String
          _tmpBlockId = _stmt.getText(_columnIndexOfBlockId)
          val _tmpSessionIndex: Int
          _tmpSessionIndex = _stmt.getLong(_columnIndexOfSessionIndex).toInt()
          val _tmpCompletedAtUtc: Long
          _tmpCompletedAtUtc = _stmt.getLong(_columnIndexOfCompletedAtUtc)
          val _tmpCameraVerified: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfCameraVerified).toInt()
          _tmpCameraVerified = _tmp != 0
          _item = DaySession(_tmpHabitDay,_tmpBlockId,_tmpSessionIndex,_tmpCompletedAtUtc,_tmpCameraVerified)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun daySessionCount(fromDay: String, toDay: String): Int {
    val _sql: String = "SELECT COUNT(*) FROM focus_sessions s JOIN schedule_blocks b ON b.clientEventId = s.blockId WHERE b.habitDay >= ? AND b.habitDay <= ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        _argIndex = 2
        _stmt.bindText(_argIndex, toDay)
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun daySessionsFlow(fromDay: String): Flow<List<DaySession>> {
    val _sql: String = "SELECT b.habitDay AS habitDay, s.blockId AS blockId, s.sessionIndex AS sessionIndex, s.completedAtUtc AS completedAtUtc, s.cameraVerified AS cameraVerified FROM focus_sessions s JOIN schedule_blocks b ON b.clientEventId = s.blockId WHERE b.habitDay >= ? ORDER BY s.completedAtUtc"
    return createFlow(__db, false, arrayOf("focus_sessions", "schedule_blocks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        val _columnIndexOfHabitDay: Int = 0
        val _columnIndexOfBlockId: Int = 1
        val _columnIndexOfSessionIndex: Int = 2
        val _columnIndexOfCompletedAtUtc: Int = 3
        val _columnIndexOfCameraVerified: Int = 4
        val _result: MutableList<DaySession> = mutableListOf()
        while (_stmt.step()) {
          val _item: DaySession
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpBlockId: String
          _tmpBlockId = _stmt.getText(_columnIndexOfBlockId)
          val _tmpSessionIndex: Int
          _tmpSessionIndex = _stmt.getLong(_columnIndexOfSessionIndex).toInt()
          val _tmpCompletedAtUtc: Long
          _tmpCompletedAtUtc = _stmt.getLong(_columnIndexOfCompletedAtUtc)
          val _tmpCameraVerified: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfCameraVerified).toInt()
          _tmpCameraVerified = _tmp != 0
          _item = DaySession(_tmpHabitDay,_tmpBlockId,_tmpSessionIndex,_tmpCompletedAtUtc,_tmpCameraVerified)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun blocksBetween(fromDay: String, toDay: String): List<BlockRow> {
    val _sql: String = "SELECT * FROM schedule_blocks WHERE habitDay >= ? AND habitDay <= ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        _argIndex = 2
        _stmt.bindText(_argIndex, toDay)
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: MutableList<BlockRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: BlockRow
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _item = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun blocksFromFlow(fromDay: String): Flow<List<BlockRow>> {
    val _sql: String = "SELECT * FROM schedule_blocks WHERE habitDay >= ?"
    return createFlow(__db, false, arrayOf("schedule_blocks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        val _columnIndexOfClientEventId: Int = getColumnIndexOrThrow(_stmt, "clientEventId")
        val _columnIndexOfQueueId: Int = getColumnIndexOrThrow(_stmt, "queueId")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedMinutes: Int = getColumnIndexOrThrow(_stmt, "plannedMinutes")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfCompletedSessions: Int = getColumnIndexOrThrow(_stmt, "completedSessions")
        val _columnIndexOfStatus: Int = getColumnIndexOrThrow(_stmt, "status")
        val _columnIndexOfEndReason: Int = getColumnIndexOrThrow(_stmt, "endReason")
        val _columnIndexOfStartedAtUtc: Int = getColumnIndexOrThrow(_stmt, "startedAtUtc")
        val _columnIndexOfEndedAtUtc: Int = getColumnIndexOrThrow(_stmt, "endedAtUtc")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfSessionMs: Int = getColumnIndexOrThrow(_stmt, "sessionMs")
        val _columnIndexOfWakeDelaySeconds: Int = getColumnIndexOrThrow(_stmt, "wakeDelaySeconds")
        val _columnIndexOfLockBreachCount: Int = getColumnIndexOrThrow(_stmt, "lockBreachCount")
        val _columnIndexOfSchemaVersion: Int = getColumnIndexOrThrow(_stmt, "schemaVersion")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfSyncState: Int = getColumnIndexOrThrow(_stmt, "syncState")
        val _result: MutableList<BlockRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: BlockRow
          val _tmpClientEventId: String
          _tmpClientEventId = _stmt.getText(_columnIndexOfClientEventId)
          val _tmpQueueId: String?
          if (_stmt.isNull(_columnIndexOfQueueId)) {
            _tmpQueueId = null
          } else {
            _tmpQueueId = _stmt.getText(_columnIndexOfQueueId)
          }
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedMinutes: Int
          _tmpPlannedMinutes = _stmt.getLong(_columnIndexOfPlannedMinutes).toInt()
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpCompletedSessions: Int
          _tmpCompletedSessions = _stmt.getLong(_columnIndexOfCompletedSessions).toInt()
          val _tmpStatus: String
          _tmpStatus = _stmt.getText(_columnIndexOfStatus)
          val _tmpEndReason: String?
          if (_stmt.isNull(_columnIndexOfEndReason)) {
            _tmpEndReason = null
          } else {
            _tmpEndReason = _stmt.getText(_columnIndexOfEndReason)
          }
          val _tmpStartedAtUtc: Long
          _tmpStartedAtUtc = _stmt.getLong(_columnIndexOfStartedAtUtc)
          val _tmpEndedAtUtc: Long?
          if (_stmt.isNull(_columnIndexOfEndedAtUtc)) {
            _tmpEndedAtUtc = null
          } else {
            _tmpEndedAtUtc = _stmt.getLong(_columnIndexOfEndedAtUtc)
          }
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpSessionMs: Long
          _tmpSessionMs = _stmt.getLong(_columnIndexOfSessionMs)
          val _tmpWakeDelaySeconds: Int?
          if (_stmt.isNull(_columnIndexOfWakeDelaySeconds)) {
            _tmpWakeDelaySeconds = null
          } else {
            _tmpWakeDelaySeconds = _stmt.getLong(_columnIndexOfWakeDelaySeconds).toInt()
          }
          val _tmpLockBreachCount: Int
          _tmpLockBreachCount = _stmt.getLong(_columnIndexOfLockBreachCount).toInt()
          val _tmpSchemaVersion: Int
          _tmpSchemaVersion = _stmt.getLong(_columnIndexOfSchemaVersion).toInt()
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpSyncState: String
          _tmpSyncState = _stmt.getText(_columnIndexOfSyncState)
          _item = BlockRow(_tmpClientEventId,_tmpQueueId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedMinutes,_tmpTargetSessions,_tmpCompletedSessions,_tmpStatus,_tmpEndReason,_tmpStartedAtUtc,_tmpEndedAtUtc,_tmpTimezone,_tmpSessionMs,_tmpWakeDelaySeconds,_tmpLockBreachCount,_tmpSchemaVersion,_tmpRuleVersion,_tmpSyncState)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun plannedBetween(fromDay: String, toDay: String): List<PlannedBlock> {
    val _sql: String = "SELECT * FROM local_schedule_queue WHERE habitDay >= ? AND habitDay <= ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        _argIndex = 2
        _stmt.bindText(_argIndex, toDay)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedStartUtc: Int = getColumnIndexOrThrow(_stmt, "plannedStartUtc")
        val _columnIndexOfPlannedEndUtc: Int = getColumnIndexOrThrow(_stmt, "plannedEndUtc")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _columnIndexOfUploaded: Int = getColumnIndexOrThrow(_stmt, "uploaded")
        val _result: MutableList<PlannedBlock> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlannedBlock
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedStartUtc: Long
          _tmpPlannedStartUtc = _stmt.getLong(_columnIndexOfPlannedStartUtc)
          val _tmpPlannedEndUtc: Long
          _tmpPlannedEndUtc = _stmt.getLong(_columnIndexOfPlannedEndUtc)
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          val _tmpUploaded: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfUploaded).toInt()
          _tmpUploaded = _tmp != 0
          _item = PlannedBlock(_tmpId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedStartUtc,_tmpPlannedEndUtc,_tmpTargetSessions,_tmpTimezone,_tmpCreatedAtUtc,_tmpUploaded)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun plannedFromFlow(fromDay: String): Flow<List<PlannedBlock>> {
    val _sql: String = "SELECT * FROM local_schedule_queue WHERE habitDay >= ?"
    return createFlow(__db, false, arrayOf("local_schedule_queue")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfBlockType: Int = getColumnIndexOrThrow(_stmt, "blockType")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSlotBucket: Int = getColumnIndexOrThrow(_stmt, "slotBucket")
        val _columnIndexOfPlannedStartUtc: Int = getColumnIndexOrThrow(_stmt, "plannedStartUtc")
        val _columnIndexOfPlannedEndUtc: Int = getColumnIndexOrThrow(_stmt, "plannedEndUtc")
        val _columnIndexOfTargetSessions: Int = getColumnIndexOrThrow(_stmt, "targetSessions")
        val _columnIndexOfTimezone: Int = getColumnIndexOrThrow(_stmt, "timezone")
        val _columnIndexOfCreatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "createdAtUtc")
        val _columnIndexOfUploaded: Int = getColumnIndexOrThrow(_stmt, "uploaded")
        val _result: MutableList<PlannedBlock> = mutableListOf()
        while (_stmt.step()) {
          val _item: PlannedBlock
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpBlockType: String
          _tmpBlockType = _stmt.getText(_columnIndexOfBlockType)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSlotBucket: String
          _tmpSlotBucket = _stmt.getText(_columnIndexOfSlotBucket)
          val _tmpPlannedStartUtc: Long
          _tmpPlannedStartUtc = _stmt.getLong(_columnIndexOfPlannedStartUtc)
          val _tmpPlannedEndUtc: Long
          _tmpPlannedEndUtc = _stmt.getLong(_columnIndexOfPlannedEndUtc)
          val _tmpTargetSessions: Int
          _tmpTargetSessions = _stmt.getLong(_columnIndexOfTargetSessions).toInt()
          val _tmpTimezone: String
          _tmpTimezone = _stmt.getText(_columnIndexOfTimezone)
          val _tmpCreatedAtUtc: Long
          _tmpCreatedAtUtc = _stmt.getLong(_columnIndexOfCreatedAtUtc)
          val _tmpUploaded: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfUploaded).toInt()
          _tmpUploaded = _tmp != 0
          _item = PlannedBlock(_tmpId,_tmpBlockType,_tmpHabitDay,_tmpSlotBucket,_tmpPlannedStartUtc,_tmpPlannedEndUtc,_tmpTargetSessions,_tmpTimezone,_tmpCreatedAtUtc,_tmpUploaded)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun climateBasis(fromDay: String, toDay: String): String {
    val _sql: String = "SELECT (SELECT COUNT(*) || ';' || IFNULL(SUM(completedSessions), 0) || ';' || IFNULL(SUM(lockBreachCount), 0) || ';' || IFNULL(SUM(endedAtUtc), 0) || ';' || IFNULL(SUM(sessionMs), 0) FROM schedule_blocks WHERE habitDay >= ? AND habitDay <= ? AND status != 'IN_PROGRESS') || '|' || (SELECT COUNT(*) FROM local_schedule_queue WHERE habitDay >= ? AND habitDay <= ?)"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        _argIndex = 2
        _stmt.bindText(_argIndex, toDay)
        _argIndex = 3
        _stmt.bindText(_argIndex, fromDay)
        _argIndex = 4
        _stmt.bindText(_argIndex, toDay)
        val _result: String
        if (_stmt.step()) {
          val _tmp: String
          _tmp = _stmt.getText(0)
          _result = _tmp
        } else {
          error("The query result was empty, but expected a single row to return a NON-NULL object of type 'kotlin.String'.")
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun climateDays(worldId: String): List<ClimateRow> {
    val _sql: String = "SELECT * FROM daily_climate_log WHERE worldId = ? ORDER BY habitDay"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, worldId)
        val _columnIndexOfWorldId: Int = getColumnIndexOrThrow(_stmt, "worldId")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSunVal: Int = getColumnIndexOrThrow(_stmt, "sunVal")
        val _columnIndexOfRainVal: Int = getColumnIndexOrThrow(_stmt, "rainVal")
        val _columnIndexOfCoolVal: Int = getColumnIndexOrThrow(_stmt, "coolVal")
        val _columnIndexOfOutcome: Int = getColumnIndexOrThrow(_stmt, "outcome")
        val _columnIndexOfStress: Int = getColumnIndexOrThrow(_stmt, "stress")
        val _columnIndexOfFacts: Int = getColumnIndexOrThrow(_stmt, "facts")
        val _columnIndexOfBasis: Int = getColumnIndexOrThrow(_stmt, "basis")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfEvaluatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "evaluatedAtUtc")
        val _columnIndexOfConfirmed: Int = getColumnIndexOrThrow(_stmt, "confirmed")
        val _result: MutableList<ClimateRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: ClimateRow
          val _tmpWorldId: String
          _tmpWorldId = _stmt.getText(_columnIndexOfWorldId)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSunVal: Double?
          if (_stmt.isNull(_columnIndexOfSunVal)) {
            _tmpSunVal = null
          } else {
            _tmpSunVal = _stmt.getDouble(_columnIndexOfSunVal)
          }
          val _tmpRainVal: Double?
          if (_stmt.isNull(_columnIndexOfRainVal)) {
            _tmpRainVal = null
          } else {
            _tmpRainVal = _stmt.getDouble(_columnIndexOfRainVal)
          }
          val _tmpCoolVal: Double?
          if (_stmt.isNull(_columnIndexOfCoolVal)) {
            _tmpCoolVal = null
          } else {
            _tmpCoolVal = _stmt.getDouble(_columnIndexOfCoolVal)
          }
          val _tmpOutcome: String
          _tmpOutcome = _stmt.getText(_columnIndexOfOutcome)
          val _tmpStress: String
          _tmpStress = _stmt.getText(_columnIndexOfStress)
          val _tmpFacts: String
          _tmpFacts = _stmt.getText(_columnIndexOfFacts)
          val _tmpBasis: String
          _tmpBasis = _stmt.getText(_columnIndexOfBasis)
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpEvaluatedAtUtc: Long
          _tmpEvaluatedAtUtc = _stmt.getLong(_columnIndexOfEvaluatedAtUtc)
          val _tmpConfirmed: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfConfirmed).toInt()
          _tmpConfirmed = _tmp != 0
          _item = ClimateRow(_tmpWorldId,_tmpHabitDay,_tmpSunVal,_tmpRainVal,_tmpCoolVal,_tmpOutcome,_tmpStress,_tmpFacts,_tmpBasis,_tmpRuleVersion,_tmpEvaluatedAtUtc,_tmpConfirmed)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun climateDaysFlow(worldId: String): Flow<List<ClimateRow>> {
    val _sql: String = "SELECT * FROM daily_climate_log WHERE worldId = ? ORDER BY habitDay"
    return createFlow(__db, false, arrayOf("daily_climate_log")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, worldId)
        val _columnIndexOfWorldId: Int = getColumnIndexOrThrow(_stmt, "worldId")
        val _columnIndexOfHabitDay: Int = getColumnIndexOrThrow(_stmt, "habitDay")
        val _columnIndexOfSunVal: Int = getColumnIndexOrThrow(_stmt, "sunVal")
        val _columnIndexOfRainVal: Int = getColumnIndexOrThrow(_stmt, "rainVal")
        val _columnIndexOfCoolVal: Int = getColumnIndexOrThrow(_stmt, "coolVal")
        val _columnIndexOfOutcome: Int = getColumnIndexOrThrow(_stmt, "outcome")
        val _columnIndexOfStress: Int = getColumnIndexOrThrow(_stmt, "stress")
        val _columnIndexOfFacts: Int = getColumnIndexOrThrow(_stmt, "facts")
        val _columnIndexOfBasis: Int = getColumnIndexOrThrow(_stmt, "basis")
        val _columnIndexOfRuleVersion: Int = getColumnIndexOrThrow(_stmt, "ruleVersion")
        val _columnIndexOfEvaluatedAtUtc: Int = getColumnIndexOrThrow(_stmt, "evaluatedAtUtc")
        val _columnIndexOfConfirmed: Int = getColumnIndexOrThrow(_stmt, "confirmed")
        val _result: MutableList<ClimateRow> = mutableListOf()
        while (_stmt.step()) {
          val _item: ClimateRow
          val _tmpWorldId: String
          _tmpWorldId = _stmt.getText(_columnIndexOfWorldId)
          val _tmpHabitDay: String
          _tmpHabitDay = _stmt.getText(_columnIndexOfHabitDay)
          val _tmpSunVal: Double?
          if (_stmt.isNull(_columnIndexOfSunVal)) {
            _tmpSunVal = null
          } else {
            _tmpSunVal = _stmt.getDouble(_columnIndexOfSunVal)
          }
          val _tmpRainVal: Double?
          if (_stmt.isNull(_columnIndexOfRainVal)) {
            _tmpRainVal = null
          } else {
            _tmpRainVal = _stmt.getDouble(_columnIndexOfRainVal)
          }
          val _tmpCoolVal: Double?
          if (_stmt.isNull(_columnIndexOfCoolVal)) {
            _tmpCoolVal = null
          } else {
            _tmpCoolVal = _stmt.getDouble(_columnIndexOfCoolVal)
          }
          val _tmpOutcome: String
          _tmpOutcome = _stmt.getText(_columnIndexOfOutcome)
          val _tmpStress: String
          _tmpStress = _stmt.getText(_columnIndexOfStress)
          val _tmpFacts: String
          _tmpFacts = _stmt.getText(_columnIndexOfFacts)
          val _tmpBasis: String
          _tmpBasis = _stmt.getText(_columnIndexOfBasis)
          val _tmpRuleVersion: Int
          _tmpRuleVersion = _stmt.getLong(_columnIndexOfRuleVersion).toInt()
          val _tmpEvaluatedAtUtc: Long
          _tmpEvaluatedAtUtc = _stmt.getLong(_columnIndexOfEvaluatedAtUtc)
          val _tmpConfirmed: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfConfirmed).toInt()
          _tmpConfirmed = _tmp != 0
          _item = ClimateRow(_tmpWorldId,_tmpHabitDay,_tmpSunVal,_tmpRainVal,_tmpCoolVal,_tmpOutcome,_tmpStress,_tmpFacts,_tmpBasis,_tmpRuleVersion,_tmpEvaluatedAtUtc,_tmpConfirmed)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun sessionCount(): Flow<Int> {
    val _sql: String = "SELECT COUNT(*) FROM focus_sessions"
    return createFlow(__db, false, arrayOf("focus_sessions")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun clearActive() {
    val _sql: String = "DELETE FROM local_active_sessions"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun dropAlarm(code: Int) {
    val _sql: String = "DELETE FROM local_alarm_state WHERE requestCode = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, code.toLong())
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun dropPlanItem(id: String) {
    val _sql: String = "DELETE FROM day_plan WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun renameSessionsTag(oldName: String, newName: String) {
    val _sql: String = "UPDATE focus_sessions SET subjectTag = ? WHERE subjectTag = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, newName)
        _argIndex = 2
        _stmt.bindText(_argIndex, oldName)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteBlock(id: String) {
    val _sql: String = "DELETE FROM schedule_blocks WHERE clientEventId = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun dropLetter(id: String, kind: String): Int {
    val _sql: String = "DELETE FROM outbox_sync_queue WHERE clientEventId = ? AND kind = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        _argIndex = 2
        _stmt.bindText(_argIndex, kind)
        _stmt.step()
        getTotalChangedRows(_connection)
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun retireWorlds() {
    val _sql: String = "UPDATE world SET status = 'DESTROYED' WHERE status = 'ACTIVE'"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun clearClimate(worldId: String) {
    val _sql: String = "DELETE FROM daily_climate_log WHERE worldId = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, worldId)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_schedule_blocks() {
    val _sql: String = "DELETE FROM schedule_blocks"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_focus_sessions() {
    val _sql: String = "DELETE FROM focus_sessions"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_local_active_sessions() {
    val _sql: String = "DELETE FROM local_active_sessions"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_local_schedule_queue() {
    val _sql: String = "DELETE FROM local_schedule_queue"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_day_plan() {
    val _sql: String = "DELETE FROM day_plan"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_tags() {
    val _sql: String = "DELETE FROM tags"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_local_alarm_state() {
    val _sql: String = "DELETE FROM local_alarm_state"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_daily_climate_log() {
    val _sql: String = "DELETE FROM daily_climate_log"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_coin_entries() {
    val _sql: String = "DELETE FROM coin_entries"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_outbox_sync_queue() {
    val _sql: String = "DELETE FROM outbox_sync_queue"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun wipe_world() {
    val _sql: String = "DELETE FROM world"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun shiftBlocks(offset: String, ms: Long) {
    val _sql: String = "UPDATE schedule_blocks SET habitDay = date(habitDay, ?), startedAtUtc = startedAtUtc - ?, endedAtUtc = endedAtUtc - ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, offset)
        _argIndex = 2
        _stmt.bindLong(_argIndex, ms)
        _argIndex = 3
        _stmt.bindLong(_argIndex, ms)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun shiftSessions(ms: Long) {
    val _sql: String = "UPDATE focus_sessions SET completedAtUtc = completedAtUtc - ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, ms)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun shiftCoins(offset: String, ms: Long) {
    val _sql: String = "UPDATE coin_entries SET habitDay = date(habitDay, ?), createdAtUtc = createdAtUtc - ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, offset)
        _argIndex = 2
        _stmt.bindLong(_argIndex, ms)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun shiftPlanned(offset: String, ms: Long) {
    val _sql: String = "UPDATE local_schedule_queue SET habitDay = date(habitDay, ?), plannedStartUtc = plannedStartUtc - ?, plannedEndUtc = plannedEndUtc - ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, offset)
        _argIndex = 2
        _stmt.bindLong(_argIndex, ms)
        _argIndex = 3
        _stmt.bindLong(_argIndex, ms)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun shiftWorlds(offset: String, checkpoint: String) {
    val _sql: String = "UPDATE world SET firstDay = date(firstDay, ?), checkpoint = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, offset)
        _argIndex = 2
        _stmt.bindText(_argIndex, checkpoint)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun clearAllClimate() {
    val _sql: String = "DELETE FROM daily_climate_log"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun touchWorlds(checkpoint: String, now: Long) {
    val _sql: String = "UPDATE world SET checkpoint = ?, checkpointAtUtc = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, checkpoint)
        _argIndex = 2
        _stmt.bindLong(_argIndex, now)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteBlocksLike(prefix: String) {
    val _sql: String = "DELETE FROM schedule_blocks WHERE clientEventId LIKE ? || '%'"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, prefix)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deletePlannedLike(prefix: String) {
    val _sql: String = "DELETE FROM local_schedule_queue WHERE id LIKE ? || '%'"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, prefix)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteFinishedBlocksFrom(fromDay: String) {
    val _sql: String = "DELETE FROM schedule_blocks WHERE habitDay >= ? AND status != 'IN_PROGRESS'"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deletePlannedFrom(fromDay: String) {
    val _sql: String = "DELETE FROM local_schedule_queue WHERE habitDay >= ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, fromDay)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteSessions(blockId: String) {
    val _sql: String = "DELETE FROM focus_sessions WHERE blockId = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, blockId)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public companion object {
    public fun getRequiredConverters(): List<KClass<*>> = emptyList()
  }
}
