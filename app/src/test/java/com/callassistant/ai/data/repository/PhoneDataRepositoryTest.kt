package com.callassistant.ai.data.repository

import com.callassistant.ai.data.model.CallHistoryEntry
import com.callassistant.ai.data.model.CallHistoryType
import com.callassistant.ai.data.model.PhoneContactEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneDataRepositoryTest {

    private val contacts = listOf(
        PhoneContactEntry(1L, 101L, "k1", "Kushagar Bhai", "+91 88520 29831", "8852029831", null, "Google"),
        PhoneContactEntry(2L, 102L, "k2", "Soniya Mosi New", "+917877193040", "7877193040", null, "Google"),
        PhoneContactEntry(3L, 103L, "k3", "Aarav Office", "9876543210", "9876543210", null, "SIM")
    )

    private val history = listOf(
        CallHistoryEntry(10L, "+918852029831", "Kushagar Bhai", CallHistoryType.INCOMING, 2000L, 45L),
        CallHistoryEntry(11L, "+917877193040", "Soniya Mosi New", CallHistoryType.MISSED, 3000L, 0L),
        CallHistoryEntry(12L, "9876543210", null, CallHistoryType.OUTGOING, 1000L, 12L)
    )

    @Test
    fun `filterContacts matches by name and digits`() {
        assertEquals(listOf(contacts[0]), PhoneDataRepository.filterContacts(contacts, "kush"))
        assertEquals(listOf(contacts[1]), PhoneDataRepository.filterContacts(contacts, "78771"))
        assertEquals(contacts, PhoneDataRepository.filterContacts(contacts, "  "))
    }

    @Test
    fun `filterCallHistory filters by missedOnly and query`() {
        val missed = PhoneDataRepository.filterCallHistory(history, "", missedOnly = true)
        assertEquals(listOf(history[1]), missed)

        val queryMatch = PhoneDataRepository.filterCallHistory(history, "98765", missedOnly = false)
        assertEquals(listOf(history[2]), queryMatch)
    }

    @Test
    fun `searchKeypadMatches predicts contacts by partial digits and T9 name starting at 2 digits`() {
        assertTrue(PhoneDataRepository.searchKeypadMatches(contacts, "8").isEmpty())
        assertEquals(listOf(contacts[0]), PhoneDataRepository.searchKeypadMatches(contacts, "88"))
        // T9: "KUS" -> 5-8-7
        assertEquals(listOf(contacts[0]), PhoneDataRepository.searchKeypadMatches(contacts, "587"))
        // T9: "SON" -> 7-6-6
        assertEquals(listOf(contacts[1]), PhoneDataRepository.searchKeypadMatches(contacts, "766"))
    }

    @Test
    fun `findContactByNumber normalizes country prefixes`() {
        assertEquals(contacts[0], PhoneDataRepository.findContactByNumber(contacts, "8852029831"))
        assertNull(PhoneDataRepository.findContactByNumber(contacts, "1112223334"))
    }

    @Test
    fun `enrichHistoryWithContacts updates stale call log cachedName from live contacts`() {
        val staleHistory = listOf(
            CallHistoryEntry(10L, "+918852029831", "Old Name", CallHistoryType.INCOMING, 2000L, 45L),
            CallHistoryEntry(11L, "9999900000", null, CallHistoryType.MISSED, 1000L, 0L)
        )
        val enriched = PhoneDataRepository.enrichHistoryWithContacts(staleHistory, contacts)
        assertEquals("Kushagar Bhai", enriched[0].cachedName)
        assertNull(enriched[1].cachedName)
    }
}
