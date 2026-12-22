package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [PresetEntity::class, AppBindingEntity::class],
    version = 1,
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
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
