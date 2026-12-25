package com.example.bamachat.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "conversations",
    indices = [
        Index(value = ["ownerScope"]),
        Index(value = ["id", "ownerScope"], unique = true)
    ]
)
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val personaName: String = "ASSISTANT",
    @ColumnInfo(defaultValue = "'legacy:unclassified'")
    val ownerScope: String
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id", "ownerScope"],
            childColumns = ["conversationId", "ownerScope"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["conversationId"]),
        Index(value = ["ownerScope"]),
        Index(value = ["conversationId", "ownerScope"])
    ]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val text: String,
    val isUser: Boolean,
    val timestamp: Long,
    val imageUrl: String? = null,
    val sourcesJson: String? = null,
    val webFetchedAtIso: String? = null,
    @ColumnInfo(defaultValue = "'legacy:unclassified'")
    val ownerScope: String
)

@Entity(
    tableName = "persona_memory",
    indices = [Index(value = ["personaName"]), Index(value = ["updatedAt"])]
)
data class PersonaMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personaName: String,
    val memoryText: String,
    val sourceMessageId: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "persona_feedback",
    indices = [Index(value = ["personaName"]), Index(value = ["messageId"], unique = true)]
)
data class PersonaFeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personaName: String,
    val messageId: String,
    val helpful: Boolean,
    val note: String? = null,
    val createdAt: Long
)

@Entity(
    tableName = "persona_prompt_versions",
    indices = [Index(value = ["personaName"]), Index(value = ["createdAt"])]
)
data class PersonaPromptVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personaName: String,
    val promptText: String,
    val source: String = "manual_edit",
    val createdAt: Long,
    val isRollbackPoint: Boolean = false
)

@Entity(
    tableName = "user_memory_facts",
    indices = [Index(value = ["personaName"]), Index(value = ["updatedAt"])]
)
data class UserMemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personaName: String,
    val factText: String,
    val confidence: Float = 0.6f,
    val sourceMessageId: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "knowledge_chunks",
    indices = [
        Index(value = ["ownerScope"]),
        Index(value = ["ownerScope", "sourceTitle"]),
        Index(value = ["ownerScope", "createdAt"])
    ]
)
data class KnowledgeChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceTitle: String,
    val content: String,
    val keywords: String,
    val sourceType: String = "text",
    val createdAt: Long,
    @ColumnInfo(defaultValue = "'legacy:unclassified'")
    val ownerScope: String
)

@Entity(
    tableName = "knowledge_edges",
    indices = [
        Index(value = ["ownerScope"]),
        Index(value = ["ownerScope", "fromConcept"]),
        Index(value = ["ownerScope", "toConcept"]),
        Index(value = ["ownerScope", "fromConcept", "relation", "toConcept"], unique = true)
    ]
)
data class KnowledgeEdgeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromConcept: String,
    val relation: String,
    val toConcept: String,
    val weight: Float = 1.0f,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "'legacy:unclassified'")
    val ownerScope: String
)

@Entity(
    tableName = "persona_training_examples",
    indices = [Index(value = ["personaName"]), Index(value = ["updatedAt"])]
)
data class PersonaTrainingExampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personaName: String,
    val userInput: String,
    val idealResponse: String,
    val source: String = "manual",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val enabled: Boolean = true
)

@Fts4
@Entity(tableName = "chat_messages_fts")
data class ChatMessageFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid")
    val rowid: Long = 0,
    @ColumnInfo(name = "message_id")
    val messageId: String,
    @ColumnInfo(name = "conversation_id")
    val conversationId: String,
    @ColumnInfo(name = "text")
    val text: String,
    @ColumnInfo(name = "is_user")
    val isUser: Boolean,
    @ColumnInfo(name = "timestamp")
    val timestamp: Long
)

@Entity(
    tableName = "chat_tasks",
    primaryKeys = ["conversationId", "ownerScope", "text"],
    foreignKeys = [ForeignKey(
        entity = ConversationEntity::class,
        parentColumns = ["id", "ownerScope"],
        childColumns = ["conversationId", "ownerScope"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["ownerScope"])]
)
data class ChatTaskEntity(
    val conversationId: String,
    val ownerScope: String,
    val text: String,
    val createdAt: Long,
    val done: Boolean = false,
    @ColumnInfo(defaultValue = "1") val priority: Int = 1,
    val dueDay: Long? = null,
    val reminderMinute: Int? = null
)
