
package com.developersstop.checkmate.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [GameRecordEntity::class],
    version = GameRecordEntity.SCHEMA_VERSION,
    exportSchema = true
)
abstract class CheckmateDatabase : RoomDatabase() {

    abstract fun gameRecordDao(): GameRecordDao

    companion object {

        private const val DATABASE_NAME = "checkmate.db"

        @Volatile
        private var cached: CheckmateDatabase? = null

        private val MIGRATIONS: Array<Migration> = emptyArray()

        fun getInstance(
            context: Context,
            fallbackToDestructiveMigration: Boolean = false
        ): CheckmateDatabase {
            return cached ?: synchronized(this) {
                cached ?: Room.databaseBuilder(
                    context.applicationContext,
                    CheckmateDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*MIGRATIONS)
                    .apply {
                        if (fallbackToDestructiveMigration) {
                            fallbackToDestructiveMigration(dropAllTables = true)
                        }
                    }
                    .build()
                    .also { cached = it }
            }
        }

        fun closeCached() {
            synchronized(this) {
                cached?.close()
                cached = null
            }
        }
    }
}
