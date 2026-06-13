package com.example.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val email: String,
    val passwordHash: String,
    val displayName: String,
    val profileBio: String = "Conversational Explorer",
    val usageCount: Int = 0,
    val mobileNumber: String = "",
    val contactEmail: String = ""
)

@Entity(tableName = "chat_threads")
data class ChatThreadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userEmail: String,
    val title: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    suspend fun getUserByEmail(email: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity)

    @Query("UPDATE users SET usageCount = usageCount + 1 WHERE email = :email")
    suspend fun incrementUsageCount(email: String)
}

@Dao
interface ChatThreadDao {
    @Query("SELECT * FROM chat_threads WHERE userEmail = :userEmail ORDER BY timestamp DESC")
    fun getThreadsForUserFlow(userEmail: String): Flow<List<ChatThreadEntity>>

    @Query("SELECT * FROM chat_threads WHERE userEmail = :userEmail ORDER BY timestamp DESC")
    suspend fun getThreadsForUser(userEmail: String): List<ChatThreadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThread(thread: ChatThreadEntity): Long

    @Query("UPDATE chat_threads SET title = :newTitle WHERE id = :threadId")
    suspend fun renameThread(threadId: Long, newTitle: String)

    @Query("DELETE FROM chat_threads WHERE id = :threadId")
    suspend fun deleteThread(threadId: Long)
}
