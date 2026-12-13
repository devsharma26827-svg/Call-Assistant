package com.callassistant.ai.data.repository

import com.callassistant.ai.data.model.CallSummaryNote
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON-backed repository storing Phase 3 call summary notes with exact date,
 * time, duration in seconds, highlights, and transcripts.
 */
class CallSummaryRepository(
    private val storageFile: File,
    private val maxStoredNotes: Int = 200,
) {
    private val lock = Any()
    private val _notes = MutableStateFlow(loadFromDisk())
    val notes: StateFlow<List<CallSummaryNote>> = _notes.asStateFlow()

    fun saveNote(note: CallSummaryNote) {
        synchronized(lock) {
            val current = _notes.value.filterNot { it.id == note.id }
            val updated = (listOf(note) + current)
                .sortedByDescending { it.timestampMillis }
                .take(maxStoredNotes)
            writeToDisk(updated)
            _notes.value = updated
        }
    }

    fun deleteNote(id: String) {
        synchronized(lock) {
            val removed = _notes.value.firstOrNull { it.id == id }
            removed?.recordingFilePath?.takeIf { it.isNotBlank() }?.let { path ->
                runCatching { File(path).delete() }
            }
            val updated = _notes.value.filterNot { it.id == id }
            writeToDisk(updated)
            _notes.value = updated
        }
    }

    fun clearAll() {
        synchronized(lock) {
            _notes.value.forEach { note ->
                note.recordingFilePath.takeIf { it.isNotBlank() }?.let { path ->
                    runCatching { File(path).delete() }
                }
            }
            writeToDisk(emptyList())
            _notes.value = emptyList()
        }
    }

    fun reload() {
        synchronized(lock) {
            _notes.value = loadFromDisk()
        }
    }

    private fun loadFromDisk(): List<CallSummaryNote> {
        if (!storageFile.exists()) return emptyList()
        return runCatching {
            val raw = storageFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(parseNote(obj))
                }
            }.sortedByDescending { it.timestampMillis }
        }.getOrElse { emptyList() }
    }

    private fun writeToDisk(list: List<CallSummaryNote>) {
        storageFile.parentFile?.mkdirs()
        val array = JSONArray()
        list.forEach { note ->
            val obj = JSONObject().apply {
                put("id", note.id)
                put("callerName", note.callerName)
                put("phoneNumber", note.phoneNumber)
                put("dateText", note.dateText)
                put("timeText", note.timeText)
                put("durationSeconds", note.durationSeconds)
                put("timestampMillis", note.timestampMillis)
                put("conciseSummary", note.conciseSummary)
                put("highlights", JSONArray(note.highlights))
                put("transcript", JSONArray(note.transcript))
                put("llmProviderUsed", note.llmProviderUsed)
                put("wasAutoPickedUp", note.wasAutoPickedUp)
                put("actionReminders", JSONArray(note.actionReminders))
                put("spamRiskLabel", note.spamRiskLabel)
                put("audioTransportUsed", note.audioTransportUsed)
                put("whisperInstructions", JSONArray(note.whisperInstructions))
                put("recordingFilePath", note.recordingFilePath)
            }
            array.put(obj)
        }
        val tmpFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
        tmpFile.writeText(array.toString(), Charsets.UTF_8)
        if (storageFile.exists()) {
            storageFile.delete()
        }
        if (!tmpFile.renameTo(storageFile)) {
            storageFile.writeText(array.toString(), Charsets.UTF_8)
            tmpFile.delete()
        }
    }

    private fun parseNote(obj: JSONObject): CallSummaryNote {
        val highlightsJson = obj.optJSONArray("highlights")
        val highlights = if (highlightsJson != null) {
            List(highlightsJson.length()) { idx -> highlightsJson.optString(idx) }.filter { it.isNotBlank() }
        } else {
            emptyList()
        }
        val transcriptJson = obj.optJSONArray("transcript")
        val transcript = if (transcriptJson != null) {
            List(transcriptJson.length()) { idx -> transcriptJson.optString(idx) }.filter { it.isNotBlank() }
        } else {
            emptyList()
        }
        val remindersJson = obj.optJSONArray("actionReminders")
        val reminders = if (remindersJson != null) {
            List(remindersJson.length()) { idx -> remindersJson.optString(idx) }.filter { it.isNotBlank() }
        } else {
            emptyList()
        }
        val whispersJson = obj.optJSONArray("whisperInstructions")
        val whispers = if (whispersJson != null) {
            List(whispersJson.length()) { idx -> whispersJson.optString(idx) }.filter { it.isNotBlank() }
        } else {
            emptyList()
        }
        val ts = obj.optLong("timestampMillis", System.currentTimeMillis())
        val (fallbackDate, fallbackTime) = formatDateAndTime(ts)
        return CallSummaryNote(
            id = obj.optString("id", ts.toString()),
            callerName = obj.optString("callerName", ""),
            phoneNumber = obj.optString("phoneNumber", ""),
            dateText = obj.optString("dateText", fallbackDate).ifBlank { fallbackDate },
            timeText = obj.optString("timeText", fallbackTime).ifBlank { fallbackTime },
            durationSeconds = obj.optLong("durationSeconds", 0L).coerceAtLeast(0L),
            timestampMillis = ts,
            conciseSummary = obj.optString("conciseSummary", ""),
            highlights = highlights,
            transcript = transcript,
            llmProviderUsed = obj.optString("llmProviderUsed", "Offline Assistant"),
            wasAutoPickedUp = obj.optBoolean("wasAutoPickedUp", true),
            actionReminders = reminders,
            spamRiskLabel = obj.optString("spamRiskLabel", "Normal"),
            audioTransportUsed = obj.optString("audioTransportUsed", "Private (No Speaker)"),
            whisperInstructions = whispers,
            recordingFilePath = obj.optString("recordingFilePath", ""),
        )
    }

    companion object {
        fun formatDateAndTime(timestampMillis: Long): Pair<String, String> {
            val date = Date(timestampMillis)
            val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
            val timeFmt = SimpleDateFormat("hh:mm:ss a", Locale.US)
            return dateFmt.format(date) to timeFmt.format(date)
        }

        fun normalizePhoneDigits(phone: String?): String {
            val digits = phone.orEmpty().filter { it.isDigit() }
            return if (digits.length > 10) digits.takeLast(10) else digits
        }

        fun findMatchingNote(
            phoneNumber: String,
            callStartMillis: Long,
            durationSeconds: Long,
            notes: List<CallSummaryNote>,
        ): CallSummaryNote? {
            val targetDigits = normalizePhoneDigits(phoneNumber)
            val expectedEndMillis = callStartMillis + (durationSeconds.coerceAtLeast(0L) * 1000L)
            return notes
                .filter { note ->
                    val noteDigits = normalizePhoneDigits(note.phoneNumber)
                    val sameNumber = (targetDigits.isNotEmpty() && noteDigits == targetDigits) ||
                        (phoneNumber.isNotBlank() && note.phoneNumber == phoneNumber)
                    if (!sameNumber) return@filter false
                    val windowStart = callStartMillis - 20_000L
                    val windowEnd = expectedEndMillis + 120_000L
                    note.timestampMillis in windowStart..windowEnd
                }
                .minByOrNull { kotlin.math.abs(it.timestampMillis - expectedEndMillis) }
        }
    }
}
