package com.callassistant.ai.data.repository

import com.callassistant.ai.data.model.CallSummaryNote
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallSummaryRepositoryTest {
    @Test
    fun `persists and reloads note with date time and duration seconds`() {
        val tempDir = Files.createTempDirectory("call_summary_test").toFile()
        val file = File(tempDir, "notes.json")
        try {
            val repo = CallSummaryRepository(file)
            val note = CallSummaryNote(
                id = "note-1",
                callerName = "Aman Verma",
                phoneNumber = "+919876543210",
                dateText = "12 Dec 2026",
                timeText = "10:30:45 PM",
                durationSeconds = 42L,
                timestampMillis = 1797094845000L,
                conciseSummary = "Aman called about project delivery tomorrow at 11 AM.",
                highlights = listOf("Project delivery", "11 AM tomorrow"),
                transcript = listOf("Caller: Bhai kal 11 baje delivery hai", "AI: Note kar liya, boss ko bata dungi."),
                llmProviderUsed = "Offline Assistant",
                wasAutoPickedUp = true,
                actionReminders = listOf("Follow up on project delivery tomorrow 11 AM"),
                spamRiskLabel = "Normal",
                audioTransportUsed = "VoIP Bridge (Silent)",
                whisperInstructions = listOf("Unse poocho kab free hain"),
            )
            repo.saveNote(note)

            val reloaded = CallSummaryRepository(file)
            val list = reloaded.notes.value
            assertEquals(1, list.size)
            val restored = list.first()
            assertEquals("12 Dec 2026", restored.dateText)
            assertEquals("10:30:45 PM", restored.timeText)
            assertEquals(42L, restored.durationSeconds)
            assertEquals("42s", restored.durationLabel())
            assertEquals("Aman Verma", restored.displayCaller())
            assertTrue(restored.wasAutoPickedUp)
            assertEquals(2, restored.highlights.size)
            assertEquals(2, restored.transcript.size)
            assertEquals(1, restored.actionReminders.size)
            assertEquals("VoIP Bridge (Silent)", restored.audioTransportUsed)
            assertEquals(listOf("Unse poocho kab free hain"), restored.whisperInstructions)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `sorts newest first and deletes cleanly`() {
        val tempDir = Files.createTempDirectory("call_summary_order").toFile()
        val file = File(tempDir, "notes.json")
        try {
            val repo = CallSummaryRepository(file)
            repo.saveNote(
                CallSummaryNote(
                    id = "old",
                    callerName = "",
                    phoneNumber = "1111",
                    dateText = "12 Dec 2026",
                    timeText = "09:00:00 AM",
                    durationSeconds = 12L,
                    timestampMillis = 1000L,
                    conciseSummary = "Old call",
                ),
            )
            repo.saveNote(
                CallSummaryNote(
                    id = "new",
                    callerName = "Boss",
                    phoneNumber = "2222",
                    dateText = "12 Dec 2026",
                    timeText = "09:15:00 AM",
                    durationSeconds = 28L,
                    timestampMillis = 2000L,
                    conciseSummary = "New call",
                ),
            )

            assertEquals(listOf("new", "old"), repo.notes.value.map { it.id })
            repo.deleteNote("old")
            assertEquals(listOf("new"), repo.notes.value.map { it.id })
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
