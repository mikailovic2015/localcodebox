package com.localcodebox.app.domain

import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class ByteRange(val start: Long, val end: Long) { val length get() = end - start + 1 }
object SafeFiles {
    fun resolve(root: File, encodedPath: String): File? {
        if (encodedPath.contains('\u0000')) return null
        val decoded = runCatching { URLDecoder.decode(encodedPath.replace("+", "%2B"), StandardCharsets.UTF_8.name()) }.getOrNull() ?: return null
        if (decoded.contains('\u0000') || decoded.split('/').any { it == ".." }) return null
        val base = runCatching { root.canonicalFile }.getOrNull() ?: return null
        val target = runCatching { File(base, decoded.trimStart('/')).canonicalFile }.getOrNull() ?: return null
        return target.takeIf { isWithin(base, it) }
    }
    fun isWithin(root: File, candidate: File): Boolean {
        val base = runCatching { root.canonicalFile }.getOrNull() ?: return false
        val target = runCatching { candidate.canonicalFile }.getOrNull() ?: return false
        val prefix = if (base.path.endsWith(File.separator)) base.path else base.path + File.separator
        return target.path == base.path || target.path.startsWith(prefix)
    }
    fun parseRange(header: String?, size: Long): ByteRange? {
        if (header == null) return null
        if (size <= 0) throw IllegalArgumentException("Unsatisfiable range")
        val m = Regex("bytes=(\\d*)-(\\d*)").matchEntire(header.trim()) ?: throw IllegalArgumentException("Invalid range")
        val a = m.groupValues[1]; val b = m.groupValues[2]
        if (a.isEmpty() && b.isEmpty()) throw IllegalArgumentException("Invalid range")
        val start: Long; val end: Long
        if (a.isEmpty()) { val suffix = b.toLong(); if (suffix <= 0) throw IllegalArgumentException("Invalid range"); start = (size - suffix).coerceAtLeast(0); end = size - 1 }
        else { start = a.toLong(); end = if (b.isEmpty()) size - 1 else b.toLong() }
        if (start >= size || end < start) throw IllegalArgumentException("Unsatisfiable range")
        return ByteRange(start, end.coerceAtMost(size - 1))
    }
}
