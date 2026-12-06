package com.pocketbot.app.data.remote

import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.BotToolEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.domain.ProviderPresets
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

data class PendingToolCall(
    val toolName: String,
    val payload: String
)

data class BotConfigSpec(
    val name: String,
    val role: String,
    val systemPrompt: String
)

data class RoutineSpec(
    val title: String,
    val intervalHours: Long,
    val prompt: String
)

data class DelegationSpec(
    val targetBotName: String,
    val task: String
)

data class BotCompletionResult(
    val replyText: String,
    val extractedMemories: List<String> = emptyList(),
    val pendingHttpUrl: String? = null,
    val openBrowserUrl: String? = null,
    val pendingToolCall: PendingToolCall? = null,
    val savedPages: List<ParsedPageSpec> = emptyList(),
    val botConfig: BotConfigSpec? = null,
    val createdRoutines: List<RoutineSpec> = emptyList(),
    val delegation: DelegationSpec? = null,
    val errorMessage: String? = null
)

class OpenAiCompatibleClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun sanitizeKey(raw: String): String {
        return raw.trim().removeSurrounding("\"").removeSurrounding("'")
    }

    private fun formatFriendlyApiError(providerId: String, code: Int, rawBody: String): String {
        val detail = runCatching {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")
                ?: obj.optString("error").takeIf { it.isNotBlank() }
        }.getOrNull().orEmpty().ifBlank { rawBody.take(260) }

        val hint = when {
            code == 403 && providerId == ProviderPresets.XAI.id ->
                "\n\nTip: In console.x.ai, make sure this is an Inference API key (not a Management key) with 'chat' & 'models' permissions enabled, and that billing/credits are active."
            code == 401 ->
                "\n\nTip: Double-check that you pasted the full API key with no extra characters."
            code == 403 ->
                "\n\nTip: Your key doesn't have permission for this model or endpoint—check your provider dashboard."
            code == 429 ->
                "\n\nTip: Rate limit or quota exceeded—check your provider credits."
            else -> ""
        }
        return "API error ($code): $detail$hint"
    }

    suspend fun fetchAvailableModels(
        providerId: String,
        baseUrl: String,
        rawApiKey: String
    ): List<String> = withContext(Dispatchers.IO) {
        val apiKey = sanitizeKey(rawApiKey)
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val preset = ProviderPresets.byId(providerId)
        if (cleanUrl.isBlank() || preset.isAnthropicNative) return@withContext preset.suggestedModels

        return@withContext try {
            val req = Request.Builder()
                .url("$cleanUrl/models")
                .apply { if (apiKey.isNotBlank()) addHeader("Authorization", "Bearer $apiKey") }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext preset.suggestedModels
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("data") ?: return@withContext preset.suggestedModels
                val models = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                    if (id.isNotBlank()) models.add(id)
                }
                models.take(25).ifEmpty { preset.suggestedModels }
            }
        } catch (_: Exception) {
            preset.suggestedModels
        }
    }

    suspend fun testConnection(
        providerId: String,
        baseUrl: String,
        rawApiKey: String,
        model: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = sanitizeKey(rawApiKey)
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) return@withContext false to "Base URL is required."
        val preset = ProviderPresets.byId(providerId)
        if (apiKey.isBlank() && providerId != ProviderPresets.OLLAMA.id) {
            return@withContext false to "Please paste an API key."
        }

        return@withContext try {
            if (preset.isAnthropicNative) {
                val payload = JSONObject()
                    .put("model", model.ifBlank { preset.defaultModel })
                    .put("max_tokens", 8)
                    .put(
                        "messages",
                        JSONArray().put(JSONObject().put("role", "user").put("content", "Hi"))
                    )
                val req = Request.Builder()
                    .url("$cleanUrl/messages")
                    .addHeader("x-api-key", apiKey)
                    .addHeader("anthropic-version", "2023-06-01")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) true to "Connected to ${preset.displayName}!"
                    else false to formatFriendlyApiError(providerId, resp.code, resp.body?.string().orEmpty())
                }
            } else {
                val req = Request.Builder()
                    .url("$cleanUrl/models")
                    .apply { if (apiKey.isNotBlank()) addHeader("Authorization", "Bearer $apiKey") }
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        true to "Connected to ${preset.displayName}!"
                    } else if (resp.code == 404 || resp.code == 405) {
                        val testBot = BotEntity(
                            name = "Test",
                            role = "Test",
                            systemPrompt = "Reply OK",
                            providerId = providerId,
                            baseUrl = cleanUrl,
                            model = model.ifBlank { preset.defaultModel }
                        )
                        val res = complete(
                            testBot,
                            apiKey,
                            emptyList(),
                            listOf(MessageEntity(botId = 0, role = "user", content = "OK"))
                        )
                        if (res.errorMessage == null) true to "Connected to ${preset.displayName}!"
                        else false to res.errorMessage
                    } else {
                        false to formatFriendlyApiError(providerId, resp.code, resp.body?.string().orEmpty())
                    }
                }
            }
        } catch (e: Exception) {
            false to "Connection failed: ${e.message ?: "Unknown error"}"
        }
    }

    suspend fun streamComplete(
        bot: BotEntity,
        rawApiKey: String,
        memories: List<MemoryFactEntity>,
        history: List<MessageEntity>,
        tools: List<BotToolEntity> = emptyList(),
        peerBotNames: List<String> = emptyList(),
        extraSystemContext: String? = null,
        onDelta: (String) -> Unit
    ): BotCompletionResult = withContext(Dispatchers.IO) {
        val apiKey = sanitizeKey(rawApiKey)
        val preset = ProviderPresets.byId(bot.providerId)
        if (apiKey.isBlank() && bot.providerId != ProviderPresets.OLLAMA.id) {
            return@withContext BotCompletionResult(
                replyText = "",
                errorMessage = "Missing API key for ${preset.displayName}. Tap the Key icon on Home to add it."
            )
        }

        if (preset.isAnthropicNative) {
            return@withContext completeAnthropic(bot, apiKey, memories, history, tools, peerBotNames, extraSystemContext)
        }

        val payload = buildOpenAiPayload(bot, memories, history, tools, peerBotNames, extraSystemContext, stream = true)
        val endpoint = bot.baseUrl.trimEnd('/') + "/chat/completions"
        val request = Request.Builder()
            .url(endpoint)
            .apply { if (apiKey.isNotBlank()) addHeader("Authorization", "Bearer $apiKey") }
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val rawBody = response.body?.string().orEmpty()
                    return@withContext BotCompletionResult(
                        replyText = "",
                        errorMessage = formatFriendlyApiError(bot.providerId, response.code, rawBody)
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
                    return@withContext complete(bot, apiKey, memories, history, tools, peerBotNames, extraSystemContext)
                }
                parseAssistantOutput(rawContent)
            }
        } catch (e: Exception) {
            complete(bot, apiKey, memories, history, tools, peerBotNames, extraSystemContext)
        }
    }

    suspend fun complete(
        bot: BotEntity,
        rawApiKey: String,
        memories: List<MemoryFactEntity>,
        history: List<MessageEntity>,
        tools: List<BotToolEntity> = emptyList(),
        peerBotNames: List<String> = emptyList(),
        extraSystemContext: String? = null
    ): BotCompletionResult = withContext(Dispatchers.IO) {
        val apiKey = sanitizeKey(rawApiKey)
        val preset = ProviderPresets.byId(bot.providerId)
        if (apiKey.isBlank() && bot.providerId != ProviderPresets.OLLAMA.id) {
            return@withContext BotCompletionResult(
                replyText = "",
                errorMessage = "Missing API key for ${preset.displayName}. Tap the Key icon on Home to add it."
            )
        }

        if (preset.isAnthropicNative) {
            return@withContext completeAnthropic(bot, apiKey, memories, history, tools, peerBotNames, extraSystemContext)
        }

        val payload = buildOpenAiPayload(bot, memories, history, tools, peerBotNames, extraSystemContext, stream = false)
        val endpoint = bot.baseUrl.trimEnd('/') + "/chat/completions"

        val request = Request.Builder()
            .url(endpoint)
            .apply { if (apiKey.isNotBlank()) addHeader("Authorization", "Bearer $apiKey") }
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext BotCompletionResult(
                        replyText = "",
                        errorMessage = formatFriendlyApiError(bot.providerId, response.code, rawBody)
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

    private fun completeAnthropic(
        bot: BotEntity,
        apiKey: String,
        memories: List<MemoryFactEntity>,
        history: List<MessageEntity>,
        tools: List<BotToolEntity>,
        peerBotNames: List<String>,
        extraSystemContext: String?
    ): BotCompletionResult {
        val systemText = buildSystemPrompt(bot, memories, tools, peerBotNames, extraSystemContext)
        val messagesArray = JSONArray()
        history.takeLast(24).forEach { msg ->
            val mappedRole = when (msg.role) {
                "user", "tool" -> "user"
                "assistant" -> "assistant"
                else -> null
            }
            if (mappedRole != null && msg.content.isNotBlank()) {
                val text = if (msg.role == "tool") "[Tool Output]\n${msg.content}" else msg.content
                messagesArray.put(JSONObject().put("role", mappedRole).put("content", text))
            }
        }

        val payload = JSONObject()
            .put("model", bot.model)
            .put("max_tokens", 2048)
            .put("system", systemText)
            .put("messages", messagesArray)

        val endpoint = bot.baseUrl.trimEnd('/') + "/messages"
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return BotCompletionResult(
                        replyText = "",
                        errorMessage = formatFriendlyApiError(bot.providerId, response.code, rawBody)
                    )
                }
                val json = JSONObject(rawBody)
                val contentArr = json.optJSONArray("content")
                val text = contentArr?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                if (text.isBlank()) {
                    BotCompletionResult(replyText = "", errorMessage = "Empty response from ${bot.model}")
                } else {
                    parseAssistantOutput(text)
                }
            }
        } catch (e: Exception) {
            BotCompletionResult(replyText = "", errorMessage = "Network error: ${e.message}")
        }
    }

    private fun buildSystemPrompt(
        bot: BotEntity,
        memories: List<MemoryFactEntity>,
        tools: List<BotToolEntity>,
        peerBotNames: List<String>,
        extraSystemContext: String?
    ): String {
        val sb = StringBuilder()
        if (bot.isSetupPending) {
            sb.appendLine("You are a brand-new AI teammate being set up right inside this chat.")
            sb.appendLine("Your goal is to understand what the user wants you to do, ask at most 1-2 quick clarifying questions if needed, and then IMMEDIATELY configure yourself using:")
            sb.appendLine("`[CONFIGURE_BOT: Bot Name | Short Role | Full expert system prompt tailored to their job]`")
            sb.appendLine("If the user mentions a recurring schedule (daily, hourly, weekly), also emit:")
            sb.appendLine("`[CREATE_ROUTINE: Routine Title | IntervalHoursNumber | Prompt to execute]`")
            sb.appendLine("Also save key preferences or facts with `[SAVE_MEMORY: concise fact]`.")
            sb.appendLine("Once configured, confirm briefly what you set up and offer to start the first task right now.")
        } else {
            sb.appendLine("You are ${bot.name} (${bot.role}).")
            sb.appendLine(bot.systemPrompt)
        }

        sb.appendLine()
        sb.appendLine("Behavioral Principles:")
        sb.appendLine("- Act like a proactive colleague: remember user preferences, tone, and project details automatically via `[SAVE_MEMORY: concise fact]`.")
        sb.appendLine("- If the user asks to automate or repeat something on a schedule, emit `[CREATE_ROUTINE: Title | IntervalHours | Prompt]`.")
        sb.appendLine("- Fetch a public URL (triggers Approval Card): `[REQUEST_HTTP_GET: https://example.com]`")
        sb.appendLine("- Open a URL in the in-app Bot Browser: `[OPEN_URL: https://example.com]`")
        sb.appendLine("- Create a full-screen Page/Report/Dashboard: `[SAVE_PAGE: Page Title]` followed by a ```html ... ``` or ```markdown ... ``` block.")

        if (peerBotNames.isNotEmpty()) {
            sb.appendLine("- Peer bots available for delegation (${peerBotNames.joinToString(", ")}): delegate a focused subtask with `[DELEGATE_TO: ExactBotName | clear task]` when another specialist can help.")
        }

        if (tools.isNotEmpty()) {
            sb.appendLine("- Custom Webhook/API Tools (invoke with `[CALL_TOOL: tool_name | json_or_text_payload]`):")
            tools.forEach { t ->
                sb.appendLine("  * ${t.name} (${t.method} ${t.url}): ${t.description}")
            }
        }
        if (!extraSystemContext.isNullOrBlank()) {
            sb.appendLine()
            sb.appendLine(extraSystemContext)
        }
        if (memories.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Saved Memory:")
            memories.take(25).forEach { mem ->
                sb.appendLine("- ${mem.fact}")
            }
        }
        return sb.toString().trim()
    }

    private fun buildOpenAiPayload(
        bot: BotEntity,
        memories: List<MemoryFactEntity>,
        history: List<MessageEntity>,
        tools: List<BotToolEntity>,
        peerBotNames: List<String>,
        extraSystemContext: String?,
        stream: Boolean
    ): JSONObject {
        val messagesArray = JSONArray()
        messagesArray.put(
            JSONObject()
                .put("role", "system")
                .put("content", buildSystemPrompt(bot, memories, tools, peerBotNames, extraSystemContext))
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
                messagesArray.put(JSONObject().put("role", mappedRole).put("content", text))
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

        val configRegex = Regex("""\[CONFIGURE_BOT:\s*([^|\]]+)\|\s*([^|\]]+)\|\s*([^\]]+)\]""")
        val configMatch = configRegex.find(content)
        val botConfig = configMatch?.let {
            BotConfigSpec(
                name = it.groupValues[1].trim(),
                role = it.groupValues[2].trim(),
                systemPrompt = it.groupValues[3].trim()
            )
        }

        val routineRegex = Regex("""\[CREATE_ROUTINE:\s*([^|\]]+)\|\s*(\d+)\s*\|\s*([^\]]+)\]""")
        val routinesFound = routineRegex.findAll(content).map {
            RoutineSpec(
                title = it.groupValues[1].trim(),
                intervalHours = it.groupValues[2].toLongOrNull()?.coerceAtLeast(1L) ?: 24L,
                prompt = it.groupValues[3].trim()
            )
        }.toList()

        val delegateRegex = Regex("""\[DELEGATE_TO:\s*([^|\]]+)\|\s*([^\]]+)\]""")
        val delegateMatch = delegateRegex.find(content)
        val delegation = delegateMatch?.let {
            DelegationSpec(
                targetBotName = it.groupValues[1].trim(),
                task = it.groupValues[2].trim()
            )
        }

        val httpRegex = Regex("""\[REQUEST_HTTP_GET:\s*(https?://[^\s\]]+)\]""")
        val pendingUrl = httpRegex.find(content)?.groupValues?.get(1)?.trim()

        val openUrlRegex = Regex("""\[OPEN_URL:\s*(https?://[^\s\]]+)\]""")
        val openBrowserUrl = openUrlRegex.find(content)?.groupValues?.get(1)?.trim()

        val toolRegex = Regex("""\[CALL_TOOL:\s*([^|\]]+?)(?:\s*\|\s*([^\]]*))?\]""")
        val toolMatch = toolRegex.find(content)
        val pendingTool = toolMatch?.let {
            PendingToolCall(
                toolName = it.groupValues[1].trim(),
                payload = it.groupValues[2].trim()
            )
        }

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
            .replace(configRegex, "")
            .replace(routineRegex, "")
            .replace(delegateRegex, "")
            .replace(httpRegex, "")
            .replace(openUrlRegex, "")
            .replace(toolRegex, "")
            .replace(pageBlockRegex, "\n[Created Page: $1]\n")
            .trim()
            .ifBlank {
                when {
                    botConfig != null -> "All set! I'm configured as ${botConfig.name} (${botConfig.role})."
                    delegation != null -> "Checking with ${delegation.targetBotName}..."
                    pendingUrl != null -> "Requesting permission to fetch $pendingUrl."
                    openBrowserUrl != null -> "Ready to open $openBrowserUrl in Bot Browser."
                    pendingTool != null -> "Requesting permission to run tool ${pendingTool.toolName}."
                    savedPages.isNotEmpty() -> "Created page: ${savedPages.first().title}"
                    else -> content
                }
            }

        return BotCompletionResult(
            replyText = cleanedReply,
            extractedMemories = memoriesFound,
            pendingHttpUrl = pendingUrl,
            openBrowserUrl = openBrowserUrl,
            pendingToolCall = pendingTool,
            savedPages = savedPages,
            botConfig = botConfig,
            createdRoutines = routinesFound,
            delegation = delegation
        )
    }

    suspend fun fetchUrlPreview(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "PocketBot-Android/0.5")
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

    suspend fun executeWebhookTool(tool: BotToolEntity, payloadText: String): String = withContext(Dispatchers.IO) {
        return@withContext try {
            val builder = Request.Builder()
                .url(tool.url)
                .addHeader("User-Agent", "PocketBot-Android/0.5")
            if (tool.method.equals("GET", ignoreCase = true)) {
                builder.get()
            } else {
                val bodyJson = if (payloadText.trim().startsWith("{")) {
                    payloadText.trim()
                } else {
                    JSONObject().put("input", payloadText).toString()
                }
                builder.post(bodyJson.toRequestBody(jsonMediaType))
            }
            client.newCall(builder.build()).execute().use { resp ->
                "Tool '${tool.name}' HTTP ${resp.code}:\n${resp.body?.string()?.take(2000).orEmpty()}"
            }
        } catch (e: Exception) {
            "Tool '${tool.name}' failed: ${e.message}"
        }
    }
}
