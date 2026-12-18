package com.callassistant.voicecore

import org.junit.Assert.assertEquals
import org.junit.Test

class StreamingClauseAccumulatorTest {
    @Test
    fun `emits natural clauses on punctuation boundaries without buffering whole reply`() {
        val emitted = mutableListOf<String>()
        val acc = StreamingClauseAccumulator { clause -> emitted.add(clause) }

        acc.appendDelta("Hello ji, ")
        assertEquals(0, emitted.size)

        acc.appendDelta("main Dev Sharma ki assistant bol rahi hoon. ")
        assertEquals(listOf("Hello ji, main Dev Sharma ki assistant bol rahi hoon."), emitted)

        acc.appendDelta("Dr. Sharma ke baare mein ")
        assertEquals(1, emitted.size)
        acc.appendDelta("bataiye?")
        assertEquals(2, emitted.size)

        val full = acc.flushRemaining()
        assertEquals(2, emitted.size)
        assertEquals("Dr. Sharma ke baare mein bataiye?", emitted[1])
        assertEquals(
            "Hello ji, main Dev Sharma ki assistant bol rahi hoon. Dr. Sharma ke baare mein bataiye?",
            full,
        )
    }

    @Test
    fun `splits long Hinglish sentence on comma pause once past minimum threshold`() {
        val emitted = mutableListOf<String>()
        val acc = StreamingClauseAccumulator(minSentenceChars = 10, minCommaBreakChars = 24) { clause ->
            emitted.add(clause)
        }

        acc.appendDelta("Ji bilkul samajh gayi hoon, abhi Dev sir ko inform karti hoon.")
        val full = acc.flushRemaining()

        assertEquals(
            listOf("Ji bilkul samajh gayi hoon,", "abhi Dev sir ko inform karti hoon."),
            emitted,
        )
        assertEquals("Ji bilkul samajh gayi hoon, abhi Dev sir ko inform karti hoon.", full)
    }
}
