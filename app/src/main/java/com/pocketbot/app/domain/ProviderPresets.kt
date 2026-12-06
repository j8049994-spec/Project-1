package com.pocketbot.app.domain

data class ProviderPreset(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val keyHint: String
)

object ProviderPresets {
    val VENICE = ProviderPreset(
        id = "venice",
        displayName = "Venice AI",
        defaultBaseUrl = "https://api.venice.ai/api/v1",
        defaultModel = "glm-5-3-flash-uncensored",
        suggestedModels = listOf(
            "glm-5-3-flash-uncensored",
            "olafangensan-glm-4.7-flash-heretic",
            "deepseek-v3.2",
            "llama-3.3-70b"
        ),
        keyHint = "Paste your Venice AI API key"
    )

    val XAI = ProviderPreset(
        id = "xai",
        displayName = "xAI (Grok)",
        defaultBaseUrl = "https://api.x.ai/v1",
        defaultModel = "grok-4",
        suggestedModels = listOf(
            "grok-4",
            "grok-3-mini",
            "grok-3"
        ),
        keyHint = "Paste your xAI API key (xai-...)"
    )

    val OPENROUTER = ProviderPreset(
        id = "openrouter",
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "anthropic/claude-sonnet-4",
        suggestedModels = listOf(
            "anthropic/claude-sonnet-4",
            "openai/gpt-4o",
            "deepseek/deepseek-chat"
        ),
        keyHint = "Paste your OpenRouter key (sk-or-...)"
    )

    val CUSTOM = ProviderPreset(
        id = "custom",
        displayName = "Custom OpenAI-Compatible",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        suggestedModels = listOf("gpt-4o-mini", "llama3.2"),
        keyHint = "Paste your API key"
    )

    val ALL = listOf(VENICE, XAI, OPENROUTER, CUSTOM)

    fun byId(id: String): ProviderPreset = ALL.firstOrNull { it.id == id } ?: CUSTOM
}

/**
 * Clean abstraction for future public subscription / Pro tier (v2).
 * In v1, everything is unlocked locally via BYOK.
 */
interface EntitlementRepository {
    fun isProUnlocked(): Boolean
    fun getPlanLabel(): String
}

class LocalByokEntitlementRepository : EntitlementRepository {
    override fun isProUnlocked(): Boolean = false
    override fun getPlanLabel(): String = "Open Source BYOK (Free)"
}
