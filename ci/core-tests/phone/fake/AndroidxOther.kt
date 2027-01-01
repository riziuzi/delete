@file:Suppress("UNUSED_PARAMETER", "unused")
package androidx.room.migration
abstract class Migration(a: Int, b: Int) { abstract fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) }
