# PocketBot

Open-source, on-device Android alternative to Grok Bot and Rakazo — **zero cloud hosting required**.

Give each AI bot its own role, model, persistent memory, scheduled background routines, and human-in-the-loop approval cards, powered by **your own API keys** (Venice AI, xAI / Grok, OpenRouter, or any OpenAI-compatible endpoint).

## Features (v1)
- **Multi-Bot Teammates:** Create custom bots with their own roles, system prompts, and isolated chat threads (ships with *Chief of Staff*, *Researcher*, and *Builder*).
- **Bring Your Own Key (BYOK):** Encrypted on-device key storage (`EncryptedSharedPreferences`) with presets for **Venice AI**, **xAI (Grok)**, **OpenRouter**, and **Custom OpenAI-compatible** APIs.
- **Persistent Bot Memory:** Save facts per bot (or let the bot save them automatically) and inject them into every conversation.
- **Scheduled Background Routines:** Run bot prompts on an hourly/daily schedule via Android `WorkManager` and get local notifications when results are ready.
- **Approval Cards:** Bots ask for your explicit **Allow / Deny** tap before fetching external URLs.
- **Voice Input:** Tap the mic button in any chat to dictate prompts hands-free.

## How to Install the APK (No Coding Needed)
1. Open the **[Releases](../../releases)** page of this repository.
2. Download **`PocketBot-debug.apk`** from **PocketBot Latest APK**.
3. Open the downloaded file on your Android phone and allow installing from your browser/files app if prompted.
4. Open **PocketBot**, tap the **Key** icon in the top-right, and paste your **Venice AI** or **xAI** API key.

## License
Apache License 2.0 — see [LICENSE](LICENSE).
