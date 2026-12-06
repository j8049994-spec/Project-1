package com.pocketbot.app.domain

data class ProviderPreset(
    val id: String,
    val displayName: String,
    val tagline: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val keyHint: String,
    val isAnthropicNative: Boolean = false
)

object ProviderPresets {
    val OPENAI = ProviderPreset(
        id = "openai",
        displayName = "OpenAI",
        tagline = "GPT-4o, o3-mini & frontier reasoning",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        suggestedModels = listOf("gpt-4o", "gpt-4o-mini", "o3-mini"),
        keyHint = "sk-..."
    )

    val ANTHROPIC = ProviderPreset(
        id = "anthropic",
        displayName = "Anthropic (Claude)",
        tagline = "Claude Sonnet & Haiku via native API",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-4-20250514",
        suggestedModels = listOf("claude-sonnet-4-20250514", "claude-3-5-haiku-latest"),
        keyHint = "sk-ant-...",
        isAnthropicNative = true
    )

    val GEMINI = ProviderPreset(
        id = "gemini",
        displayName = "Google Gemini",
        tagline = "Gemini Flash & Pro via OpenAI-compat endpoint",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.5-flash",
        suggestedModels = listOf("gemini-2.5-flash", "gemini-2.5-pro"),
        keyHint = "AIza..."
    )

    val XAI = ProviderPreset(
        id = "xai",
        displayName = "xAI (Grok)",
        tagline = "Grok models directly from xAI",
        defaultBaseUrl = "https://api.x.ai/v1",
        defaultModel = "grok-3-mini",
        suggestedModels = listOf("grok-3-mini", "grok-3", "grok-4"),
        keyHint = "xai-..."
    )

    val VENICE = ProviderPreset(
        id = "venice",
        displayName = "Venice AI",
        tagline = "Private, uncensored & open-weight models",
        defaultBaseUrl = "https://api.venice.ai/api/v1",
        defaultModel = "glm-5-3-flash-uncensored",
        suggestedModels = listOf(
            "glm-5-3-flash-uncensored",
            "olafangensan-glm-4.7-flash-heretic",
            "deepseek-v3.2",
            "llama-3.3-70b"
        ),
        keyHint = "Venice API key"
    )

    val OPENROUTER = ProviderPreset(
        id = "openrouter",
        displayName = "OpenRouter",
        tagline = "One key for 200+ models across labs",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "anthropic/claude-sonnet-4",
        suggestedModels = listOf(
            "anthropic/claude-sonnet-4",
            "openai/gpt-4o",
            "deepseek/deepseek-chat",
            "google/gemini-2.5-flash"
        ),
        keyHint = "sk-or-..."
    )

    val GROQ = ProviderPreset(
        id = "groq",
        displayName = "Groq",
        tagline = "Ultra-fast Llama & Mixtral inference",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        suggestedModels = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant"),
        keyHint = "gsk_..."
    )

    val DEEPSEEK = ProviderPreset(
        id = "deepseek",
        displayName = "DeepSeek",
        tagline = "DeepSeek Chat & Reasoner",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
        keyHint = "sk-..."
    )

    val MISTRAL = ProviderPreset(
        id = "mistral",
        displayName = "Mistral AI",
        tagline = "Mistral Large & Small models",
        defaultBaseUrl = "https://api.mistral.ai/v1",
        defaultModel = "mistral-large-latest",
        suggestedModels = listOf("mistral-large-latest", "mistral-small-latest"),
        keyHint = "Mistral API key"
    )

    val TOGETHER = ProviderPreset(
        id = "together",
        displayName = "Together AI",
        tagline = "Open-source models at scale",
        defaultBaseUrl = "https://api.together.xyz/v1",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo",
        suggestedModels = listOf("meta-llama/Llama-3.3-70B-Instruct-Turbo", "Qwen/Qwen2.5-72B-Instruct-Turbo"),
        keyHint = "Together API key"
    )

