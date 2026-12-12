package com.ainux.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "linux_instances")
data class LinuxInstanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val distroId: String,
    val distroName: String,
    val version: String,
    val imageUrl: String,
    val rootfsPath: String,
    val createdAt: Long = System.currentTimeMillis(),
    val lastStartedAt: Long = 0L,
    /** JSON object, shared settings every distro understands. */
    val commonSettings: String = "{}",
    /** JSON object, distro specific settings. */
    val distroSettings: String = "{}"
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "messages", indices = [Index("conversationId")])
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    /** user | assistant | system | tool */
    val role: String,
    val content: String,
    val pinned: Boolean = false,
    val toolName: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "model_configs")
data class ModelConfigEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** openai_compatible | openai_responses | zhipu | deepseek */
    val provider: String,
    val baseUrl: String,
    val modelName: String,
    val temperature: Double = 0.7,
    val active: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "command_logs", indices = [Index("instanceId")])
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val instanceId: Long,
    val command: String,
    val exitCode: Int = -1,
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)
