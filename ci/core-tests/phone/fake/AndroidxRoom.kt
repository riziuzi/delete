@file:Suppress("UNUSED_PARAMETER", "unused")
package androidx.room

import kotlin.reflect.KClass

annotation class ColumnInfo(val name: String = "", val defaultValue: String = "")
annotation class Dao
annotation class Database(val entities: Array<KClass<*>>, val version: Int, val exportSchema: Boolean)
annotation class Entity(val tableName: String = "", val primaryKeys: Array<String> = [])
annotation class Insert(val onConflict: Int = 0)
annotation class PrimaryKey(val autoGenerate: Boolean = false)
annotation class Query(val value: String)
annotation class Transaction
annotation class Update
annotation class Upsert
object OnConflictStrategy { const val IGNORE = 5; const val REPLACE = 1 }
abstract class RoomDatabase { fun close() {} }
object Room { class B { fun addMigrations(vararg m: Any) = this; @Suppress("UNCHECKED_CAST") fun <T> build(): T = fake.MemDb() as T }
    @JvmStatic fun databaseBuilder(c: Any, k: Class<*>, f: String) = B() }
