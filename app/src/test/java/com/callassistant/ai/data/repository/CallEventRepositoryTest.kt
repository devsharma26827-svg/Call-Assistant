package com.callassistant.ai.data.repository

import com.callassistant.ai.data.model.CallDirection
import com.callassistant.ai.data.model.CallScreeningEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CallEventRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `recordEvent prepends newest event, enforces max cap, and persists across instances`() {
        val storageFile = tempFolder.newFile("events.json")
        val repo1 = CallEventRepository(storageFile = storageFile, maxEvents = 3)

        repeat(4) { index ->
            repo1.recordEvent(
                CallScreeningEvent(
                    id = "id-$index",
                    phoneNumber = "+1555000000$index",
                    contactName = if (index % 2 == 0) "Caller $index" else null,
                    direction = CallDirection.INCOMING,
                    presentationLabel = "Allowed",
                    verificationStatus = "Not Verified",
                    screeningAction = "Allowed (Phase 1 Monitor)",
                    securityStatus = "OK — No Security Error",
                    timestampMillis = 1000L + index
                )
            )
        }

        val current = repo1.events.value
        assertEquals(3, current.size)
        assertEquals("id-3", current.first().id)
        assertEquals("id-1", current.last().id)

        val repo2 = CallEventRepository(storageFile = storageFile, maxEvents = 3)
        assertEquals(current, repo2.events.value)

        repo2.clearEvents()
        assertTrue(repo2.events.value.isEmpty())
    }
}
