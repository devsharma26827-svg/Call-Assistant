package com.callassistant.ai.data.repository

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockedNumbersRepositoryTest {
    @Test
    fun `blocks unblocks and matches normalized national and international numbers`() {
        val tempDir = Files.createTempDirectory("blocked_test").toFile()
        val file = File(tempDir, "blocked.json")
        try {
            val repo = BlockedNumbersRepository(file)
            repo.blockNumber("+91 98765-43210")

            assertTrue(repo.isBlocked("9876543210"))
            assertTrue(repo.isBlocked("09876543210"))
            assertFalse(repo.isBlocked("9999999999"))

            val reloaded = BlockedNumbersRepository(file)
            assertTrue(reloaded.isBlocked("+919876543210"))

            reloaded.unblockNumber("9876543210")
            assertFalse(reloaded.isBlocked("+919876543210"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
