package com.developersstop.checkmate.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local match database.
 *
 * `exportSchema = true` is set in app/build.gradle.kts (`room.schemaLocation`), which writes the
 * schema JSON into `app/schemas/`. That export is what makes migration tests possible: a test can
 * load a previously exported schema and verify a new version migrates from it. Without it, the
 * only safe option is destructive migration, which would silently erase the player's match history
 * on every schema change.
 */
@Database(
    entities = [GameRecordEntity::class],
    version = GameRecordEntity.SCHEMA_VERSION,
    exportSchema = true,
)
abstract class CheckmateDatabase : RoomDatabase() {

    abstract fun gameRecordDao(): GameRecordDao

    companion object {
        private const val DATABASE_NAME = "checkmate.db"

        /**
         * Single shared instance.
         *
         * Room's own connection pool handles concurrency, so one instance per process is both
         * sufficient and preferable — multiple instances of the same file invite `SQLITE_BUSY`.
         *
         * @param fallbackToDestructiveMigration defaults to false on purpose. A schema change must
         *   ship as a real [androidx.room.migration.Migration] (see [MIGRATIONS]); enabling
         *   destructive migration would drop the player's history without warning. Tests may pass
         *   true to keep a rebuild cheap.
         */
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
                            fallbackToDestructiveMigration()
                        }
                    }
                    .build()
                    .also { cached = it }
            }
        }

        /**
         * Explicit migrations, newest last.
         *
         * There are none at version 1 because there is nothing to migrate from. When the schema
         * changes, add a `Migration(1, 2)` here rather than bumping the version and relying on
         * destructive fallback — match history is the one piece of data this app cannot regenerate.
         */
        private val MIGRATIONS: Array<androidx.room.migration.Migration> = emptyArray()

        @Volatile
        private var cached: CheckmateDatabase? = null

        /** Test-only: drop the cached instance so an in-memory database can be rebuilt cleanly. */
        fun closeCached() {
            synchronized(this) {
                cached?.close()
                cached = null
            }
        }
    }
}
