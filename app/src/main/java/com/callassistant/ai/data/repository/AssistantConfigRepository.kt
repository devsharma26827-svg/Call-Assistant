package com.callassistant.ai.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.callassistant.ai.BuildConfig
import com.callassistant.ai.data.model.AiAudioMode
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.LlmProviderPreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists Phase 3 configuration (all-caller auto-pickup timer, greeting,
 * and Multi-LLM provider keys) in app-private SharedPreferences.
 */
class AssistantConfigRepository(
    context: Context,
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<AssistantConfig> = _config.asStateFlow()

    fun current(): AssistantConfig = _config.value

    fun updateConfig(transform: (AssistantConfig) -> AssistantConfig) {
        val next = transform(_config.value).let { raw ->
            raw.copy(autoPickupDelaySeconds = raw.normalizedDelaySeconds())
        }
        writeConfig(next)
        _config.value = next
    }

    private fun prefOrFallback(key: String, fallback: String): String =
        prefs.getString(key, null)?.takeIf { it.isNotBlank() } ?: fallback.trim()

    private fun readConfig(): AssistantConfig {
        val defaults = AssistantConfig()
        val savedGreeting = prefOrFallback(KEY_GREETING_MESSAGE, defaults.greetingMessage)
        val normalizedGreeting = if (
            savedGreeting == "Haan ji namaste! Dev Sir abhi busy hain, main unki assistant bol rahi hoon — bataiye kya kaam tha?"
        ) {
            defaults.greetingMessage
        } else {
            savedGreeting
        }
        return AssistantConfig(
            autoPickupEnabled = prefs.getBoolean(KEY_AUTO_PICKUP_ENABLED, defaults.autoPickupEnabled),
            autoPickupDelaySeconds = prefs.getInt(KEY_AUTO_PICKUP_DELAY, defaults.autoPickupDelaySeconds)
                .coerceIn(3, 14),
            ownerName = prefOrFallback(KEY_OWNER_NAME, defaults.ownerName),
            greetingMessage = normalizedGreeting,
            preferredProvider = LlmProviderPreference.fromName(
                prefs.getString(KEY_PREFERRED_PROVIDER, defaults.preferredProvider.name),
            ),
            geminiApiKey = prefOrFallback(KEY_GEMINI_KEY, BuildConfig.ENV_GEMINI_API_KEY_1),
            geminiApiKey2 = prefOrFallback(KEY_GEMINI_KEY_2, BuildConfig.ENV_GEMINI_API_KEY_2),
            geminiApiKey3 = prefOrFallback(KEY_GEMINI_KEY_3, BuildConfig.ENV_GEMINI_API_KEY_3),
            extraGeminiApiKeys = readExtraGeminiKeys(),
            groqApiKey = prefOrFallback(KEY_GROQ_KEY, BuildConfig.ENV_GROQ_API_KEY),
            deepgramApiKey = prefOrFallback(KEY_DEEPGRAM_KEY, BuildConfig.ENV_DEEPGRAM_API_KEY),
            livekitUrl = prefOrFallback(KEY_LIVEKIT_URL, BuildConfig.ENV_LIVEKIT_URL),
            livekitApiKey = prefOrFallback(KEY_LIVEKIT_API_KEY, BuildConfig.ENV_LIVEKIT_API_KEY),
            livekitApiSecret = prefOrFallback(KEY_LIVEKIT_API_SECRET, BuildConfig.ENV_LIVEKIT_API_SECRET),
            kokoroTtsUrl = prefOrFallback(KEY_KOKORO_TTS_URL, BuildConfig.ENV_KOKORO_TTS_URL),
            geminiVoiceName = prefOrFallback(
                KEY_GEMINI_VOICE,
                BuildConfig.ENV_GEMINI_VOICE_NAME.ifBlank { defaults.geminiVoiceName },
            ),
            speakGreetingOnAutoPickup = prefs.getBoolean(
                KEY_SPEAK_GREETING,
                defaults.speakGreetingOnAutoPickup,
            ),
            aiAudioMode = AiAudioMode.fromName(
                prefs.getString(KEY_AUDIO_MODE, defaults.aiAudioMode.name),
            ),
            muteAiOnOwnerPhone = prefs.getBoolean(KEY_MUTE_AI_ON_OWNER, defaults.muteAiOnOwnerPhone),
            voipBridgeWsUrl = prefOrFallback(KEY_VOIP_BRIDGE_URL, BuildConfig.ENV_VOIP_BRIDGE_WS_URL),
            aiForwardNumber = prefs.getString(KEY_AI_FORWARD_NUMBER, "") ?: "",
            autoSpamGuardEnabled = prefs.getBoolean(KEY_AUTO_SPAM_GUARD, defaults.autoSpamGuardEnabled),
            autoExtractReminders = prefs.getBoolean(KEY_AUTO_REMINDERS, defaults.autoExtractReminders),
        )
    }

    private fun readExtraGeminiKeys(): List<String> {
        val raw = prefs.getString(KEY_EXTRA_GEMINI_KEYS, null)?.trim() ?: return emptyList()
        if (raw.isEmpty()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx, "") }
        }.getOrDefault(emptyList())
    }

    private fun writeConfig(value: AssistantConfig) {
        prefs.edit()
            .putBoolean(KEY_AUTO_PICKUP_ENABLED, value.autoPickupEnabled)
            .putInt(KEY_AUTO_PICKUP_DELAY, value.normalizedDelaySeconds())
            .putString(KEY_OWNER_NAME, value.normalizedOwnerName())
            .putString(KEY_GREETING_MESSAGE, value.greetingMessage)
            .putString(KEY_PREFERRED_PROVIDER, value.preferredProvider.name)
            .putString(KEY_GEMINI_KEY, value.geminiApiKey.trim())
            .putString(KEY_GEMINI_KEY_2, value.geminiApiKey2.trim())
            .putString(KEY_GEMINI_KEY_3, value.geminiApiKey3.trim())
            .putString(
                KEY_EXTRA_GEMINI_KEYS,
                org.json.JSONArray(value.extraGeminiApiKeys.map { it.trim() }).toString(),
            )
            .putString(KEY_GROQ_KEY, value.groqApiKey.trim())
            .putString(KEY_DEEPGRAM_KEY, value.deepgramApiKey.trim())
            .putString(KEY_LIVEKIT_URL, value.livekitUrl.trim())
            .putString(KEY_LIVEKIT_API_KEY, value.livekitApiKey.trim())
            .putString(KEY_LIVEKIT_API_SECRET, value.livekitApiSecret.trim())
            .putString(KEY_KOKORO_TTS_URL, value.kokoroTtsUrl.trim())
            .putString(KEY_GEMINI_VOICE, value.geminiVoiceName.trim().ifBlank { "Aoede" })
            .putBoolean(KEY_SPEAK_GREETING, value.speakGreetingOnAutoPickup)
            .putString(KEY_AUDIO_MODE, value.aiAudioMode.name)
            .putBoolean(KEY_MUTE_AI_ON_OWNER, value.muteAiOnOwnerPhone)
            .putString(KEY_VOIP_BRIDGE_URL, value.voipBridgeWsUrl.trim())
            .putString(KEY_AI_FORWARD_NUMBER, value.aiForwardNumber.trim())
            .putBoolean(KEY_AUTO_SPAM_GUARD, value.autoSpamGuardEnabled)
            .putBoolean(KEY_AUTO_REMINDERS, value.autoExtractReminders)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "assistant_phase3_config"
        private const val KEY_AUTO_PICKUP_ENABLED = "auto_pickup_enabled"
        private const val KEY_AUTO_PICKUP_DELAY = "auto_pickup_delay_seconds"
        private const val KEY_OWNER_NAME = "owner_name"
        private const val KEY_GREETING_MESSAGE = "greeting_message"
        private const val KEY_PREFERRED_PROVIDER = "preferred_provider"
        private const val KEY_GEMINI_KEY = "gemini_api_key"
        private const val KEY_GEMINI_KEY_2 = "gemini_api_key_2"
        private const val KEY_GEMINI_KEY_3 = "gemini_api_key_3"
        private const val KEY_EXTRA_GEMINI_KEYS = "extra_gemini_api_keys"
        private const val KEY_GROQ_KEY = "groq_api_key"
        private const val KEY_DEEPGRAM_KEY = "deepgram_api_key"
        private const val KEY_LIVEKIT_URL = "livekit_url"
        private const val KEY_LIVEKIT_API_KEY = "livekit_api_key"
        private const val KEY_LIVEKIT_API_SECRET = "livekit_api_secret"
        private const val KEY_KOKORO_TTS_URL = "kokoro_tts_url"
        private const val KEY_GEMINI_VOICE = "gemini_voice_name"
        private const val KEY_SPEAK_GREETING = "speak_greeting_on_auto_pickup"
        private const val KEY_AUDIO_MODE = "ai_audio_mode"
        private const val KEY_MUTE_AI_ON_OWNER = "mute_ai_on_owner_phone"
        private const val KEY_VOIP_BRIDGE_URL = "voip_bridge_ws_url"
        private const val KEY_AI_FORWARD_NUMBER = "ai_forward_number"
        private const val KEY_AUTO_SPAM_GUARD = "auto_spam_guard"
        private const val KEY_AUTO_REMINDERS = "auto_extract_reminders"
    }
}
