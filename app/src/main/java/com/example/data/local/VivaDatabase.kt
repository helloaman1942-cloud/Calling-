package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DeviceEntity::class,
        SavedContactEntity::class,
        ConnectionHistoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class VivaDatabase : RoomDatabase() {
    abstract fun vivaDao(): VivaDao

    companion object {
        @Volatile
        private var INSTANCE: VivaDatabase? = null

        fun getInstance(context: Context): VivaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VivaDatabase::class.java,
                    "viva_bluetooth.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
