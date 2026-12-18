package com.nuri.asistan.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/** ViewModel'lerin kullanacağı tek giriş noktası. */
class ChatRepository(private val db: AppDatabase) {
    private val conversations = db.conversations()
    private val messages = db.messages()

    fun observeConversations(): Flow<List<ConversationSummary>> = conversations.observeSummaries()
    fun observeMessages(conversationId: Long): Flow<List<Message>> = messages.observe(conversationId)

    suspend fun newConversation(title: String = "Yeni sohbet"): Long =
        conversations.insert(Conversation(title = title))

    /** İlk kullanıcı mesajı gelince başlık boşsa ondan türet. */
    suspend fun addMessage(conversationId: Long, role: String, content: String): Long =
        db.withTransaction {
            val conv = conversations.get(conversationId)
            if (role == "user" && conv?.title == "Yeni sohbet") {
                conversations.rename(conversationId, content.lineSequence().first().take(40))
            }
            messages.insert(Message(conversationId = conversationId, role = role, content = content))
        }

    suspend fun updateMessage(id: Long, content: String) = messages.updateContent(id, content)
    suspend fun deleteConversation(id: Long) = conversations.delete(id)
    suspend fun rename(id: Long, title: String) = conversations.rename(id, title)
    suspend fun history(conversationId: Long): List<Message> = messages.list(conversationId)
    suspend fun conversationsInRange(from: Long, to: Long) = conversations.inRange(from, to)
    suspend fun messagesInRange(conversationId: Long, from: Long, to: Long) =
        messages.listInRange(conversationId, from, to)
}
