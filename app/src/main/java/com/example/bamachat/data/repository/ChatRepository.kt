package com.example.bamachat.data.repository

import com.example.bamachat.data.local.ChatDao
import com.example.bamachat.data.local.ChatTaskEntity
import com.example.bamachat.data.local.ChatMessageEntity
import com.example.bamachat.data.local.ChatMessageFtsEntity
import com.example.bamachat.data.local.ChatOwnerScope
import com.example.bamachat.data.local.ConversationEntity
import com.example.bamachat.data.local.KnowledgeChunkEntity
import com.example.bamachat.data.local.KnowledgeEdgeEntity
import com.example.bamachat.data.local.MessageFtsResult
import com.example.bamachat.data.local.PersonaFeedbackEntity
import com.example.bamachat.data.local.PersonaFeedbackStats
import com.example.bamachat.data.local.PersonaMemoryEntity
import com.example.bamachat.data.local.PersonaPromptVersionEntity
import com.example.bamachat.data.local.PersonaTrainingExampleEntity
import com.example.bamachat.data.local.UserMemoryFactEntity
import com.example.bamachat.data.model.ChatMessage
import com.example.bamachat.data.model.ChatSource
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository für Chat-Daten (Conversations + Messages).
 * Persistiert in Room. Provider-Aufrufe (OpenRouter, Ollama, Gemini) macht das ChatViewModel direkt.
 */
class ChatRepository(private val chatDao: ChatDao) {
    private val gson = Gson()

    fun observeTasks(scope: String) = chatDao.observeTasks(readableScope(scope))

    suspend fun saveTask(scope: String, id: String, text: String) {
        require(text.isNotBlank() && text.length <= 160)
        chatDao.insertTask(ChatTaskEntity(id, writableScope(scope), text.trim(), System.currentTimeMillis()))
    }

    suspend fun setTaskDone(scope: String, id: String, text: String, done: Boolean) =
        chatDao.setTaskDone(writableScope(scope), id, text, done)

    suspend fun planTask(task: ChatTaskEntity) {
        require(task.priority in 0..2)
        require(task.reminderMinute == null || (task.dueDay != null && task.reminderMinute in 0..1439))
        check(chatDao.planTask(writableScope(task.ownerScope), task.conversationId, task.text,
            task.priority, task.dueDay, task.reminderMinute) == 1)
    }

    suspend fun removeTask(scope: String, id: String, text: String) =
        chatDao.removeTask(writableScope(scope), id, text)


    // ===== Conversations =====
    fun getAllConversations(ownerScope: String): Flow<List<ConversationEntity>> =
        chatDao.getConversationsForScope(readableScope(ownerScope))

    suspend fun getConversation(id: String, ownerScope: String): ConversationEntity? =
        chatDao.getConversationByIdAndScope(id, readableScope(ownerScope))

    suspend fun createConversation(
        id: String,
        title: String = "Neuer Chat",
        personaName: String = "ASSISTANT",
        ownerScope: String
    ): ConversationEntity {
        writableScope(ownerScope)
        val now = System.currentTimeMillis()
        val conv = ConversationEntity(
            id = id,
            title = title,
            createdAt = now,
            updatedAt = now,
            personaName = personaName,
            ownerScope = ownerScope
        )
        check(chatDao.getConversationOwnerScopeById(id) == null) { "Conversation ID already exists" }
        chatDao.insertConversation(conv)
        return conv
    }

    suspend fun renameConversation(id: String, ownerScope: String, newTitle: String) {
        check(chatDao.renameConversation(id, writableScope(ownerScope), newTitle, System.currentTimeMillis()) == 1) {
            "Conversation is not owned by the active session"
        }
    }

    suspend fun touchConversation(id: String, ownerScope: String) {
        check(chatDao.touchConversation(id, writableScope(ownerScope), System.currentTimeMillis()) == 1) {
            "Conversation is not owned by the active session"
        }
    }

    suspend fun updateConversationPersonaName(id: String, ownerScope: String, personaName: String) {
        check(chatDao.updateConversationPersonaName(id, writableScope(ownerScope), personaName) == 1) {
            "Conversation is not owned by the active session"
        }
    }

