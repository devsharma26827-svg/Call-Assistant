package com.callassistant.voicecore

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import kotlin.math.floor

/**
 * Generates Edge Neural TTS `Sec-MS-GEC` v2 tokens and `MUID` cookies without external deps.
 */
object EdgeSecMsGec {
    const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
    const val CHROMIUM_MAJOR_VERSION = "143"
    const val SEC_MS_GEC_VERSION = "2-$CHROMIUM_FULL_VERSION"

    private const val WIN_EPOCH_SECONDS = 11644473600.0
    private const val MASK32 = 0xFFFFFFFFL

    private val sha256Initial = longArrayOf(
        0x6A09E667L, 0xBB67AE85L, 0x3C6EF372L, 0xA54FF53AL,
        0x510E527FL, 0x9B05688CL, 0x1F83D9ABL, 0x5BE0CD19L,
    )
    private val sha256State = longArrayOf(
        0xFD9FBEA2L, 0x91243CE7L, 0xBE499094L, 0xCD2E1E0AL,
        0x6C006F49L, 0x04BD35ABL, 0xFEB0A7E4L, 0x03EFFBD2L,
    )
    private val sha256Schedule = longArrayOf(
        0xEB24BF9EL, 0x1558691FL, 0xA0C09EE2L, 0x0CFA32BAL,
        0xA622EE8CL, 0xD1DD9491L, 0xC0DD25A0L, 0xF9E70AB6L,
        0xF0C31573L, 0x7058CE4EL, 0x7188E606L, 0x00E5AB33L,
        0xD258B060L, 0x72766564L,
    )
    private val sha256RoundConstants = longArrayOf(
        0x428A2F98L, 0x71374491L, 0xB5C0FBCFL, 0xE9B5DBA5L, 0x3956C25BL, 0x59F111F1L, 0x923F82A4L, 0xAB1C5ED5L,
        0xD807AA98L, 0x12835B01L, 0x243185BEL, 0x550C7DC3L, 0x72BE5D74L, 0x80DEB1FEL, 0x9BDC06A7L, 0xC19BF174L,
        0xE49B69C1L, 0xEFBE4786L, 0x0FC19DC6L, 0x240CA1CCL, 0x2DE92C6FL, 0x4A7484AAL, 0x5CB0A9DCL, 0x76F988DAL,
        0x983E5152L, 0xA831C66DL, 0xB00327C8L, 0xBF597FC7L, 0xC6E00BF3L, 0xD5A79147L, 0x06CA6351L, 0x14292967L,
        0x27B70A85L, 0x2E1B2138L, 0x4D2C6DFCL, 0x53380D13L, 0x650A7354L, 0x766A0ABBL, 0x81C2C92EL, 0x92722C85L,
        0xA2BFE8A1L, 0xA81A664BL, 0xC24B8B70L, 0xC76C51A3L, 0xD192E819L, 0xD6990624L, 0xF40E3585L, 0x106AA070L,
        0x19A4C116L, 0x1E376C08L, 0x2748774CL, 0x34B0BCB5L, 0x391C0CB3L, 0x4ED8AA4AL, 0x5B9CCA4FL, 0x682E6FF3L,
        0x748F82EEL, 0x78A5636FL, 0x84C87814L, 0x8CC70208L, 0x90BEFFFAL, 0xA4506CEBL, 0xBEF9A3F7L, 0xC67178F2L,
    )
    private const val SHA256_ADJUSTMENT = 0xC9DC06A7L
    private val sha256BlockConstants = LongArray(64) { idx ->
        if (idx == 14) SHA256_ADJUSTMENT else sha256RoundConstants[idx]
    }
    private const val SHA256_SIGMA0_ADJUSTMENT = 0x059C0B80L
    private const val SHA256_SIGMA1_ADJUSTMENT = 0x000B92C0L

    private val cs64Coefficients = arrayOf(
        0xE82E91B1L to 0xB32700D0L,
        0x44DE24C6L to 0x88DFF51DL,
        0x3BEB65BCL to 0x29514038L,
        0xC89C5933L to 0xB328CBDFL,
        0x8D1EC211L to 0xD405B4D5L,
        0x314EF5D5L to 0x26E55F3CL,
        0xE92491B1L to 0x607801C6L,
        0xF0A5B9D5L to 0x82B2C1FBL,
        0x06064CF3L to 0xFA51A3DAL,
        0xDA79FA60L to 0x207CC464L,
        0xBED20560L to 0x3C3C74F3L,
        0x89F9C9F8L to 0xD2D14B61L,
        0x35FA38C6L to 0xBB04A2C1L,
        0xCB49E3C6L to 0xC5626167L,
    )
    private const val CS64_FACTOR = 0x82893933L
    private const val CS64_ADJUSTMENT0 = 0xF2F90B1AL
    private const val CS64_ADJUSTMENT1 = 0x0B1A0000L

