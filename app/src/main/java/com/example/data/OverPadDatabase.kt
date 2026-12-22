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
    version = 8,
    exportSchema = false
)
@TypeConverters(OverPadTypeConverters::class)
abstract class OverPadDatabase : RoomDatabase() {
    abstract fun overPadDao(): OverPadDao

    companion object {
        @Volatile
        private var INSTANCE: OverPadDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE presets ADD COLUMN leftMoveZoneEnabled INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `presets_new` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `opacity` REAL NOT NULL,
                        `gridRows` INTEGER NOT NULL,
                        `snapToGrid` INTEGER NOT NULL,
                        `leftMoveZoneEnabled` INTEGER NOT NULL,
                        `fpsRightZoneEnabled` INTEGER NOT NULL,
                        `fpsLookSensitivity` REAL NOT NULL,
                        `triggerDragAimEnabled` INTEGER NOT NULL,
                        `triggerDragMode` TEXT NOT NULL,
                        `triggerDragRadiusDp` REAL NOT NULL,
                        `invertRightY` INTEGER NOT NULL,
                        `controlsJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `presets_new` (
                        id, name, description, category, isBuiltIn, opacity, gridRows,
                        snapToGrid, leftMoveZoneEnabled, fpsRightZoneEnabled, fpsLookSensitivity,
                        triggerDragAimEnabled, triggerDragMode, triggerDragRadiusDp, invertRightY,
                        controlsJson, updatedAt
                    )
                    SELECT
                        id, name, description, category, isBuiltIn, opacity, 20,
                        snapToGrid, leftMoveZoneEnabled, fpsRightZoneEnabled, fpsLookSensitivity,
                        triggerDragAimEnabled, triggerDragMode, triggerDragRadiusDp, invertRightY,
                        controlsJson, updatedAt
                    FROM `presets`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `presets`")
                db.execSQL("ALTER TABLE `presets_new` RENAME TO `presets`")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE presets ADD COLUMN sprintButton TEXT DEFAULT NULL"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE presets SET fpsLookSensitivity = 4.0"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE presets ADD COLUMN leftTouchSplit REAL NOT NULL DEFAULT 0.5"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `presets_new` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `opacity` REAL NOT NULL,
                        `leftTouchSplit` REAL NOT NULL,
                        `leftMoveZoneEnabled` INTEGER NOT NULL,
                        `fpsRightZoneEnabled` INTEGER NOT NULL,
                        `fpsLookSensitivity` REAL NOT NULL,
                        `triggerDragAimEnabled` INTEGER NOT NULL,
                        `triggerDragMode` TEXT NOT NULL,
                        `triggerDragRadiusDp` REAL NOT NULL,
                        `invertRightY` INTEGER NOT NULL,
                        `controlsJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `sprintButton` TEXT DEFAULT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `presets_new` (
                        id, name, description, category, isBuiltIn, opacity, leftTouchSplit,
                        leftMoveZoneEnabled, fpsRightZoneEnabled, fpsLookSensitivity,
                        triggerDragAimEnabled, triggerDragMode, triggerDragRadiusDp, invertRightY,
                        controlsJson, updatedAt, sprintButton
                    )
                    SELECT
                        id, name, description, category, isBuiltIn, opacity, leftTouchSplit,
                        leftMoveZoneEnabled, fpsRightZoneEnabled, fpsLookSensitivity,
                        triggerDragAimEnabled, triggerDragMode, triggerDragRadiusDp, invertRightY,
                        controlsJson, updatedAt, sprintButton
                    FROM `presets`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `presets`")
                db.execSQL("ALTER TABLE `presets_new` RENAME TO `presets`")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE presets ADD COLUMN theme TEXT NOT NULL DEFAULT 'XBOX'"
                )
            }
        }

        fun getInstance(context: Context): OverPadDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OverPadDatabase::class.java,
                    "operpad.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
