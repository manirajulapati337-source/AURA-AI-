package com.example.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM knowledge_base ORDER BY timestamp DESC")
    fun getAllKnowledgeFlow(): Flow<List<KnowledgeEntry>>

    @Query("SELECT * FROM knowledge_base ORDER BY timestamp DESC")
    suspend fun getAllKnowledge(): List<KnowledgeEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnowledge(entry: KnowledgeEntry)

    @Delete
    suspend fun deleteKnowledge(entry: KnowledgeEntry)

    @Query("DELETE FROM knowledge_base")
    suspend fun clearAllKnowledge()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM user_memory ORDER BY timestamp DESC")
    fun getAllMemoryFlow(): Flow<List<MemoryEntry>>

    @Query("SELECT * FROM user_memory ORDER BY timestamp DESC")
    suspend fun getAllMemory(): List<MemoryEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(entry: MemoryEntry)

    @Delete
    suspend fun deleteMemory(entry: MemoryEntry)

    @Query("DELETE FROM user_memory")
    suspend fun clearAllMemory()
}

@Dao
interface AppSettingDao {
    @Query("SELECT * FROM app_settings WHERE `key` = :settingKey LIMIT 1")
    suspend fun getSetting(settingKey: String): AppSettingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSetting(setting: AppSettingEntity)
}