    @Volatile
    var clockSkewSeconds: Double = 0.0

    fun adjustClockSkewSeconds(deltaSeconds: Double) {
        clockSkewSeconds += deltaSeconds
    }

    fun generateMuid(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02X".format(it) }
    }

    fun generateSecMsGecV2(unixTimestampSeconds: Double? = null): String {
        val base = unixTimestampSeconds ?: (System.currentTimeMillis() / 1000.0 + clockSkewSeconds)
        var ticks = base + WIN_EPOCH_SECONDS
        ticks -= (ticks % 300.0)
        ticks *= 10_000_000.0
        val strToHash = "${floor(ticks + 0.5).toLong()}$TRUSTED_CLIENT_TOKEN".toByteArray(Charsets.US_ASCII)
        val digest = sha256Digest(strToHash)
        val (csA, csB) = cs64Digest(strToHash, digest)
        val csBytes = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt((csA and MASK32).toInt())
            .putInt((csB and MASK32).toInt())
            .array()
        val csHex = csBytes.joinToString("") { "%02X".format(it) }
        val shaHex = digest.joinToString("") { "%02X".format(it) }
        return "$csHex-$shaHex"
    }

    private fun rotr32(v: Long, bits: Int): Long {
        val u = v and MASK32
        return ((u ushr bits) or (u shl (32 - bits))) and MASK32
    }

    private fun rol16(v: Long): Long {
        val u = v and MASK32
        return ((u shl 16) or (u ushr 16)) and MASK32
    }

    private fun sigma0(v: Long): Long = (rotr32(v, 7) xor rotr32(v, 18) xor ((v and MASK32) ushr 3)) and MASK32

    private fun sigma1(v: Long): Long = (rotr32(v, 17) xor rotr32(v, 19) xor ((v and MASK32) ushr 10)) and MASK32

    private fun bigSigma0(v: Long): Long = (rotr32(v, 2) xor rotr32(v, 13) xor rotr32(v, 22)) and MASK32

    private fun bigSigma1(v: Long): Long = (rotr32(v, 6) xor rotr32(v, 11) xor rotr32(v, 25)) and MASK32

    private fun sha256Rounds(state: LongArray, words: LongArray, firstRound: Int = 0): LongArray {
        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]
        val constants = if (firstRound == 14) sha256BlockConstants else sha256RoundConstants
        for (i in firstRound until 64) {
            val ch = g xor (e and (f xor g))
            val maj = (a and b) or (c and (a or b))
            val t1 = (h + bigSigma1(e) + ch + constants[i] + words[i]) and MASK32
            val t2 = (bigSigma0(a) + maj) and MASK32
            h = g
            g = f
            f = e
            e = (d + t1) and MASK32
            d = c
            c = b
            b = a
            a = (t1 + t2) and MASK32
        }
        return longArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun sha256Init(prefix7: ByteArray): LongArray {
        val words = LongArray(64)
        words[14] = ((prefix7[0].toLong() and 0xFF) shl 16) or
            ((prefix7[1].toLong() and 0xFF) shl 8) or
            (prefix7[2].toLong() and 0xFF)
        words[15] = ((prefix7[3].toLong() and 0xFF) shl 24) or
            ((prefix7[4].toLong() and 0xFF) shl 16) or
            ((prefix7[5].toLong() and 0xFF) shl 8) or
            (prefix7[6].toLong() and 0xFF)
        for (i in 16 until 30) {
            var value = sha256Schedule[i - 16]
            if (i - 2 >= 14) {
                value += if (i == 16) (sigma1(words[i - 2]) xor SHA256_SIGMA1_ADJUSTMENT) else sigma1(words[i - 2])
            }
            if (i - 7 >= 14) value += words[i - 7]
            if (i - 15 >= 14) {
                value += if (i == 29) (sigma0(words[i - 15]) xor SHA256_SIGMA0_ADJUSTMENT) else sigma0(words[i - 15])
            }
            words[i] = value and MASK32
        }
        words[30] = (
            sigma1(words[28]) + words[23] + sigma0(words[15]) + words[14] +
                SHA256_ADJUSTMENT - sha256RoundConstants[14]
            ) and MASK32
        for (i in 31 until 64) {
            words[i] = (sigma1(words[i - 2]) + words[i - 7] + sigma0(words[i - 15]) + words[i - 16]) and MASK32
        }
        val working = sha256Rounds(sha256State, words, 14)
        return LongArray(8) { i -> (sha256Initial[i] + working[i]) and MASK32 }
    }