    suspend fun deleteConversation(id: String, ownerScope: String) {
        check(chatDao.deleteConversation(id, writableScope(ownerScope)) == 1) {
            "Conversation is not owned by the active session"
        }
    }

    // ===== Messages =====
    fun getMessages(conversationId: String, ownerScope: String): Flow<List<ChatMessage>> =
        chatDao.getMessagesForConversationAndScope(conversationId, readableScope(ownerScope)).map { entities ->
            entities.map { e ->
                ChatMessage(
                    id = e.id,
                    text = e.text,
                    isUser = e.isUser,
                    timestamp = e.timestamp,
                    imageUrl = e.imageUrl,
                    sources = parseSources(e.sourcesJson),
                    webFetchedAtIso = e.webFetchedAtIso
                )
            }
        }

    suspend fun saveMessage(
        conversationId: String,
        message: ChatMessage,
        ownerScope: String,
        touchConversation: Boolean = true
    ) {
        writableScope(ownerScope)
        check(chatDao.getConversationByIdAndScope(conversationId, ownerScope) != null) {
            "Message conversation is not owned by the active session"
        }
        val entity = ChatMessageEntity(
                id = message.id,
                conversationId = conversationId,
                text = message.text,
                isUser = message.isUser,
                timestamp = message.timestamp,
                imageUrl = message.imageUrl,
                sourcesJson = stringifySources(message.sources),
                webFetchedAtIso = message.webFetchedAtIso,
                ownerScope = ownerScope
            )
        chatDao.upsertMessageInScope(entity)
        chatDao.deleteMessageFts(message.id)
        chatDao.insertMessageFts(
            ChatMessageFtsEntity(
                messageId = message.id,
                conversationId = conversationId,
                text = message.text,
                isUser = message.isUser,
                timestamp = message.timestamp
            )
        )
        if (touchConversation) {
            check(chatDao.touchConversation(conversationId, ownerScope, System.currentTimeMillis()) == 1)
        }
    }

    suspend fun deleteMessage(messageId: String, ownerScope: String) {
        writableScope(ownerScope)
        check(chatDao.deleteMessage(messageId, ownerScope) == 1) {
            "Message is not owned by the active session"
        }
        chatDao.deleteMessageFts(messageId)
    }

    suspend fun clearMessages(conversationId: String, ownerScope: String) {
        writableScope(ownerScope)
        chatDao.deleteMessagesForConversation(conversationId, ownerScope)
        chatDao.deleteMessagesFtsForConversation(conversationId)
    }

