package com.rai.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [AnalysisEntity::class],
    version = 1,
    exportSchema = true
)
abstract class RaiDatabase : RoomDatabase() {
    abstract fun analysisDao(): AnalysisDao

    companion object {
        const val DATABASE_NAME = "rai_analyses.db"

        /**
         * Example forward migration template kept ready for future schema additions
         * so user history is preserved safely across app updates.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // No-op until version 2 schema is introduced.
            }
        }

        fun create(context: Context): RaiDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                RaiDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
