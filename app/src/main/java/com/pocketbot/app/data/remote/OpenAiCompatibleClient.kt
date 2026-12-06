package com.pocketbot.app.data.remote

import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class BotCompletionResult(
    val replyText: String,
    val extractedMemories: List<String> = emptyList(),
    val pendingHttpUrl: String? = null,
    val errorMessage: String? = null
)

class OpenAiCompatibleClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun complete(
        bot: BotEntity,
        apiKey: String,
        memories: List<MemoryFactEntity>,
        history: List<MessageEntity>
    ): BotCompletionResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext BotCompletionResult(
                replyText = "",
                errorMessage = "Missing API key for ${bot.providerId}. Open Settings (key icon) to add your API key."
            )
        }

        val endpoint = bot.baseUrl.trimEnd('/') + "/chat/completions"

        val systemBuilder = StringBuilder()
        systemBuilder.appendLine(bot.systemPrompt)
        systemBuilder.appendLine()
        systemBuilder.appendLine("Capabilities:")
        systemBuilder.appendLine("- To save a durable fact about the user or project for future chats, include `[SAVE_MEMORY: concise fact]` on its own line.")
        systemBuilder.appendLine("- If you need to fetch a public web page or API URL, include `[REQUEST_HTTP_GET: https://example.com]` on its own line; the user will see an Approval Card before any network request is made.")
        if (memories.isNotEmpty()) {
            systemBuilder.appendLine()
            systemBuilder.appendLine("Saved Memory:")
            memories.take(25).forEach { mem ->
                systemBuilder.appendLine("- ${mem.fact}")
            }
        }

        val messagesArray = JSONArray()
        messagesArray.put(
            JSONObject()
                .put("role", "system")
                .put("content", systemBuilder.toString().trim())
        )

        history.takeLast(24).forEach { msg ->
            val mappedRole = when (msg.role) {
                "user" -> "user"
                "assistant" -> "assistant"
                "tool" -> "user"
                else -> null
            }
            if (mappedRole != null && msg.content.isNotBlank()) {
                val text = if (msg.role == "tool") "[Tool Output]\n${msg.content}" else msg.content
                messagesArray.put(
                    JSONObject()
                        .put("role", mappedRole)
                        .put("content", text)
                )
            }
        }

        val payload = JSONObject()
            .put("model", bot.model)
            .put("temperature", bot.temperature.toDouble())
            .put("messages", messagesArray)

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty().ifBlank { rawBody.take(300) }
                    return@withContext BotCompletionResult(
                        replyText = "",
                        errorMessage = "API error (${response.code}): $detail"
                    )
                }

                val json = JSONObject(rawBody)
                val choices = json.optJSONArray("choices")
                val content = choices
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()

                if (content.isBlank()) {
                    return@withContext BotCompletionResult(
                        replyText = "",
                        errorMessage = "Empty response from ${bot.model}"
                    )
                }

                val memoryRegex = Regex("""\[SAVE_MEMORY:\s*(.+?)\]""")
                val memoriesFound = memoryRegex.findAll(content).map { it.groupValues[1].trim() }.toList()

                val httpRegex = Regex("""\[REQUEST_HTTP_GET:\s*(https?://[^\s\]]+)\]""")
                val pendingUrl = httpRegex.find(content)?.groupValues?.get(1)?.trim()

                val cleanedReply = content
                    .replace(memoryRegex, "")
                    .replace(httpRegex, "")
                    .trim()
                    .ifBlank {
                        if (pendingUrl != null) "Requesting permission to fetch $pendingUrl." else content
                    }

                BotCompletionResult(
                    replyText = cleanedReply,
                    extractedMemories = memoriesFound,
                    pendingHttpUrl = pendingUrl
                )
            }
        } catch (e: Exception) {
            BotCompletionResult(
                replyText = "",
                errorMessage = "Network error: ${e.message ?: "Unknown error"}"
            )
        }
    }

    suspend fun fetchUrlPreview(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "PocketBot-Android/0.1")
            .get()
            .build()
        return@withContext try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val cleaned = body
                    .replace(Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                "HTTP ${response.code} from $url:\n${cleaned.take(2500)}"
            }
        } catch (e: Exception) {
            "Failed to fetch $url: ${e.message}"
        }
    }
}
