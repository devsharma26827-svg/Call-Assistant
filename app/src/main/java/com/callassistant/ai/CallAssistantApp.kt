package com.callassistant.ai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.callassistant.ai.data.repository.AssistantConfigRepository
import com.callassistant.ai.data.repository.BlockedNumbersRepository
import com.callassistant.ai.data.repository.CallEventRepository
import com.callassistant.ai.data.repository.CallSummaryRepository
import com.callassistant.ai.shizuku.ShizukuCallAudioManager
import com.callassistant.ai.voice.GeminiLlmClient
import com.callassistant.ai.voice.LlmRouter
import com.callassistant.ai.voice.VoiceAssistantEngine
import com.callassistant.voicecore.GeminiKeyRotator
import com.callassistant.voicecore.KokoroTtsClient
import com.callassistant.voicecore.MultiKeyGeminiClient
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class CallAssistantApp : Application() {

    lateinit var callEventRepository: CallEventRepository
        private set

    lateinit var callSummaryRepository: CallSummaryRepository
        private set

    lateinit var blockedNumbersRepository: BlockedNumbersRepository
        private set

    lateinit var assistantConfigRepository: AssistantConfigRepository
        private set

    lateinit var geminiKeyRotator: GeminiKeyRotator
        private set

    lateinit var kokoroTtsClient: KokoroTtsClient
        private set

    lateinit var llmRouter: LlmRouter
        private set

    lateinit var shizukuCallAudioManager: ShizukuCallAudioManager
        private set

    lateinit var voiceAssistantEngine: VoiceAssistantEngine
        private set

    private val appIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.callassistant.ai.voice.CallDiagLogger.init(this)
        callEventRepository = CallEventRepository(
            storageFile = File(filesDir, "call_screening_events.json")
        )
        callSummaryRepository = CallSummaryRepository(
            storageFile = File(filesDir, "call_summary_notes.json")
        )
        blockedNumbersRepository = BlockedNumbersRepository(
            storageFile = File(filesDir, "blocked_numbers.json")
        )
        assistantConfigRepository = AssistantConfigRepository(this)
        geminiKeyRotator = GeminiKeyRotator()
        kokoroTtsClient = KokoroTtsClient()
        llmRouter = LlmRouter(
            geminiClient = GeminiLlmClient(
                multiKeyClient = MultiKeyGeminiClient(rotator = geminiKeyRotator)
            )
        )
        shizukuCallAudioManager = ShizukuCallAudioManager(
            context = this,
            scope = appIoScope,
        )
        voiceAssistantEngine = VoiceAssistantEngine(
            context = this,
            configRepository = assistantConfigRepository,
            summaryRepository = callSummaryRepository,
            llmRouter = llmRouter,
            kokoroTtsClient = kokoroTtsClient,
            shizukuAudioManager = shizukuCallAudioManager,
            geminiTtsClient = com.callassistant.voicecore.GeminiTtsClient(
                rotator = GeminiKeyRotator(cooldownMillis = 30_000L),
                cooldownMillis = 30_000L,
            ),
        )
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val screeningChannel = NotificationChannel(
            CHANNEL_CALL_SCREENING,
            getString(R.string.channel_screening_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_screening_desc)
        }

        val inCallChannel = NotificationChannel(
            CHANNEL_IN_CALL,
            getString(R.string.channel_incall_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_incall_desc)
            setSound(null, null)
            enableVibration(false)
        }

        val inCallFallbackChannel = NotificationChannel(
            CHANNEL_IN_CALL_FALLBACK,
            "Incoming Call Fallback",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Fallback heads-up call notification if full-screen UI cannot launch"
            setSound(null, null)
        }

        manager.deleteNotificationChannel("incoming_calls_channel")
        manager.createNotificationChannel(screeningChannel)
        manager.createNotificationChannel(inCallChannel)
        manager.createNotificationChannel(inCallFallbackChannel)
    }

    companion object {
        const val CHANNEL_CALL_SCREENING = "call_screening_alerts"
        const val CHANNEL_IN_CALL = "incoming_calls_status"
        const val CHANNEL_IN_CALL_FALLBACK = "incoming_calls_fallback"
    }
}
