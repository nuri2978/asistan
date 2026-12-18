package com.nuri.asistan.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Sohbet listesi için özet satırı (son mesaj zamanı + mesaj sayısı). */
data class ConversationSummary(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val lastMessageAt: Long?,
    val messageCount: Int,
)

@Dao
interface ConversationDao {
    @Insert
    suspend fun insert(conversation: Conversation): Long

    @Query("UPDATE Conversation SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("DELETE FROM Conversation WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM Conversation WHERE id = :id")
    suspend fun get(id: Long): Conversation?

    @Query(
        """
        SELECT c.id, c.title, c.createdAt,
               MAX(m.createdAt) AS lastMessageAt,
               COUNT(m.id) AS messageCount
        FROM Conversation c LEFT JOIN Message m ON m.conversationId = c.id
        GROUP BY c.id
        ORDER BY COALESCE(MAX(m.createdAt), c.createdAt) DESC
        """
    )
    fun observeSummaries(): Flow<List<ConversationSummary>>

    /** Raporlama: tarih aralığında mesajı olan sohbetler. */
    @Query(
        """
        SELECT DISTINCT c.* FROM Conversation c
        JOIN Message m ON m.conversationId = c.id
        WHERE m.createdAt BETWEEN :from AND :to
        ORDER BY c.createdAt
        """
    )
    suspend fun inRange(from: Long, to: Long): List<Conversation>
}

@Dao
interface MessageDao {
    @Insert
    suspend fun insert(message: Message): Long

    /** Streaming bittiğinde asistan mesajının son halini yazmak için. */
    @Query("UPDATE Message SET content = :content WHERE id = :id")
    suspend fun updateContent(id: Long, content: String)

    @Query("SELECT * FROM Message WHERE conversationId = :conversationId ORDER BY createdAt, id")
    fun observe(conversationId: Long): Flow<List<Message>>

    @Query("SELECT * FROM Message WHERE conversationId = :conversationId ORDER BY createdAt, id")
    suspend fun list(conversationId: Long): List<Message>

    @Query(
        """
        SELECT * FROM Message
        WHERE conversationId = :conversationId AND createdAt BETWEEN :from AND :to
        ORDER BY createdAt, id
        """
    )
    suspend fun listInRange(conversationId: Long, from: Long, to: Long): List<Message>

    @Query("SELECT * FROM Message WHERE content LIKE '%' || :q || '%' ORDER BY createdAt DESC LIMIT :limit")
    suspend fun search(q: String, limit: Int = 50): List<Message>
}

@Dao
interface MemoryDao {
    @Insert suspend fun insert(m: Memory): Long
    @Query("UPDATE Memory SET content = :content WHERE id = :id") suspend fun update(id: Long, content: String)
    @Query("DELETE FROM Memory WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM Memory ORDER BY createdAt DESC") fun observe(): Flow<List<Memory>>
    @Query("SELECT * FROM Memory ORDER BY createdAt") suspend fun all(): List<Memory>
}

@Dao
interface ReportDao {
    @Insert suspend fun insert(r: Report): Long
    @Query("DELETE FROM Report WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM Report ORDER BY createdAt DESC") fun observe(): Flow<List<Report>>
    @Query("SELECT * FROM Report WHERE id = :id") suspend fun get(id: Long): Report?
}
