package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationSessionEntity::class,
        ChatMessageEntity::class,
        AssistantMemoryEntity::class,
        AppUsageEntity::class,
        AutomationAuditEntity::class,
        RoutineEntity::class,
        CountdownTimerEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class MaxxenDatabase : RoomDatabase() {
    abstract fun maxxenDao(): MaxxenDao

    companion object {
        @Volatile
        private var INSTANCE: MaxxenDatabase? = null

        fun getInstance(context: Context): MaxxenDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MaxxenDatabase::class.java,
                    "maxxenvoice_local.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
