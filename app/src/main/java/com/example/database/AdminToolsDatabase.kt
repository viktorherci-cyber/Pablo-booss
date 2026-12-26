package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ReportEntity::class,
        QuickReplyEntity::class,
        PunishmentTemplateEntity::class,
        ActionLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AdminToolsDatabase : RoomDatabase() {
    abstract fun reportDao(): ReportDao
    abstract fun quickReplyDao(): QuickReplyDao
    abstract fun punishmentDao(): PunishmentDao
    abstract fun actionLogDao(): ActionLogDao

    companion object {
        @Volatile
        private var INSTANCE: AdminToolsDatabase? = null

        fun getInstance(context: Context): AdminToolsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AdminToolsDatabase::class.java,
                    "admin_tools.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
