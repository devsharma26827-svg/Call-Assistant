package com.callassistant.ai.data.repository

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/**
 * Local JSON repository of caller numbers blocked by the user from long-press menus.
 * Enforced live during incoming screening in AssistantCallScreeningService.
 */
class BlockedNumbersRepository(
    private val storageFile: File,
) {
    private val lock = Any()
    private val _blockedNumbers = MutableStateFlow(loadFromDisk())
    val blockedNumbers: StateFlow<List<String>> = _blockedNumbers.asStateFlow()

    fun isBlocked(phoneNumber: String?): Boolean {
        val target = normalizeKey(phoneNumber) ?: return false
        return _blockedNumbers.value.any { normalizeKey(it) == target }
    }

    fun blockNumber(phoneNumber: String) {
        val cleaned = phoneNumber.trim()
        val key = normalizeKey(cleaned) ?: return
        synchronized(lock) {
            if (_blockedNumbers.value.any { normalizeKey(it) == key }) return
            val updated = listOf(cleaned) + _blockedNumbers.value
            writeToDisk(updated)
            _blockedNumbers.value = updated
        }
    }

    fun unblockNumber(phoneNumber: String) {
        val key = normalizeKey(phoneNumber) ?: return
        synchronized(lock) {
            val updated = _blockedNumbers.value.filterNot { normalizeKey(it) == key }
            writeToDisk(updated)
            _blockedNumbers.value = updated
        }
    }

    fun toggleBlock(phoneNumber: String): Boolean {
        return if (isBlocked(phoneNumber)) {
            unblockNumber(phoneNumber)
            false
        } else {
            blockNumber(phoneNumber)
            true
        }
    }

    private fun loadFromDisk(): List<String> {
        if (!storageFile.exists()) return emptyList()
        return runCatching {
            val raw = storageFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun writeToDisk(items: List<String>) {
        storageFile.parentFile?.mkdirs()
        val array = JSONArray(items)
        storageFile.writeText(array.toString(), Charsets.UTF_8)
    }

    companion object {
        fun normalizeKey(phoneNumber: String?): String? {
            if (phoneNumber.isNullOrBlank()) return null
            val digits = phoneNumber.filter { it.isDigit() }
            if (digits.isEmpty()) return null
            return if (digits.length > 10) digits.takeLast(10) else digits
        }
    }
}
