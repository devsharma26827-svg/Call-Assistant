package com.callassistant.ai.data.repository

import android.content.Context
import android.content.SharedPreferences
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

    private fun readConfig(): AssistantConfig {
        val defaults = AssistantConfig()
        return AssistantConfig(
            autoPickupEnabled = prefs.getBoolean(KEY_AUTO_PICKUP_ENABLED, defaults.autoPickupEnabled),
            autoPickupDelaySeconds = prefs.getInt(KEY_AUTO_PICKUP_DELAY, defaults.autoPickupDelaySeconds)
                .coerceIn(3, 14),
            ownerName = prefs.getString(KEY_OWNER_NAME, defaults.ownerName)
                ?.takeIf { it.isNotBlank() } ?: defaults.ownerName,
            greetingMessage = prefs.getString(KEY_GREETING_MESSAGE, defaults.greetingMessage)
                ?.takeIf { it.isNotBlank() } ?: defaults.greetingMessage,
            preferredProvider = LlmProviderPreference.fromName(
                prefs.getString(KEY_PREFERRED_PROVIDER, defaults.preferredProvider.name),
            ),
            geminiApiKey = prefs.getString(KEY_GEMINI_KEY, "") ?: "",
            geminiApiKey2 = prefs.getString(KEY_GEMINI_KEY_2, "") ?: "",
            geminiApiKey3 = prefs.getString(KEY_GEMINI_KEY_3, "") ?: "",
            groqApiKey = prefs.getString(KEY_GROQ_KEY, "") ?: "",
            deepgramApiKey = prefs.getString(KEY_DEEPGRAM_KEY, "") ?: "",
            livekitUrl = prefs.getString(KEY_LIVEKIT_URL, "") ?: "",
            kokoroTtsUrl = prefs.getString(KEY_KOKORO_TTS_URL, "") ?: "",
            geminiVoiceName = prefs.getString(KEY_GEMINI_VOICE, defaults.geminiVoiceName)
                ?.takeIf { it.isNotBlank() } ?: defaults.geminiVoiceName,
            speakGreetingOnAutoPickup = prefs.getBoolean(
                KEY_SPEAK_GREETING,
                defaults.speakGreetingOnAutoPickup,
            ),
            aiAudioMode = AiAudioMode.fromName(
                prefs.getString(KEY_AUDIO_MODE, defaults.aiAudioMode.name),
            ),
            muteAiOnOwnerPhone = prefs.getBoolean(KEY_MUTE_AI_ON_OWNER, defaults.muteAiOnOwnerPhone),
            voipBridgeWsUrl = prefs.getString(KEY_VOIP_BRIDGE_URL, "") ?: "",
            aiForwardNumber = prefs.getString(KEY_AI_FORWARD_NUMBER, "") ?: "",
            autoSpamGuardEnabled = prefs.getBoolean(KEY_AUTO_SPAM_GUARD, defaults.autoSpamGuardEnabled),
            autoExtractReminders = prefs.getBoolean(KEY_AUTO_REMINDERS, defaults.autoExtractReminders),
        )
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
            .putString(KEY_GROQ_KEY, value.groqApiKey.trim())
            .putString(KEY_DEEPGRAM_KEY, value.deepgramApiKey.trim())
            .putString(KEY_LIVEKIT_URL, value.livekitUrl.trim())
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
        private const val KEY_GROQ_KEY = "groq_api_key"
        private const val KEY_DEEPGRAM_KEY = "deepgram_api_key"
        private const val KEY_LIVEKIT_URL = "livekit_url"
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
