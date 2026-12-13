package com.callassistant.ai.data.repository

import com.callassistant.ai.data.model.CallDirection
import com.callassistant.ai.data.model.CallScreeningEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class CallEventRepository(
    private val storageFile: File?,
    private val maxEvents: Int = DEFAULT_MAX_EVENTS
) {
    private val lock = Any()
    private val _events = MutableStateFlow<List<CallScreeningEvent>>(emptyList())
    val events: StateFlow<List<CallScreeningEvent>> = _events.asStateFlow()

    init {
        loadFromDisk()
    }

    fun recordEvent(event: CallScreeningEvent) {
        synchronized(lock) {
            val updated = (listOf(event) + _events.value).take(maxEvents)
            _events.value = updated
            saveToDisk(updated)
        }
    }

    fun clearEvents() {
        synchronized(lock) {
            _events.value = emptyList()
            storageFile?.let { file ->
                if (file.exists()) {
                    file.delete()
                }
            }
        }
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        synchronized(lock) {
            runCatching {
                val raw = file.readText()
                if (raw.isBlank()) return
                val array = JSONArray(raw)
                val parsed = buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        add(obj.toEvent())
                    }
                }.take(maxEvents)
                _events.value = parsed
            }
        }
    }

    private fun saveToDisk(list: List<CallScreeningEvent>) {
        val file = storageFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val array = JSONArray()
            list.forEach { array.put(it.toJson()) }
            file.writeText(array.toString())
        }
    }

    private fun CallScreeningEvent.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("phoneNumber", phoneNumber)
        put("contactName", contactName ?: JSONObject.NULL)
        put("direction", direction.name)
        put("presentationLabel", presentationLabel)
        put("verificationStatus", verificationStatus)
        put("screeningAction", screeningAction)
        put("securityStatus", securityStatus)
        put("timestampMillis", timestampMillis)
    }

    private fun JSONObject.toEvent(): CallScreeningEvent {
        val rawName = opt("contactName")
        val resolvedName = if (rawName == null || rawName == JSONObject.NULL) null else rawName.toString()
        val dir = runCatching { CallDirection.valueOf(optString("direction", "UNKNOWN")) }
            .getOrDefault(CallDirection.UNKNOWN)
        return CallScreeningEvent(
            id = optString("id"),
            phoneNumber = optString("phoneNumber"),
            contactName = resolvedName,
            direction = dir,
            presentationLabel = optString("presentationLabel", "Unknown"),
            verificationStatus = optString("verificationStatus", "Unknown"),
            screeningAction = optString("screeningAction", "Allowed"),
            securityStatus = optString("securityStatus", "OK"),
            timestampMillis = optLong("timestampMillis", 0L)
        )
    }

    companion object {
        const val DEFAULT_MAX_EVENTS = 100
    }
}
