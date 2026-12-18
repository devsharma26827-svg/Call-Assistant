package com.callassistant.voicecore

/**
 * Splits streamed LLM token deltas into natural spoken clauses so TTS synthesis starts
 * on clause 1 while the rest of the reply is still generating.
 */
class StreamingClauseAccumulator(
    private val minSentenceChars: Int = 10,
    private val minCommaBreakChars: Int = 34,
    private val onClauseReady: (String) -> Unit,
) {
    private val buffer = StringBuilder()
    private val allEmitted = StringBuilder()

    fun appendDelta(delta: String) {
        if (delta.isEmpty()) return
        buffer.append(delta)
        drainReadyClauses()
    }

    fun flushRemaining(): String {
        val tail = buffer.toString().trim()
        buffer.clear()
        if (tail.isNotEmpty()) {
            emitClause(tail)
        }
        return allEmitted.toString().trim()
    }

    private fun drainReadyClauses() {
        while (true) {
            val current = buffer.toString()
            val breakIdx = findSplitIndex(current)
            if (breakIdx < 0) return
            val piece = current.substring(0, breakIdx + 1).trim()
            val rest = current.substring(breakIdx + 1).trimStart()
            buffer.clear()
            buffer.append(rest)
            if (piece.isNotEmpty()) {
                emitClause(piece)
            }
        }
    }

    private fun findSplitIndex(text: String): Int {
        for (i in text.indices) {
            val ch = text[i]
            val atEnd = i + 1 >= text.length
            val nextIsSpace = !atEnd && text[i + 1].isWhitespace()
            if (i + 1 >= minSentenceChars) {
                if (ch == '?' || ch == '!' || ch == '।' || ch == '\n') {
                    if (atEnd || nextIsSpace) return i
                } else if ((ch == '.' || ch == ';') && nextIsSpace) {
                    return i
                }
            }
            if (i + 1 >= minCommaBreakChars && (ch == ',' || ch == '—' || ch == '-') && nextIsSpace) {
                return i
            }
        }
        return -1
    }

    private fun emitClause(clause: String) {
        if (allEmitted.isNotEmpty()) {
            allEmitted.append(' ')
        }
        allEmitted.append(clause)
        onClauseReady(clause)
    }
}
