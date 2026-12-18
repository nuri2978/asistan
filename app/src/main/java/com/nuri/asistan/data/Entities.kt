package com.nuri.asistan.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity
data class Conversation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    foreignKeys = [ForeignKey(
        entity = Conversation::class,
        parentColumns = ["id"], childColumns = ["conversationId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("conversationId")],
)
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String,          // "user" | "assistant" | "tool"
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Asistanın kullanıcı hakkında öğrendiği/kaydettiği bilgiler (sistem prompt'una eklenir). */
@Entity
data class Memory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val source: String = "sohbet", // "sohbet" | "elle"
    val createdAt: Long = System.currentTimeMillis(),
)

/** Oluşturulan raporlar (Markdown). */
@Entity
data class Report(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val rangeFrom: Long,
    val rangeTo: Long,
    val markdown: String,
    val createdAt: Long = System.currentTimeMillis(),
)
