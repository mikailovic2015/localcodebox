package com.localcodebox.app.server

import com.localcodebox.app.domain.SafeFiles
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class SafeFilesTest {
    @Test fun blocksTraversalAndAllowsUnicodeNames() {
        val root = Files.createTempDirectory("box-root").toFile(); val child = java.io.File(root, "данные.txt").apply { writeText("ok") }
        assertEquals(child.canonicalFile, SafeFiles.resolve(root, "данные.txt"))
        assertNull(SafeFiles.resolve(root, "../outside"))
        assertNull(SafeFiles.resolve(root, "%2e%2e/outside"))
        val outside = Files.createTempFile("outside", ".txt").toFile()
        val link = java.io.File(root, "link"); runCatching { Files.createSymbolicLink(link.toPath(), outside.toPath()) }
        if (link.exists()) assertNull(SafeFiles.resolve(root, "link"))
    }
    @Test fun parsesRanges() {
        assertEquals(3L, SafeFiles.parseRange("bytes=2-4", 10)?.length)
        assertEquals(3L, SafeFiles.parseRange("bytes=-3", 10)?.start)
        assertEquals(9L, SafeFiles.parseRange("bytes=5-", 10)?.end)
        assertThrows(IllegalArgumentException::class.java) { SafeFiles.parseRange("bytes=20-30", 10) }
    }
    @Test fun filtersVirtualAndLoopbackInterfaces() {
        val chosen = LocalAddress.choose(listOf("lo" to listOf("127.0.0.1"), "tun0" to listOf("10.8.0.2"), "rmnet0" to listOf("10.10.0.2"), "wlan0" to listOf("192.168.1.42")))
        assertEquals("192.168.1.42", chosen)
    }
}
