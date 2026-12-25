package com.example.bamachat.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

data class MessageFtsResult(
    val rowid: Long,
    val message_id: String,
    val conversation_id: String,
    val text: String,
    val is_user: Boolean,
    val timestamp: Long,
    val snippet: String
)

data class PersonaFeedbackStats(
    val helpfulCount: Int,
    val unhelpfulCount: Int
)

/** Counts rows removed only for one validated guest scope, including data derived from its messages. */
data class ScopedChatCleanupResult(
    val conversationIds: List<String>,
    val deletedMessages: Int,
    val deletedConversations: Int,
    val deletedFtsRows: Int,
    val deletedDerivedMemoryAndFeedbackRows: Int,
    val deletedKnowledgeChunks: Int = 0,
    val deletedKnowledgeEdges: Int = 0
)

data class LegacyScopeClaimResult(
    val conversationIds: List<String>,
    val claimedConversations: Int,
    val claimedMessages: Int,
    val claimedKnowledgeChunks: Int = 0,
    val claimedKnowledgeEdges: Int = 0
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_tasks WHERE ownerScope = :scope ORDER BY done, createdAt DESC, text")
    fun observeTasks(scope: String): Flow<List<ChatTaskEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTask(task: ChatTaskEntity)

    @Query("UPDATE chat_tasks SET done = :done, reminderMinute = NULL WHERE ownerScope = :scope AND conversationId = :id AND text = :text")
    suspend fun setTaskDone(scope: String, id: String, text: String, done: Boolean)

    @Query("DELETE FROM chat_tasks WHERE ownerScope = :scope AND conversationId = :id AND text = :text")
    suspend fun removeTask(scope: String, id: String, text: String)


    @Query("""UPDATE chat_tasks SET priority = :priority, dueDay = :day, reminderMinute = :minute
        WHERE ownerScope = :scope AND conversationId = :id AND text = :text AND done = 0""")
    suspend fun planTask(scope: String, id: String, text: String, priority: Int, day: Long?, minute: Int?): Int

    @Query("""SELECT * FROM chat_tasks WHERE ownerScope = :scope AND done = 0
        AND dueDay IS NOT NULL AND reminderMinute IS NOT NULL ORDER BY dueDay, reminderMinute""")
    fun reminders(scope: String): Flow<List<ChatTaskEntity>>

    @Query("""UPDATE chat_tasks SET reminderMinute = NULL WHERE ownerScope = :scope
        AND done = 0 AND dueDay = :day AND reminderMinute = :minute""")
    suspend fun consumeReminders(scope: String, day: Long, minute: Int): Int

    // ===== Conversations =====
    @Query("SELECT * FROM conversations WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    fun getConversationsForScope(ownerScope: String): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id AND ownerScope = :ownerScope LIMIT 1")
    suspend fun getConversationByIdAndScope(id: String, ownerScope: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertConversation(conversation: ConversationEntity)

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateConversation(conversation: ConversationEntity)

    @Query("SELECT ownerScope FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversationOwnerScopeById(id: String): String?

    @Query("UPDATE conversations SET title = :title, createdAt = :createdAt, updatedAt = :updatedAt, personaName = :personaName WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun updateConversationInScope(
        id: String,
        ownerScope: String,
        title: String,
        createdAt: Long,
        updatedAt: Long,
        personaName: String
    ): Int

    @Transaction
    suspend fun upsertConversationInScope(conversation: ConversationEntity) {
        val existingScope = getConversationOwnerScopeById(conversation.id)
        if (existingScope == null) {
            insertConversation(conversation)
        } else {
            check(existingScope == conversation.ownerScope) {
                "Conversation ID collision across owner scopes"
            }
            check(
                updateConversationInScope(
                    conversation.id,
                    conversation.ownerScope,
                    conversation.title,
                    conversation.createdAt,
                    conversation.updatedAt,
                    conversation.personaName
                ) == 1
            ) { "Conversation could not be updated in its owner scope" }
        }
    }

    @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun renameConversation(id: String, ownerScope: String, title: String, updatedAt: Long): Int

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun touchConversation(id: String, ownerScope: String, updatedAt: Long): Int

    @Query("UPDATE conversations SET personaName = :personaName WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun updateConversationPersonaName(id: String, ownerScope: String, personaName: String): Int

    @Query("DELETE FROM conversations WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteConversation(id: String, ownerScope: String): Int

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()

    // ===== Messages =====
    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId AND ownerScope = :ownerScope ORDER BY timestamp ASC")
    fun getMessagesForConversationAndScope(conversationId: String, ownerScope: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE id = :messageId AND ownerScope = :ownerScope LIMIT 1")
    suspend fun getMessageByIdAndScope(messageId: String, ownerScope: String): ChatMessageEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("SELECT ownerScope FROM chat_messages WHERE id = :id LIMIT 1")
    suspend fun getMessageOwnerScopeById(id: String): String?

    @Query("UPDATE chat_messages SET conversationId = :conversationId, text = :text, isUser = :isUser, timestamp = :timestamp, imageUrl = :imageUrl, sourcesJson = :sourcesJson, webFetchedAtIso = :webFetchedAtIso WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun updateMessageInScope(
        id: String,
        ownerScope: String,
        conversationId: String,
        text: String,
        isUser: Boolean,
        timestamp: Long,
        imageUrl: String?,
        sourcesJson: String?,
        webFetchedAtIso: String?
    ): Int

    @Transaction
    suspend fun upsertMessageInScope(message: ChatMessageEntity) {
        check(getConversationByIdAndScope(message.conversationId, message.ownerScope) != null) {
            "Message conversation is not owned by the same scope"
        }
        val existingScope = getMessageOwnerScopeById(message.id)
        if (existingScope == null) {
            insertMessage(message)
        } else {
            check(existingScope == message.ownerScope) { "Message ID collision across owner scopes" }
            check(
                updateMessageInScope(
                    message.id,
                    message.ownerScope,
                    message.conversationId,
                    message.text,
                    message.isUser,
                    message.timestamp,
                    message.imageUrl,
                    message.sourcesJson,
                    message.webFetchedAtIso
                ) == 1
            ) { "Message could not be updated in its owner scope" }
        }
    }

    @Query("DELETE FROM chat_messages WHERE id = :messageId AND ownerScope = :ownerScope")
    suspend fun deleteMessage(messageId: String, ownerScope: String): Int

    // ===== FTS4 Message Search =====
    @Query("SELECT f.rowid, f.message_id, f.conversation_id, f.text, f.is_user, f.timestamp, snippet(chat_messages_fts, '<b>', '</b>', '...', -1, 20) AS snippet FROM chat_messages_fts AS f INNER JOIN chat_messages AS m ON m.id = f.message_id AND m.conversationId = f.conversation_id WHERE chat_messages_fts MATCH :query AND m.ownerScope = :ownerScope ORDER BY f.rowid DESC LIMIT :limit")
    suspend fun searchMessagesFtsForScope(query: String, ownerScope: String, limit: Int = 30): List<MessageFtsResult>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessageFts(fts: ChatMessageFtsEntity)

    @Query("DELETE FROM chat_messages_fts WHERE message_id = :messageId")
    suspend fun deleteMessageFts(messageId: String)

    @Query("DELETE FROM chat_messages_fts WHERE conversation_id = :conversationId")
    suspend fun deleteMessagesFtsForConversation(conversationId: String)

    @Query("DELETE FROM chat_messages_fts")
    suspend fun deleteAllMessagesFts()

    @Query("DELETE FROM chat_messages WHERE conversationId = :conversationId AND ownerScope = :ownerScope")
    suspend fun deleteMessagesForConversation(conversationId: String, ownerScope: String): Int

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAllMessages()

    @Query("SELECT id FROM conversations WHERE ownerScope = :ownerScope")
    suspend fun getConversationIdsForScope(ownerScope: String): List<String>

    @Query("SELECT * FROM conversations ORDER BY id")
    suspend fun getAllConversationsSnapshot(): List<ConversationEntity>

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId AND ownerScope = :ownerScope ORDER BY timestamp ASC")
    suspend fun getMessagesSnapshot(conversationId: String, ownerScope: String): List<ChatMessageEntity>

    @Query("SELECT COUNT(*) FROM conversations WHERE ownerScope = :ownerScope")
    suspend fun countConversationsForScope(ownerScope: String): Int

    @Query("SELECT COUNT(*) FROM chat_messages WHERE ownerScope = :ownerScope")
    suspend fun countMessagesForScope(ownerScope: String): Int

    @Query("UPDATE chat_messages SET ownerScope = :accountScope WHERE ownerScope = :legacyScope")
    suspend fun claimLegacyMessages(accountScope: String, legacyScope: String): Int

    @Query("UPDATE conversations SET ownerScope = :accountScope WHERE ownerScope = :legacyScope")
    suspend fun claimLegacyConversations(accountScope: String, legacyScope: String): Int

    @Query("UPDATE knowledge_chunks SET ownerScope = :accountScope WHERE ownerScope = :legacyScope")
    suspend fun claimLegacyKnowledgeChunks(accountScope: String, legacyScope: String): Int

    @Query("UPDATE knowledge_edges SET ownerScope = :accountScope WHERE ownerScope = :legacyScope")
    suspend fun claimLegacyKnowledgeEdges(accountScope: String, legacyScope: String): Int

    @Query(
        "UPDATE knowledge_edges SET " +
            "weight = MAX(weight, COALESCE((" +
            "SELECT legacy.weight FROM knowledge_edges AS legacy " +
            "WHERE legacy.ownerScope = :legacyScope " +
            "AND legacy.fromConcept = knowledge_edges.fromConcept " +
            "AND legacy.relation = knowledge_edges.relation " +
            "AND legacy.toConcept = knowledge_edges.toConcept LIMIT 1" +
            "), weight)), " +
            "updatedAt = MAX(updatedAt, COALESCE((" +
            "SELECT legacy.updatedAt FROM knowledge_edges AS legacy " +
            "WHERE legacy.ownerScope = :legacyScope " +
            "AND legacy.fromConcept = knowledge_edges.fromConcept " +
            "AND legacy.relation = knowledge_edges.relation " +
            "AND legacy.toConcept = knowledge_edges.toConcept LIMIT 1" +
            "), updatedAt)) " +
            "WHERE ownerScope = :accountScope AND EXISTS (" +
            "SELECT 1 FROM knowledge_edges AS legacy " +
            "WHERE legacy.ownerScope = :legacyScope " +
            "AND legacy.fromConcept = knowledge_edges.fromConcept " +
            "AND legacy.relation = knowledge_edges.relation " +
            "AND legacy.toConcept = knowledge_edges.toConcept)"
    )
    suspend fun mergeDuplicateLegacyKnowledgeEdges(accountScope: String, legacyScope: String): Int

    @Query(
        "DELETE FROM knowledge_edges WHERE ownerScope = :legacyScope AND EXISTS (" +
            "SELECT 1 FROM knowledge_edges AS account " +
            "WHERE account.ownerScope = :accountScope " +
            "AND account.fromConcept = knowledge_edges.fromConcept " +
            "AND account.relation = knowledge_edges.relation " +
            "AND account.toConcept = knowledge_edges.toConcept)"
    )
    suspend fun deleteDuplicateLegacyKnowledgeEdges(accountScope: String, legacyScope: String): Int

    @Transaction
    suspend fun restoreScopedConversation(
        conversation: ConversationEntity,
        messages: List<ChatMessageEntity>
    ) {
        require(ChatOwnerScope.isAccount(conversation.ownerScope)) { "Restore requires an account scope" }
        require(messages.all { it.ownerScope == conversation.ownerScope && it.conversationId == conversation.id }) {
            "Restored messages must match the conversation owner scope"
        }
        upsertConversationInScope(conversation)
        messages.forEach { message ->
            upsertMessageInScope(message)
            deleteMessageFts(message.id)
            insertMessageFts(
                ChatMessageFtsEntity(
                    messageId = message.id,
                    conversationId = message.conversationId,
                    text = message.text,
                    isUser = message.isUser,
                    timestamp = message.timestamp
                )
            )
        }
    }

    @Query("DELETE FROM chat_messages_fts WHERE conversation_id IN (SELECT id FROM conversations WHERE ownerScope = :ownerScope)")
    suspend fun deleteMessageFtsForScope(ownerScope: String): Int

    @Query("DELETE FROM chat_messages WHERE ownerScope = :ownerScope")
    suspend fun deleteMessagesForScope(ownerScope: String): Int

    @Query("DELETE FROM conversations WHERE ownerScope = :ownerScope")
    suspend fun deleteConversationsForScope(ownerScope: String): Int

    @Query("DELETE FROM persona_memory WHERE sourceMessageId IN (SELECT id FROM chat_messages WHERE ownerScope = :ownerScope)")
    suspend fun deletePersonaMemoryForMessageScope(ownerScope: String): Int

    @Query("DELETE FROM persona_feedback WHERE messageId IN (SELECT id FROM chat_messages WHERE ownerScope = :ownerScope)")
    suspend fun deletePersonaFeedbackForMessageScope(ownerScope: String): Int

    @Query("DELETE FROM user_memory_facts WHERE sourceMessageId IN (SELECT id FROM chat_messages WHERE ownerScope = :ownerScope)")
    suspend fun deleteUserMemoryFactsForMessageScope(ownerScope: String): Int

    @Query("DELETE FROM knowledge_chunks WHERE ownerScope = :ownerScope")
    suspend fun deleteKnowledgeChunksForScope(ownerScope: String): Int

    @Query("DELETE FROM knowledge_edges WHERE ownerScope = :ownerScope")
    suspend fun deleteKnowledgeEdgesForScope(ownerScope: String): Int

    @Transaction
    suspend fun deleteChatDataForScope(ownerScope: String): ScopedChatCleanupResult {
        require(ChatOwnerScope.isGuest(ownerScope)) { "Only guest scopes can be selectively cleared" }
        val conversationIds = getConversationIdsForScope(ownerScope)
        val deletedDerivedMemoryAndFeedbackRows =
            deletePersonaMemoryForMessageScope(ownerScope) +
                deletePersonaFeedbackForMessageScope(ownerScope) +
                deleteUserMemoryFactsForMessageScope(ownerScope)
        val deletedKnowledgeChunks = deleteKnowledgeChunksForScope(ownerScope)
        val deletedKnowledgeEdges = deleteKnowledgeEdgesForScope(ownerScope)
        val deletedFtsRows = deleteMessageFtsForScope(ownerScope)
        val deletedMessages = deleteMessagesForScope(ownerScope)
        val deletedConversations = deleteConversationsForScope(ownerScope)
        return ScopedChatCleanupResult(
            conversationIds = conversationIds,
            deletedMessages = deletedMessages,
            deletedConversations = deletedConversations,
            deletedFtsRows = deletedFtsRows,
            deletedDerivedMemoryAndFeedbackRows = deletedDerivedMemoryAndFeedbackRows,
            deletedKnowledgeChunks = deletedKnowledgeChunks,
            deletedKnowledgeEdges = deletedKnowledgeEdges
        )
    }

    @Query("DELETE FROM persona_memory")
    suspend fun deleteAllPersonaMemory()

    @Query("DELETE FROM persona_feedback")
    suspend fun deleteAllPersonaFeedback()

    @Query("DELETE FROM persona_prompt_versions")
    suspend fun deleteAllPromptVersions()

    @Query("DELETE FROM user_memory_facts")
    suspend fun deleteAllUserMemoryFacts()

    @Query("DELETE FROM knowledge_chunks")
    suspend fun deleteAllKnowledgeChunks()

    @Query("DELETE FROM knowledge_edges")
    suspend fun deleteAllKnowledgeEdges()

    @Query("DELETE FROM persona_training_examples")
    suspend fun deleteAllPersonaTrainingExamples()

    // ===== Persona Memory =====
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersonaMemory(memory: PersonaMemoryEntity)

    @Query(
        "SELECT * FROM persona_memory " +
            "WHERE personaName = :personaName " +
            "ORDER BY updatedAt DESC LIMIT :limit"
    )
    suspend fun getRecentMemoryForPersona(personaName: String, limit: Int): List<PersonaMemoryEntity>

    @Query(
        "DELETE FROM persona_memory " +
            "WHERE personaName = :personaName AND id NOT IN (" +
            "SELECT id FROM persona_memory WHERE personaName = :personaName ORDER BY updatedAt DESC LIMIT :keep" +
            ")"
    )
    suspend fun trimPersonaMemory(personaName: String, keep: Int)

    // ===== Persona Feedback =====
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersonaFeedback(feedback: PersonaFeedbackEntity)

    @Query("SELECT helpful FROM persona_feedback WHERE messageId = :messageId LIMIT 1")
    suspend fun getFeedbackForMessage(messageId: String): Boolean?

    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN helpful = 1 THEN 1 ELSE 0 END), 0) AS helpfulCount, " +
            "COALESCE(SUM(CASE WHEN helpful = 0 THEN 1 ELSE 0 END), 0) AS unhelpfulCount " +
            "FROM persona_feedback WHERE personaName = :personaName"
    )
    suspend fun getFeedbackStatsForPersona(personaName: String): PersonaFeedbackStats

    // ===== Prompt Versionen =====
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPromptVersion(version: PersonaPromptVersionEntity)

    @Query(
        "SELECT * FROM persona_prompt_versions " +
            "WHERE personaName = :personaName " +
            "ORDER BY createdAt DESC LIMIT :limit"
    )
    suspend fun getPromptVersionsForPersona(personaName: String, limit: Int): List<PersonaPromptVersionEntity>

    @Query("SELECT * FROM persona_prompt_versions WHERE id = :id LIMIT 1")
    suspend fun getPromptVersionById(id: Long): PersonaPromptVersionEntity?

    @Query(
        "SELECT * FROM persona_prompt_versions " +
            "WHERE personaName = :personaName ORDER BY createdAt DESC LIMIT 1"
    )
    suspend fun getLatestPromptVersionForPersona(personaName: String): PersonaPromptVersionEntity?

    // ===== Persistent User Memory =====
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserMemoryFact(fact: UserMemoryFactEntity)

    @Query(
        "SELECT * FROM user_memory_facts " +
            "WHERE personaName IN (:personaName, 'GLOBAL') " +
            "ORDER BY updatedAt DESC LIMIT :limit"
    )
    suspend fun getUserMemoryFactsForPersona(personaName: String, limit: Int): List<UserMemoryFactEntity>

    @Query(
        "DELETE FROM user_memory_facts " +
            "WHERE personaName = :personaName AND id NOT IN (" +
            "SELECT id FROM user_memory_facts WHERE personaName = :personaName ORDER BY updatedAt DESC LIMIT :keep" +
            ")"
    )
    suspend fun trimUserMemoryFacts(personaName: String, keep: Int)

    // ===== Local RAG / Knowledge Chunks =====
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnowledgeChunk(chunk: KnowledgeChunkEntity)

    @Query(
        "SELECT * FROM knowledge_chunks " +
            "WHERE ownerScope = :ownerScope AND (" +
            "lower(content) LIKE :query OR lower(keywords) LIKE :query OR lower(sourceTitle) LIKE :query) " +
            "ORDER BY createdAt DESC LIMIT :limit"
    )
    suspend fun searchKnowledgeChunks(
        ownerScope: String,
        query: String,
        limit: Int
    ): List<KnowledgeChunkEntity>

    // ===== Knowledge Graph =====
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnowledgeEdge(edge: KnowledgeEdgeEntity)

    @Query("SELECT * FROM knowledge_edges WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun getKnowledgeEdges(ownerScope: String, limit: Int): List<KnowledgeEdgeEntity>

    @Query("SELECT COUNT(*) FROM knowledge_chunks WHERE ownerScope = :ownerScope")
    suspend fun countKnowledgeChunksForScope(ownerScope: String): Int

    @Query("SELECT COUNT(*) FROM knowledge_edges WHERE ownerScope = :ownerScope")
    suspend fun countKnowledgeEdgesForScope(ownerScope: String): Int

    // ===== Persona Training (Feature 5) =====
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersonaTrainingExample(example: PersonaTrainingExampleEntity)

    @Query(
        "SELECT * FROM persona_training_examples " +
            "WHERE personaName = :personaName AND enabled = 1 " +
            "ORDER BY updatedAt DESC LIMIT :limit"
    )
    suspend fun getTrainingExamplesForPersona(personaName: String, limit: Int): List<PersonaTrainingExampleEntity>

    @Query(
        "DELETE FROM persona_training_examples " +
            "WHERE personaName = :personaName AND id NOT IN (" +
            "SELECT id FROM persona_training_examples WHERE personaName = :personaName ORDER BY updatedAt DESC LIMIT :keep" +
            ")"
    )
    suspend fun trimTrainingExamples(personaName: String, keep: Int)
}