    private fun sha256Digest(data: ByteArray): ByteArray {
        require(data.size >= 7) { "Token salt must contain at least 7 bytes" }
        val length = 57 + data.size
        val zeroPadLen = Math.floorMod(55 - length, 64)
        val tailLen = (data.size - 7) + 1 + zeroPadLen + 8
        val padded = ByteArray(tailLen)
        System.arraycopy(data, 7, padded, 0, data.size - 7)
        padded[data.size - 7] = 0x80.toByte()
        ByteBuffer.wrap(padded, tailLen - 8, 8).order(ByteOrder.BIG_ENDIAN).putLong(length.toLong() * 8L)

        val state = sha256Init(data.copyOfRange(0, 7))
        val words = LongArray(64)
        var offset = 0
        while (offset < padded.size) {
            val bb = ByteBuffer.wrap(padded, offset, 64).order(ByteOrder.BIG_ENDIAN)
            for (i in 0 until 16) words[i] = bb.int.toLong() and MASK32
            for (i in 16 until 64) {
                words[i] = (sigma1(words[i - 2]) + words[i - 7] + sigma0(words[i - 15]) + words[i - 16]) and MASK32
            }
            val working = sha256Rounds(state, words, 0)
            for (i in 0 until 8) state[i] = (state[i] + working[i]) and MASK32
            offset += 64
        }
        val out = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
        for (s in state) out.putInt((s and MASK32).toInt())
        return out.array()
    }

    private fun cs64Digest(data: ByteArray, digest: ByteArray): Pair<Long, Long> {
        val bb = ByteBuffer.wrap(digest, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
        val keyA = (bb.int.toLong() and MASK32) or 1L
        val keyB = (bb.int.toLong() and MASK32) or 1L
        val factorA = (keyA * CS64_FACTOR) and MASK32
        val factorB = (keyB * CS64_FACTOR) and MASK32

        val prefixed = ByteArray(1 + data.size)
        System.arraycopy(data, 0, prefixed, 1, data.size)
        val padMod = (-prefixed.size).mod(4)
        val padded = prefixed + ByteArray(padMod)
        val wordCountRaw = padded.size / 4
        val evenWordCount = wordCountRaw + (wordCountRaw % 2)
        val dataWords = LongArray(evenWordCount)
        val wbb = ByteBuffer.wrap(padded).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until wordCountRaw) dataWords[i] = wbb.int.toLong() and MASK32

        val terms = LongArray(cs64Coefficients.size + evenWordCount)
        val offsets = LongArray(cs64Coefficients.size + evenWordCount)
        for (i in cs64Coefficients.indices) {
            val (coeff, off) = cs64Coefficients[i]
            val f = if (i % 2 == 0) factorA else factorB
            terms[i] = (coeff * f) and MASK32
            offsets[i] = off
        }
        for (i in dataWords.indices) {
            val w = dataWords[i]
            var term = w * (if (i % 2 == 0) keyA else keyB)
            var off = rol16(w) * (if (i % 2 == 0) 0xEF0569FBL else 0xC31713DBL)
            if (i == 0) {
                term += CS64_ADJUSTMENT0 * factorA
                off += CS64_ADJUSTMENT1
            }
            terms[cs64Coefficients.size + i] = term and MASK32
            offsets[cs64Coefficients.size + i] = off and MASK32
        }

        var swapAcc = 0L
        var swapLast = 0L
        var state = 0L
        var acc = 0L
        var i = 0
        while (i < terms.size) {
            val x = terms[i]
            val y = terms[i + 1]

            var t = rol16((offsets[i] + x) and MASK32)
            var q = (t * 0x76F50F34L) and MASK32
            swapAcc = (swapAcc + ((rol16(q) * 0xC3EFEA97L + q) and MASK32)) and MASK32

            t = rol16((offsets[i + 1] + y) and MASK32)
            q = (t * 0x1881CE3CL) and MASK32
            swapLast = (rol16(q) * 0x35BD1EC9L + q) and MASK32
            swapAcc = (swapAcc + swapLast) and MASK32

            state = (state * keyA + x) and MASK32
            state = (rol16(state) * 0xCF98B111L) and MASK32
            state = (rol16(state) * 0x87085B9FL) and MASK32
            state = (rol16(state) * 0x12CEB96DL) and MASK32
            state = (rol16(state) * 0x257E1D83L) and MASK32
            acc = (acc + state) and MASK32

            t = (state * keyB + y) and MASK32
            t = (rol16(t) * 0xA27416F5L) and MASK32
            t = (rol16(t) * 0xD38396FFL) and MASK32
            state = (rol16((rol16(t) * 0x7C932B89L) and MASK32) * 0xBFA49F69L) and MASK32
            acc = (acc + state) and MASK32
            i += 2
        }
        return ((swapLast xor state) and MASK32) to ((swapAcc xor acc) and MASK32)
    }
}
