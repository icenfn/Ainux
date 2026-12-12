package com.ainux.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ainux.data.entity.CommandLogEntity
import com.ainux.data.entity.ConversationEntity
import com.ainux.data.entity.LinuxInstanceEntity
import com.ainux.data.entity.MessageEntity
import com.ainux.data.entity.ModelConfigEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LinuxDao {
    @Query("SELECT * FROM linux_instances ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<LinuxInstanceEntity>>

    @Query("SELECT * FROM linux_instances ORDER BY createdAt DESC")
    suspend fun listAll(): List<LinuxInstanceEntity>

    @Query("SELECT * FROM linux_instances WHERE id = :id")
    fun observe(id: Long): Flow<LinuxInstanceEntity?>

    @Query("SELECT * FROM linux_instances WHERE id = :id")
    suspend fun get(id: Long): LinuxInstanceEntity?

    @Query("SELECT COUNT(*) FROM linux_instances")
    suspend fun count(): Int

    @Insert
    suspend fun insert(entity: LinuxInstanceEntity): Long

    @Update
    suspend fun update(entity: LinuxInstanceEntity)

    @Delete
    suspend fun delete(entity: LinuxInstanceEntity)

    @Query("DELETE FROM linux_instances WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun get(id: Long): ConversationEntity?

    @Insert
    suspend fun insert(entity: ConversationEntity): Long

    @Update
    suspend fun update(entity: ConversationEntity)

    @Query("UPDATE conversations SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE conversations SET title = :title, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: Long, title: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE conversations SET updatedAt = :now WHERE id = :id")
    suspend fun touch(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeByConversation(conversationId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    suspend fun listByConversation(conversationId: Long): List<MessageEntity>

    @Insert
    suspend fun insert(entity: MessageEntity): Long

    @Query("UPDATE messages SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteByConversation(conversationId: Long)
}

@Dao
interface ModelConfigDao {
    @Query("SELECT * FROM model_configs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ModelConfigEntity>>

    @Query("SELECT * FROM model_configs WHERE active = 1 LIMIT 1")
    fun observeActive(): Flow<ModelConfigEntity?>

    @Query("SELECT * FROM model_configs WHERE active = 1 LIMIT 1")
    suspend fun active(): ModelConfigEntity?

    @Query("SELECT * FROM model_configs WHERE id = :id")
    suspend fun get(id: Long): ModelConfigEntity?

    @Insert
    suspend fun insert(entity: ModelConfigEntity): Long

    @Update
    suspend fun update(entity: ModelConfigEntity)

    @Query("UPDATE model_configs SET active = 0")
    suspend fun clearActive()

    @Query("UPDATE model_configs SET active = 1 WHERE id = :id")
    suspend fun setActive(id: Long)

    @Query("DELETE FROM model_configs WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CommandLogDao {
    @Query("SELECT * FROM command_logs ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<CommandLogEntity>>

    @Insert
    suspend fun insert(entity: CommandLogEntity)
}
