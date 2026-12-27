package dev.davide.explorer.data

import dev.davide.explorer.model.FileItem
import java.io.File
import java.security.MessageDigest

/** Files with byte-identical content. [files] is oldest-first, so the original leads. */
data class DuplicateGroup(val files: List<FileItem>, val size: Long) {
    /** What deleting every copy but one would free. */
    val wasted: Long get() = size * (files.size - 1)
}

object Duplicates {

    /** Below this, duplicates are noise — thumbnails, .nomedia, tiny configs. */
    const val MIN_SIZE = 16 * 1024L

    private const val PARTIAL_BYTES = 64L * 1024

    /**
     * Three tiers, cheapest first, so almost nothing gets fully hashed:
     *   1. group by size      — free, already known from the walk
     *   2. hash the first 64 KB of each same-size candidate
     *   3. full SHA-256 only for files that survive both
     */
    fun find(roots: List<File>, showHidden: Boolean): List<DuplicateGroup> {
        val candidates = FileOps.walk(roots, showHidden) { it.length() >= MIN_SIZE }
        val groups = mutableListOf<DuplicateGroup>()

        for ((size, sameSize) in candidates.groupBy { it.size }) {
            if (sameSize.size < 2) continue

            for ((head, sameHead) in sameSize.groupBy { hash(it.file, PARTIAL_BYTES) }) {
                if (head == null || sameHead.size < 2) continue

                // A file no bigger than the partial read is already fully hashed.
                if (size <= PARTIAL_BYTES) {
                    groups += DuplicateGroup(sameHead.sortedBy { it.lastModified }, size)
                    continue
                }
                for ((full, identical) in sameHead.groupBy { hash(it.file, Long.MAX_VALUE) }) {
                    if (full != null && identical.size > 1) {
                        groups += DuplicateGroup(identical.sortedBy { it.lastModified }, size)
                    }
                }
            }
        }
        return groups.sortedByDescending { it.wasted }
    }

    private fun hash(file: File, limit: Long): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            var remaining = limit
            while (remaining > 0) {
                val want = minOf(buffer.size.toLong(), remaining).toInt()
                val read = input.read(buffer, 0, want)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                remaining -= read
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        null // unreadable file: treat as unique rather than guessing
    }
}