    suspend fun searchMessages(query: String, ownerScope: String, limit: Int = 30): List<MessageFtsResult> {
        val ftsQuery = query.trim().lowercase()
            .replace(Regex("[^a-zA-ZäöüÄÖÜß0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }
            .joinToString(" AND ")
        if (ftsQuery.isBlank()) return emptyList()
        return chatDao.searchMessagesFtsForScope(ftsQuery, readableScope(ownerScope), limit)
    }

    // ===== Persona Memory =====
    suspend fun savePersonaMemory(
        personaName: String,
        memoryText: String,
        sourceMessageId: String? = null,
        keepLatest: Int = 10
    ) {
        val now = System.currentTimeMillis()
        chatDao.insertPersonaMemory(
            PersonaMemoryEntity(
                personaName = personaName,
                memoryText = memoryText,
                sourceMessageId = sourceMessageId,
                createdAt = now,
                updatedAt = now
            )
        )
        chatDao.trimPersonaMemory(personaName, keepLatest)
    }

    suspend fun getRecentPersonaMemory(personaName: String, limit: Int = 4): List<PersonaMemoryEntity> =
        chatDao.getRecentMemoryForPersona(personaName, limit)

    // ===== Persona Feedback =====
    suspend fun savePersonaFeedback(
        personaName: String,
        messageId: String,
        helpful: Boolean,
        note: String? = null
    ) {
        chatDao.upsertPersonaFeedback(
            PersonaFeedbackEntity(
                personaName = personaName,
                messageId = messageId,
                helpful = helpful,
                note = note,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getFeedbackForMessage(messageId: String): Boolean? =
        chatDao.getFeedbackForMessage(messageId)

    suspend fun getPersonaFeedbackStats(personaName: String): PersonaFeedbackStats =
        chatDao.getFeedbackStatsForPersona(personaName)

    suspend fun getPersonaAdaptationScore(personaName: String): Int {
        val stats = getPersonaFeedbackStats(personaName)
        val total = stats.helpfulCount + stats.unhelpfulCount
        if (total <= 0) return 50
        val ratio = (stats.helpfulCount - stats.unhelpfulCount).toFloat() / total.toFloat()
        return (50 + (ratio * 50f)).toInt().coerceIn(0, 100)
    }

    // ===== Prompt-Versionierung =====
    suspend fun savePromptVersion(
        personaName: String,
        promptText: String,
        source: String = "manual_edit",
        isRollbackPoint: Boolean = false
    ) {
        if (promptText.isBlank()) return
        chatDao.insertPromptVersion(
            PersonaPromptVersionEntity(
                personaName = personaName,
                promptText = promptText,
                source = source,
                createdAt = System.currentTimeMillis(),
                isRollbackPoint = isRollbackPoint
            )
        )
    }

    suspend fun getPromptVersions(personaName: String, limit: Int = 20): List<PersonaPromptVersionEntity> =
        chatDao.getPromptVersionsForPersona(personaName, limit)

    suspend fun getPromptVersionById(id: Long): PersonaPromptVersionEntity? =
        chatDao.getPromptVersionById(id)

    suspend fun getLatestPromptVersion(personaName: String): PersonaPromptVersionEntity? =
        chatDao.getLatestPromptVersionForPersona(personaName)

    // ===== User Memory Facts =====
    suspend fun saveUserMemoryFact(
        personaName: String,
        factText: String,
        confidence: Float = 0.65f,
        sourceMessageId: String? = null,
        keepLatest: Int = 60
    ) {
        if (factText.isBlank()) return
        val now = System.currentTimeMillis()
        chatDao.insertUserMemoryFact(
            UserMemoryFactEntity(
                personaName = personaName,
                factText = factText.trim(),
                confidence = confidence.coerceIn(0f, 1f),
                sourceMessageId = sourceMessageId,
                createdAt = now,
                updatedAt = now
            )
        )
        chatDao.trimUserMemoryFacts(personaName, keepLatest)
    }

    suspend fun getUserMemoryFacts(personaName: String, limit: Int = 8): List<UserMemoryFactEntity> =
        chatDao.getUserMemoryFactsForPersona(personaName, limit)

    // ===== RAG: Knowledge Chunks =====
    suspend fun saveKnowledgeChunk(
        ownerScope: String,
        sourceTitle: String,
        content: String,
        keywords: String,
        sourceType: String = "text"
    ) {
        if (content.isBlank()) return
        writableScope(ownerScope)
        chatDao.insertKnowledgeChunk(
            KnowledgeChunkEntity(
                sourceTitle = sourceTitle.ifBlank { "Unbekannt" },
                content = content.trim(),
                keywords = keywords.trim(),
                sourceType = sourceType,
                createdAt = System.currentTimeMillis(),
                ownerScope = ownerScope
            )
        )
    }

    suspend fun searchKnowledge(
        ownerScope: String,
        queryToken: String,
        limit: Int = 5
    ): List<KnowledgeChunkEntity> {
        val token = queryToken.trim().lowercase()
        if (token.isBlank()) return emptyList()
        return chatDao.searchKnowledgeChunks(readableScope(ownerScope), "%$token%", limit)
    }

    // ===== Knowledge Graph =====
    suspend fun saveKnowledgeEdge(
        ownerScope: String,
        fromConcept: String,
        relation: String,
        toConcept: String,
        weight: Float = 1f
    ) {
        if (fromConcept.isBlank() || relation.isBlank() || toConcept.isBlank()) return
        writableScope(ownerScope)
        chatDao.insertKnowledgeEdge(
            KnowledgeEdgeEntity(
                fromConcept = fromConcept.trim(),
                relation = relation.trim(),
                toConcept = toConcept.trim(),
                weight = weight,
                updatedAt = System.currentTimeMillis(),
                ownerScope = ownerScope
            )
        )
    }

    suspend fun getKnowledgeEdges(ownerScope: String, limit: Int = 12): List<KnowledgeEdgeEntity> =
        chatDao.getKnowledgeEdges(readableScope(ownerScope), limit)

    // ===== Persona Training =====
    suspend fun savePersonaTrainingExample(
        personaName: String,
        userInput: String,
        idealResponse: String,
        source: String = "manual",
        keepLatest: Int = 100
    ) {
        if (userInput.isBlank() || idealResponse.isBlank()) return
        val now = System.currentTimeMillis()
        chatDao.insertPersonaTrainingExample(
            PersonaTrainingExampleEntity(
                personaName = personaName,
                userInput = userInput.trim(),
                idealResponse = idealResponse.trim(),
                source = source,
                createdAt = now,
                updatedAt = now
            )
        )
        chatDao.trimTrainingExamples(personaName, keepLatest)
    }

    suspend fun getPersonaTrainingExamples(personaName: String, limit: Int = 6): List<PersonaTrainingExampleEntity> =
        chatDao.getTrainingExamplesForPersona(personaName, limit)

    private fun stringifySources(sources: List<ChatSource>): String? {
        if (sources.isEmpty()) return null
        return runCatching { gson.toJson(sources) }.getOrNull()
    }

    private fun parseSources(raw: String?): List<ChatSource> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<ChatSource>>() {}.type
            gson.fromJson<List<ChatSource>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun getAccountBackupSnapshot(
        conversationId: String,
        ownerScope: String
    ): ScopedConversationSnapshot {
        require(ChatOwnerScope.isAccount(ownerScope)) { "Backups require an account owner scope" }
        val conversation = chatDao.getConversationByIdAndScope(conversationId, ownerScope)
            ?: error("Conversation is not owned by the active account")
        val messages = chatDao.getMessagesSnapshot(conversationId, ownerScope)
        check(messages.all { it.ownerScope == ownerScope && it.conversationId == conversationId }) {
            "Backup snapshot contains mismatched message ownership"
        }
        return ScopedConversationSnapshot(conversation, messages)
    }

    suspend fun restoreAccountBackup(snapshot: ScopedConversationSnapshot, ownerScope: String) {
        require(ChatOwnerScope.isAccount(ownerScope)) { "Restore requires an account owner scope" }
        require(snapshot.conversation.ownerScope == ownerScope) { "Restore conversation owner mismatch" }
        require(snapshot.messages.all { it.ownerScope == ownerScope }) { "Restore message owner mismatch" }
        chatDao.restoreScopedConversation(snapshot.conversation, snapshot.messages)
    }

    suspend fun getAllConversationsForWorkspaceMigration(): List<ConversationEntity> =
        chatDao.getAllConversationsSnapshot()

    suspend fun legacyConversationCount(): Int =
        chatDao.countConversationsForScope(ChatOwnerScope.LEGACY_UNCLASSIFIED)

    suspend fun legacyMessageCount(): Int =
        chatDao.countMessagesForScope(ChatOwnerScope.LEGACY_UNCLASSIFIED)

    suspend fun legacyKnowledgeChunkCount(): Int =
        chatDao.countKnowledgeChunksForScope(ChatOwnerScope.LEGACY_UNCLASSIFIED)

    suspend fun legacyKnowledgeEdgeCount(): Int =
        chatDao.countKnowledgeEdgesForScope(ChatOwnerScope.LEGACY_UNCLASSIFIED)

    private fun readableScope(ownerScope: String): String {
        require(ChatOwnerScope.isWritable(ownerScope)) { "Legacy and inactive scopes are not readable chat sessions" }
        return ownerScope
    }

    private fun writableScope(ownerScope: String): String {
        require(ChatOwnerScope.isWritable(ownerScope)) { "New chat data requires an account or guest owner scope" }
        return ownerScope
    }
}

data class ScopedConversationSnapshot(
    val conversation: ConversationEntity,
    val messages: List<ChatMessageEntity>
)