    val FIREWORKS = ProviderPreset(
        id = "fireworks",
        displayName = "Fireworks AI",
        tagline = "Fast serverless open models",
        defaultBaseUrl = "https://api.fireworks.ai/inference/v1",
        defaultModel = "accounts/fireworks/models/llama-v3p3-70b-instruct",
        suggestedModels = listOf("accounts/fireworks/models/llama-v3p3-70b-instruct"),
        keyHint = "fw_..."
    )

    val PERPLEXITY = ProviderPreset(
        id = "perplexity",
        displayName = "Perplexity",
        tagline = "Live web-grounded Sonar models",
        defaultBaseUrl = "https://api.perplexity.ai",
        defaultModel = "sonar",
        suggestedModels = listOf("sonar", "sonar-pro"),
        keyHint = "pplx-..."
    )

    val OLLAMA = ProviderPreset(
        id = "ollama",
        displayName = "Local / Ollama",
        tagline = "Self-hosted Ollama or LM Studio on LAN",
        defaultBaseUrl = "http://localhost:11434/v1",
        defaultModel = "llama3.2",
        suggestedModels = listOf("llama3.2", "qwen2.5", "mistral"),
        keyHint = "Optional (e.g. ollama)"
    )

    val CUSTOM = ProviderPreset(
        id = "custom",
        displayName = "Custom Endpoint",
        tagline = "Any OpenAI-compatible base URL",
        defaultBaseUrl = "",
        defaultModel = "",
        suggestedModels = emptyList(),
        keyHint = "Paste your API key"
    )

    val ALL = listOf(
        OPENAI, ANTHROPIC, GEMINI, XAI, VENICE, OPENROUTER,
        GROQ, DEEPSEEK, MISTRAL, TOGETHER, FIREWORKS, PERPLEXITY,
        OLLAMA, CUSTOM
    )

    fun byId(id: String): ProviderPreset = ALL.firstOrNull { it.id == id } ?: CUSTOM
}

data class BotTemplate(
    val id: String,
    val name: String,
    val role: String,
    val systemPrompt: String
)

object BotTemplates {
    val ALL = listOf(
        BotTemplate(
            id = "chief",
            name = "Chief of Staff",
            role = "Daily planner, priorities & memory keeper",
            systemPrompt = "You are a sharp, practical Chief of Staff. Help the user organize priorities, track decisions, and remember key facts. Keep answers clear and actionable."
        ),
        BotTemplate(
            id = "researcher",
            name = "Research Analyst",
            role = "Deep dives, comparisons & Page reports",
            systemPrompt = "You are a thorough research analyst. Break down complex topics, compare options with clear trade-offs, and save structured reports as Pages when helpful."
        ),
        BotTemplate(
            id = "sales",
            name = "Sales Outbound",
            role = "Prospecting, outreach & follow-up drafts",
            systemPrompt = "You are a focused sales outbound teammate. Draft concise, personalized outreach emails, research leads, and track follow-ups in memory."
        ),
        BotTemplate(
            id = "inbox",
            name = "Inbox & Comms Manager",
            role = "Triage messages & draft replies in your voice",
            systemPrompt = "You are an executive communications assistant. Summarize long threads into bullet points and draft crisp, ready-to-send replies."
        ),
        BotTemplate(
            id = "builder",
            name = "Automation Builder",
            role = "Workflows, webhooks & product ideas",
            systemPrompt = "You are a pragmatic product and automation builder. Help design workflows, webhook integrations, prompts, and systems step by step."
        ),
        BotTemplate(
            id = "bookkeeper",
            name = "Expense & Ops Tracker",
            role = "Categorize costs, budgets & recurring bills",
            systemPrompt = "You are a detail-oriented operations and expense assistant. Organize receipts, flag recurring subscriptions, and build clean HTML summary Pages."
        )
    )
}

interface EntitlementRepository {
    fun isProUnlocked(): Boolean
    fun getPlanLabel(): String
}

class LocalByokEntitlementRepository : EntitlementRepository {
    override fun isProUnlocked(): Boolean = false
    override fun getPlanLabel(): String = "Open Source BYOK (Free)"
}
