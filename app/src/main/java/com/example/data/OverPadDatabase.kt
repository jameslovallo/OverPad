package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PresetEntity::class, AppBindingEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(OverPadTypeConverters::class)
abstract class OverPadDatabase : RoomDatabase() {
    abstract fun overPadDao(): OverPadDao

    companion object {
        @Volatile
        private var INSTANCE: OverPadDatabase? = null

        fun getInstance(context: Context): OverPadDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OverPadDatabase::class.java,
                    "operpad.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `app_bindings_new` (" +
                        "`packageName` TEXT NOT NULL, " +
                        "`activityClassName` TEXT NOT NULL, " +
                        "`appLabel` TEXT NOT NULL, " +
                        "`presetId` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`packageName`, `activityClassName`))"
                )
                db.execSQL(
                    "INSERT INTO `app_bindings_new` " +
                        "(`packageName`, `activityClassName`, `appLabel`, `presetId`, `updatedAt`) " +
                        "SELECT `packageName`, '', `appLabel`, `presetId`, `updatedAt` FROM `app_bindings`"
                )
                db.execSQL("DROP TABLE `app_bindings`")
                db.execSQL("ALTER TABLE `app_bindings_new` RENAME TO `app_bindings`")
            }
        }
    }
}
