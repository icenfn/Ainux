package com.ainux.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.ainux.data.dao.CommandLogDao
import com.ainux.data.dao.ConversationDao
import com.ainux.data.dao.LinuxDao
import com.ainux.data.dao.MessageDao
import com.ainux.data.dao.ModelConfigDao
import com.ainux.data.entity.CommandLogEntity
import com.ainux.data.entity.ConversationEntity
import com.ainux.data.entity.LinuxInstanceEntity
import com.ainux.data.entity.MessageEntity
import com.ainux.data.entity.ModelConfigEntity

@Database(
    entities = [
        LinuxInstanceEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        ModelConfigEntity::class,
        CommandLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AinuxDatabase : RoomDatabase() {
    abstract fun linuxDao(): LinuxDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun modelConfigDao(): ModelConfigDao
    abstract fun commandLogDao(): CommandLogDao

    companion object {
        @Volatile
        private var instance: AinuxDatabase? = null

        fun get(context: Context): AinuxDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AinuxDatabase::class.java,
                    "ainux.db"
                )
                    // Version 1 is the first shipped schema; destructive fallback keeps
                    // development installs usable until migrations are added.
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
