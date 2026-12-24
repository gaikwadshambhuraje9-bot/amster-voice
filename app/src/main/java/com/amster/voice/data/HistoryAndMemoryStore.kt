package com.amster.voice.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class HistoryAndMemoryStore(context: Context) {

    private val appContext = context.applicationContext
    private val historyFile = File(appContext.filesDir, "amster_conversations.json")
    private val memoryFile = File(appContext.filesDir, "amster_memories.json")
    private val mutex = Mutex()

    private val _conversations = MutableStateFlow(loadConversationsSync())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _memories = MutableStateFlow(loadMemoriesSync())
    val memories: StateFlow<List<MemoryItem>> = _memories.asStateFlow()

    suspend fun upsertConversation(conversation: Conversation) = mutex.withLock {
        val list = _conversations.value.toMutableList()
        val idx = list.indexOfFirst { it.id == conversation.id }
        val normalized = conversation.copy(
            title = deriveTitle(conversation),
            updatedAt = System.currentTimeMillis()
        )
        if (idx >= 0) list[idx] = normalized else list.add(0, normalized)
        list.sortByDescending { it.updatedAt }
        val trimmed = list.take(100)
        _conversations.value = trimmed
        saveConversations(trimmed)
    }

    suspend fun deleteConversation(id: String) = mutex.withLock {
        val next = _conversations.value.filterNot { it.id == id }
        _conversations.value = next
        saveConversations(next)
    }

    suspend fun clearAllConversations() = mutex.withLock {
        _conversations.value = emptyList()
        saveConversations(emptyList())
    }

    suspend fun addMemory(fact: String, category: String = "General"): MemoryItem = mutex.withLock {
        val cleanFact = fact.trim()
        val existing = _memories.value.firstOrNull {
            it.fact.equals(cleanFact, ignoreCase = true)
        }
        if (existing != null) return@withLock existing

        val item = MemoryItem(
            fact = cleanFact,
            category = category.trim().ifEmpty { "General" }
        )
        val next = listOf(item) + _memories.value
        _memories.value = next
        saveMemories(next)
        item
    }

    suspend fun removeMemoryById(id: String) = mutex.withLock {
        val next = _memories.value.filterNot { it.id == id }
        _memories.value = next
        saveMemories(next)
    }

    suspend fun removeMemoryMatching(query: String): Int = mutex.withLock {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return@withLock 0
        val before = _memories.value
        val after = before.filterNot { it.fact.lowercase().contains(q) }
        val removed = before.size - after.size
        if (removed > 0) {
            _memories.value = after
            saveMemories(after)
        }
        removed
    }

    suspend fun clearAllMemories() = mutex.withLock {
        _memories.value = emptyList()
        saveMemories(emptyList())
    }

    private fun deriveTitle(conversation: Conversation): String {
        if (conversation.title != "New conversation" && conversation.title.isNotBlank()) {
            return conversation.title
        }
        val firstUser = conversation.messages.firstOrNull {
            it.role == MessageRole.USER && it.text.isNotBlank()
        }?.text ?: return "New conversation"
        return firstUser.trim().take(42).let {
            if (firstUser.trim().length > 42) "$it…" else it
        }
    }

    private suspend fun saveConversations(items: List<Conversation>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        items.forEach { conv ->
            val obj = JSONObject()
                .put("id", conv.id)
                .put("title", conv.title)
                .put("createdAt", conv.createdAt)
                .put("updatedAt", conv.updatedAt)
            val msgs = JSONArray()
            conv.messages.forEach { msg ->
                val srcArr = JSONArray()
                msg.sources.forEach { s ->
                    srcArr.put(JSONObject().put("title", s.title).put("uri", s.uri))
                }
                val qArr = JSONArray()
                msg.searchQueries.forEach { qArr.put(it) }
                msgs.put(
                    JSONObject()
                        .put("id", msg.id)
                        .put("role", msg.role.name)
                        .put("text", msg.text)
                        .put("timestamp", msg.timestamp)
                        .put("hasImage", msg.hasImage)
                        .put("sources", srcArr)
                        .put("searchQueries", qArr)
                )
            }
            obj.put("messages", msgs)
            arr.put(obj)
        }
        atomicWrite(historyFile, arr.toString())
    }

    private suspend fun saveMemories(items: List<MemoryItem>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        items.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("fact", m.fact)
                    .put("category", m.category)
                    .put("createdAt", m.createdAt)
            )
        }
        atomicWrite(memoryFile, arr.toString())
    }

    private fun loadConversationsSync(): List<Conversation> {
        if (!historyFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(historyFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val msgsJson = obj.optJSONArray("messages") ?: JSONArray()
                    val msgs = buildList {
                        for (j in 0 until msgsJson.length()) {
                            val m = msgsJson.getJSONObject(j)
                            val role = runCatching {
                                MessageRole.valueOf(m.optString("role", MessageRole.ASSISTANT.name))
                            }.getOrDefault(MessageRole.ASSISTANT)
                            val srcJson = m.optJSONArray("sources") ?: JSONArray()
                            val srcs = buildList {
                                for (k in 0 until srcJson.length()) {
                                    val s = srcJson.getJSONObject(k)
                                    val uri = s.optString("uri")
                                    if (uri.isNotBlank()) {
                                        add(WebSource(title = s.optString("title", uri), uri = uri))
                                    }
                                }
                            }
                            val qJson = m.optJSONArray("searchQueries") ?: JSONArray()
                            val queries = buildList {
                                for (k in 0 until qJson.length()) {
                                    val q = qJson.optString(k)
                                    if (q.isNotBlank()) add(q)
                                }
                            }
                            add(
                                ChatMessage(
                                    id = m.optString("id"),
                                    role = role,
                                    text = m.optString("text"),
                                    timestamp = m.optLong("timestamp", System.currentTimeMillis()),
                                    hasImage = m.optBoolean("hasImage", false),
                                    sources = srcs,
                                    searchQueries = queries
                                )
                            )
                        }
                    }
                    add(
                        Conversation(
                            id = obj.optString("id"),
                            title = obj.optString("title", "Conversation"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                            messages = msgs
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun loadMemoriesSync(): List<MemoryItem> {
        if (!memoryFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(memoryFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    add(
                        MemoryItem(
                            id = m.optString("id"),
                            fact = m.optString("fact"),
                            category = m.optString("category", "General"),
                            createdAt = m.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }.sortedByDescending { it.createdAt }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun atomicWrite(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }
}
