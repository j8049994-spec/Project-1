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
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ParsedPageSpec(
    val title: String,
    val content: String,
    val isHtml: Boolean
)

data class BotCompletionResult(
    val replyText: String,
    val extractedMemories: List<String> = emptyList(),
    val pendingHttpUrl: String? = null,
    val openBrowserUrl: String? = null,
    val savedPages: List<ParsedPageSpec> = emptyList(),
    val errorMessage: String? = null
)

class OpenAiCompatibleClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun streamComplete(
        bot: BotEntity,
        apiKey: String,
        memories: List<MemoryFactEntity>,
        history: List<MessageEntity>,
        extraSystemContext: String? = null,
        onDelta: (String) -> Unit
    ): BotCompletionResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext BotCompletionResult(
                replyText = "",
                errorMessage = "Missing API key for ${bot.providerId}. Tap the Key icon on Home to add your API key."
            )
        }

        val payload = buildPayload(bot, memories, history, extraSystemContext, stream = true)
        val endpoint = bot.baseUrl.trimEnd('/') + "/chat/completions"
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val rawBody = response.body?.string().orEmpty()
                    val detail = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty().ifBlank { rawBody.take(300) }
                    return@withContext BotCompletionResult(
                        replyText = "",
                        errorMessage = "API error (${response.code}): $detail"
                    )
                }

                val body = response.body ?: return@withContext BotCompletionResult(
                    replyText = "",
                    errorMessage = "Empty response stream from ${bot.model}"
                )

                val fullBuilder = StringBuilder()
                val reader = BufferedReader(InputStreamReader(body.byteStream()))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isEmpty()) continue

                    val chunk = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    val choices = chunk.optJSONArray("choices") ?: continue
                    val first = choices.optJSONObject(0) ?: continue
                    val delta = first.optJSONObject("delta")
                    val piece = delta?.optString("content")
                        ?: first.optJSONObject("message")?.optString("content")
                        ?: ""
                    if (piece.isNotEmpty()) {
                        fullBuilder.append(piece)
                        onDelta(fullBuilder.toString())
                    }
                }

                val rawContent = fullBuilder.toString().trim()
                if (rawContent.isBlank()) {
                    return@withContext complete(bot, apiKey, memories, history, extraSystemContext)
                }
                parseAssistantOutput(rawContent)
            }
        } catch (e: Exception) {
            // Fallback to non-streaming if provider rejects SSE
            complete(bot, apiKey, memories, history, extraSystemContext)
        }
    }

    suspend fun complete(
        bot: BotEntity,
        apiKey: String,
        memories: List<MemoryFactEntity>,
        history: List<MessageEntity>,
        extraSystemContext: String? = null
    ): BotCompletionResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext BotCompletionResult(
                replyText = "",
                errorMessage = "Missing API key for ${bot.providerId}. Tap the Key icon on Home to add your API key."
            )
        }

        val payload = buildPayload(bot, memories, history, extraSystemContext, stream = false)
        val endpoint = bot.baseUrl.trimEnd('/') + "/chat/completions"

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

                parseAssistantOutput(content)
            }
        } catch (e: Exception) {
            BotCompletionResult(
                replyText = "",
                errorMessage = "Network error: ${e.message ?: "Unknown error"}"
            )
        }
    }

    private fun buildPayload(
        bot: BotEntity,
        memories: List<MemoryFactEntity>,
        history: List<MessageEntity>,
        extraSystemContext: String?,
        stream: Boolean
    ): JSONObject {
        val systemBuilder = StringBuilder()
        systemBuilder.appendLine(bot.systemPrompt)
        systemBuilder.appendLine()
        systemBuilder.appendLine("Local Tools & Capabilities:")
        systemBuilder.appendLine("- Save durable memory: `[SAVE_MEMORY: concise fact]`")
        systemBuilder.appendLine("- Fetch a public URL (triggers user Approval Card): `[REQUEST_HTTP_GET: https://example.com]`")
        systemBuilder.appendLine("- Open a URL in the in-app Bot Browser: `[OPEN_URL: https://example.com]`")
        systemBuilder.appendLine("- Create a full-screen Page/Report/Dashboard: `[SAVE_PAGE: Page Title]` followed by a ```html ... ``` or ```markdown ... ``` block.")
        if (!extraSystemContext.isNullOrBlank()) {
            systemBuilder.appendLine()
            systemBuilder.appendLine(extraSystemContext)
        }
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

        return JSONObject()
            .put("model", bot.model)
            .put("temperature", bot.temperature.toDouble())
            .put("stream", stream)
            .put("messages", messagesArray)
    }

    private fun parseAssistantOutput(content: String): BotCompletionResult {
        val memoryRegex = Regex("""\[SAVE_MEMORY:\s*(.+?)\]""")
        val memoriesFound = memoryRegex.findAll(content).map { it.groupValues[1].trim() }.toList()

        val httpRegex = Regex("""\[REQUEST_HTTP_GET:\s*(https?://[^\s\]]+)\]""")
        val pendingUrl = httpRegex.find(content)?.groupValues?.get(1)?.trim()

        val openUrlRegex = Regex("""\[OPEN_URL:\s*(https?://[^\s\]]+)\]""")
        val openBrowserUrl = openUrlRegex.find(content)?.groupValues?.get(1)?.trim()

        val pageBlockRegex = Regex("""\[SAVE_PAGE:\s*([^\]]+)\]\s*```(html|markdown|md)?\s*([\s\S]*?)```""", RegexOption.IGNORE_CASE)
        val savedPages = pageBlockRegex.findAll(content).map { match ->
            val title = match.groupValues[1].trim()
            val lang = match.groupValues[2].lowercase()
            val body = match.groupValues[3].trim()
            ParsedPageSpec(
                title = title,
                content = body,
                isHtml = lang == "html" || body.startsWith("<")
            )
        }.toList()

        val cleanedReply = content
            .replace(memoryRegex, "")
            .replace(httpRegex, "")
            .replace(openUrlRegex, "")
            .replace(pageBlockRegex, "\n[Created Page: $1]\n")
            .trim()
            .ifBlank {
                when {
                    pendingUrl != null -> "Requesting permission to fetch $pendingUrl."
                    openBrowserUrl != null -> "Ready to open $openBrowserUrl in Bot Browser."
                    savedPages.isNotEmpty() -> "Created page: ${savedPages.first().title}"
                    else -> content
                }
            }

        return BotCompletionResult(
            replyText = cleanedReply,
            extractedMemories = memoriesFound,
            pendingHttpUrl = pendingUrl,
            openBrowserUrl = openBrowserUrl,
            savedPages = savedPages
        )
    }

    suspend fun fetchUrlPreview(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "PocketBot-Android/0.2")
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
                "HTTP ${response.code} from $url:\n${cleaned.take(3000)}"
            }
        } catch (e: Exception) {
            "Failed to fetch $url: ${e.message}"
        }
    }
}
