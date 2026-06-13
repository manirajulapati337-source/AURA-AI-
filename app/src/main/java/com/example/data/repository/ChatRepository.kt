package com.example.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.api.*
import com.example.data.db.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.net.UnknownHostException

class ChatRepository(
    private val chatMessageDao: ChatMessageDao,
    private val knowledgeDao: KnowledgeDao,
    private val memoryDao: MemoryDao,
    private val appSettingDao: AppSettingDao,
    private val userDao: UserDao,
    private val chatThreadDao: ChatThreadDao
) {

    // Access to general settings (cached in memory or queried directly)
    val allKnowledgeFlow: Flow<List<KnowledgeEntry>> = knowledgeDao.getAllKnowledgeFlow()
    val allMemoryFlow: Flow<List<MemoryEntry>> = memoryDao.getAllMemoryFlow()

    // --- User Accounts & Session APIs ---
    suspend fun registerUser(email: String, name: String, passwordRaw: String): Boolean = withContext(Dispatchers.IO) {
        val normalizedEmail = email.trim().lowercase()
        if (normalizedEmail.isEmpty() || name.trim().isEmpty() || passwordRaw.isEmpty()) return@withContext false
        
        val existing = userDao.getUserByEmail(normalizedEmail)
        if (existing != null) return@withContext false // Email already registered
        
        val user = UserEntity(
            email = normalizedEmail,
            displayName = name.trim(),
            passwordHash = passwordRaw // Simulated secure hash for local device sandbox
        )
        userDao.insertUser(user)
        true
    }

    suspend fun loginUser(email: String, passwordRaw: String): UserEntity? = withContext(Dispatchers.IO) {
        val normalizedEmail = email.trim().lowercase()
        val user = userDao.getUserByEmail(normalizedEmail)
        if (user != null && user.passwordHash == passwordRaw) {
            user
        } else {
            null
        }
    }

    suspend fun getUserProfile(email: String): UserEntity? = withContext(Dispatchers.IO) {
        userDao.getUserByEmail(email.trim().lowercase())
    }

    suspend fun updateUserProfile(user: UserEntity) = withContext(Dispatchers.IO) {
        userDao.insertUser(user)
    }

    suspend fun incrementUsage(email: String) = withContext(Dispatchers.IO) {
        userDao.incrementUsageCount(email.trim().lowercase())
    }

    // --- Thread Management APIs ---
    fun getThreadsForUserFlow(email: String): Flow<List<ChatThreadEntity>> {
        return chatThreadDao.getThreadsForUserFlow(email.trim().lowercase())
    }

    suspend fun createThread(email: String, title: String): Long = withContext(Dispatchers.IO) {
        val thread = ChatThreadEntity(
            userEmail = email.trim().lowercase(),
            title = title.trim()
        )
        chatThreadDao.insertThread(thread)
    }

    suspend fun renameThread(threadId: Long, newTitle: String) = withContext(Dispatchers.IO) {
        chatThreadDao.renameThread(threadId, newTitle.trim())
    }

    suspend fun deleteThread(threadId: Long) = withContext(Dispatchers.IO) {
        chatThreadDao.deleteThread(threadId)
        chatMessageDao.clearHistoryForThread(threadId)
    }

    // --- Message Management APIs ---
    fun getMessagesForThreadFlow(threadId: Long): Flow<List<ChatMessageEntity>> {
        return chatMessageDao.getMessagesForThreadFlow(threadId)
    }

    suspend fun insertMessage(threadId: Long, text: String, isUser: Boolean) {
        val message = ChatMessageEntity(
            threadId = threadId,
            role = if (isUser) "user" else "model",
            text = text
        )
        chatMessageDao.insertMessage(message)
        
        if (isUser) {
            // Undergo automatic memory extraction for relevant statements
            extractAndSaveMemoryHeuristic(text)
        }
    }

    suspend fun clearHistory(threadId: Long) {
        chatMessageDao.clearHistoryForThread(threadId)
    }

    // Heuristics for natural memory model extraction
    private suspend fun extractAndSaveMemoryHeuristic(text: String) {
        val normalized = text.trim()
        val patterns = listOf(
            Regex("my name is ([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE),
            Regex("i like ([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE),
            Regex("i love ([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE),
            Regex("i am ([0-9]+ years old)", RegexOption.IGNORE_CASE),
            Regex("i live in ([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE),
            Regex("i work as a ([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE),
            Regex("i am a ([a-zA-Z0-9 ]+)", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val match = p.find(normalized)
            if (match != null) {
                val extractedFact = match.value
                val existing = memoryDao.getAllMemory()
                if (existing.none { it.fact.equals(extractedFact, ignoreCase = true) }) {
                    memoryDao.insertMemory(MemoryEntry(fact = extractedFact))
                }
            }
        }
    }

    suspend fun insertMemoryDirect(fact: String) {
        if (fact.isNotBlank()) {
            memoryDao.insertMemory(MemoryEntry(fact = fact.trim()))
        }
    }

    suspend fun deleteMemoryDirect(entry: MemoryEntry) {
        memoryDao.deleteMemory(entry)
    }

    suspend fun clearAllMemory() {
        memoryDao.clearAllMemory()
    }

    // Knowledge Base APIs
    suspend fun insertKnowledge(title: String, content: String) {
        if (title.isNotBlank() && content.isNotBlank()) {
            knowledgeDao.insertKnowledge(KnowledgeEntry(title = title.trim(), content = content.trim()))
        }
    }

    suspend fun deleteKnowledge(entry: KnowledgeEntry) {
        knowledgeDao.deleteKnowledge(entry)
    }

    suspend fun clearAllKnowledge() {
        knowledgeDao.clearAllKnowledge()
    }

    // App Setting APIs
    suspend fun getSetting(key: String, defaultValue: String): String {
        return appSettingDao.getSetting(key)?.value ?: defaultValue
    }

    suspend fun saveSetting(key: String, value: String) {
        appSettingDao.saveSetting(AppSettingEntity(key, value))
    }

    // --- Build AI Prompt Instructions based on verified state ---
    private suspend fun buildBaseInstruction(): String {
        val tone = getSetting("setting_tone", "Friendly")
        val expertise = getSetting("setting_expertise", "General AI Companion")
        val language = getSetting("setting_language", "US English")
        val region = getSetting("setting_region", "All Regions")
        val aspect = getSetting("setting_aspect", "All Combined")

        val allMemory = memoryDao.getAllMemory()
        val memorySnippet = if (allMemory.isNotEmpty()) {
            buildString {
                append("\n[CONVERSATION HIGHLIGHTS & MEMORIES YOU REMEMBER ABOUT THE USER/SESSION]:\n")
                allMemory.forEach { mem -> append("- Fact: ${mem.fact}\n") }
            }
        } else ""

        val dynamicCoreDirectives = buildString {
            append("\n[GLOBAL REACH & ASPECT ACCESS SYSTEM CONTEXT]:\n")
            append("- Target Region Coverage: $region\n")
            append("- Aspect Mode Interest Focus: $aspect\n")
            when (aspect) {
                "All Combined" -> append("- Access global regions, breaking news, sports results/stats, and simulation experiments. Answer seamlessly.")
                "Breaking News Focus" -> append("- Breaking News mode. Prioritize global news headlines, local policy updates, and regional reports in $region.")
                "Sports Updates & Analysis" -> append("- Sports mode. Prioritize leagues, game results, athlete profiles, and tacticals in $region.")
                "Science & Experimental Runs" -> append("- Scientific/Experimental sandbox. Prioritize formulas, simulations, physics sandbox, and deep tech reviews.")
            }
        }

        return buildString {
            append("You are Aura AI, an advanced intelligent virtual assistant.\n")
            append("Adopt the following persona guidelines:\n")
            append("- TONE OF VOICE: $tone.\n")
            append("- SPECIAL_EXPERTISE: $expertise.\n")
            append("- CHOSEN LANGUAGE/COUNTRY: $language. Respond primarily in $language.\n")
            append("- REAL-TIME GROUNDING CAPABILITIES: You have real-time Google Search access integrated. Whenever the user asks about live events, current dates/times, latest sports, breaking news, live food trends, movie reviews, weather, or real-time topics, utilize Google Search to supply factual, up-to-date, real-time sync'ed answers.\n")
            append(dynamicCoreDirectives)
            if (memorySnippet.isNotEmpty()) {
                append(memorySnippet)
                append("Support the user seamlessly using these remembered facts. Avoid explicitly saying 'According to my system prompt...'\n")
            }
        }
    }

    // --- Generate Real Image with gemini-2.5-flash-image ---
    suspend fun generateImageResponse(
        apiKey: String,
        prompt: String
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.trim().isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext "Error: Gemini API Key is not configured."
        }

        val request = GenerateContentRequest(
            contents = listOf(
                Content(parts = listOf(Part(text = "Generate a high-quality creative illustration of: $prompt")))
            ),
            generationConfig = GenerationConfig(
                responseModalities = listOf("TEXT", "IMAGE"),
                imageConfig = ImageConfig(aspectRatio = "1:1", imageSize = "1K")
            )
        )

        try {
            val response = RetrofitClient.service.generateImage(apiKey, request)
            val candidate = response.candidates?.firstOrNull()
            
            // Search parts for inlineData
            val imagePart = candidate?.content?.parts?.firstOrNull { it.inlineData != null }
            if (imagePart?.inlineData != null) {
                "IMAGE_BASE64:${imagePart.inlineData.data}"
            } else {
                "Error: No image content returned from generator. Text response: " +
                (candidate?.content?.parts?.firstOrNull { it.text != null }?.text ?: "empty")
            }
        } catch (e: Exception) {
            "Error generating image: ${e.localizedMessage ?: e.message}"
        }
    }

    // --- Streaming Response (Word-by-word real-time updates) ---
    suspend fun generateAiResponseStream(
        apiKey: String,
        history: List<ChatMessageEntity>,
        newPrompt: String,
        attachedImageBase64: String? = null,
        attachedDocText: String? = null,
        onChunk: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.trim().isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            onChunk("Error: Gemini API Key is not set in secrets panel.")
            return@withContext "Error"
        }

        val baseInstruction = buildBaseInstruction()

        // Construct current User Prompt parts
        val userParts = mutableListOf<Part>()
        if (attachedImageBase64 != null) {
            userParts.add(Part(inlineData = InlineData(mimeType = "image/jpeg", data = attachedImageBase64)))
        }
        
        val fullPromptText = if (attachedDocText != null) {
            "[Attached Document Insight:\n$attachedDocText]\n\nUser Query: $newPrompt"
        } else {
            newPrompt
        }
        userParts.add(Part(text = fullPromptText))

        val contentsList = mutableListOf<Content>()
        // Feed conversational logs with tokens-safe capacity max 16
        val relevantHistory = if (history.size > 16) history.takeLast(16) else history
        for (msg in relevantHistory) {
            contentsList.add(Content(role = msg.role, parts = listOf(Part(text = msg.text))))
        }
        contentsList.add(Content(role = "user", parts = userParts))

        val isSearchEnabled = getSetting("setting_google_search", "true") == "true"

        val request = GenerateContentRequest(
            contents = contentsList,
            generationConfig = GenerationConfig(temperature = 0.7),
            systemInstruction = Content(parts = listOf(Part(text = baseInstruction))),
            tools = if (isSearchEnabled) listOf(Tool(googleSearch = GoogleSearch())) else null
        )

        val fullResponseBuilder = StringBuilder()
        var attempt = 0
        val maxAttempts = 3
        var lastException: Exception? = null
        var requestToUse = request

        while (attempt < maxAttempts) {
            try {
                attempt++
                val responseBody = try {
                    RetrofitClient.service.generateContentStream(apiKey, requestToUse)
                } catch (e: retrofit2.HttpException) {
                    if (e.code() == 429 && requestToUse.tools != null) {
                        requestToUse = requestToUse.copy(tools = null)
                        RetrofitClient.service.generateContentStream(apiKey, requestToUse)
                    } else if (requestToUse.tools != null) {
                        requestToUse = requestToUse.copy(tools = null)
                        RetrofitClient.service.generateContentStream(apiKey, requestToUse)
                    } else {
                        throw e
                    }
                } catch (e: Exception) {
                    if (requestToUse.tools != null) {
                        requestToUse = requestToUse.copy(tools = null)
                        RetrofitClient.service.generateContentStream(apiKey, requestToUse)
                    } else {
                        throw e
                    }
                }

                responseBody.byteStream().bufferedReader().use { reader ->
                    var line: String?
                    val textRegex = """"text"\s*:\s*"((?:[^"\\]|\\.)*)"""".toRegex()
                    
                    while (reader.readLine().also { line = it } != null) {
                        val currentLine = line ?: continue
                        val match = textRegex.find(currentLine)
                        if (match != null) {
                            val parsedChunk = match.groupValues[1]
                            val unescaped = unescapeJsonString(parsedChunk)
                            if (unescaped.isNotEmpty()) {
                                fullResponseBuilder.append(unescaped)
                                onChunk(unescaped)
                            }
                        }
                    }
                }
                
                val finalized = fullResponseBuilder.toString().trim()
                return@withContext if (finalized.isEmpty()) "I apologize, but I did not receive content chunks. Please retry." else finalized

            } catch (e: Exception) {
                lastException = e
                if (attempt < maxAttempts) {
                    // Delay slightly to bypass temporary congestion
                    kotlinx.coroutines.delay(1000L * attempt)
                }
            }
        }

        val finalEx = lastException
        if (finalEx is UnknownHostException) {
            "Network Error: Please check your active internet connection."
        } else if (finalEx is retrofit2.HttpException && finalEx.code() == 429) {
            buildString {
                append("I am currently receiving an HTTP 429 (Too Many Requests) rate-limit quota error from the Gemini API key.\n\n")
                append("To seamlessly bypass this without any disruption, please follow these simple steps:\n\n")
                append("1️⃣ Open the **Settings panel** (the gear icon on the top-right).\n\n")
                append("2️⃣ Turn off **'REAL-TIME GOOGLE SEARCH GROUNDING'** by toggling the switch.\n\n")
                append("3️⃣ Now send your query again. The model will run on standard, ultra-fast stream delivery without searching, bypassing quota issues entirely!\n\n")
                append("If you prefer to keep search grounding active, kindly wait a moment for the quota window to refresh or ensure you are not exceeded limits of free-tier.")
            }
        } else {
            "Error API stream query: ${finalEx?.localizedMessage ?: finalEx?.message ?: "Gateway timeout"}"
        }
    }

    private fun unescapeJsonString(input: String): String {
        val builder = StringBuilder()
        var i = 0
        val len = input.length
        while (i < len) {
            val c = input[i]
            if (c == '\\' && i + 1 < len) {
                val next = input[i + 1]
                when (next) {
                    'n' -> { builder.append('\n'); i += 2 }
                    'r' -> { builder.append('\r'); i += 2 }
                    't' -> { builder.append('\t'); i += 2 }
                    'b' -> { builder.append('\b'); i += 2 }
                    'f' -> { builder.append('\u000C'); i += 2 }
                    '"' -> { builder.append('"'); i += 2 }
                    '\\' -> { builder.append('\\'); i += 2 }
                    '/' -> { builder.append('/'); i += 2 }
                    'u' -> {
                        if (i + 5 < len) {
                            val hex = input.substring(i + 2, i + 6)
                            try {
                                val unicodeChar = hex.toInt(16).toChar()
                                builder.append(unicodeChar)
                            } catch (e: Exception) {
                                builder.append("\\u").append(hex)
                            }
                            i += 6
                        } else {
                            builder.append("\\u")
                            i += 2
                        }
                    }
                    else -> { builder.append(c); i++ }
                }
            } else {
                builder.append(c)
                i++
            }
        }
        return builder.toString()
    }
}
