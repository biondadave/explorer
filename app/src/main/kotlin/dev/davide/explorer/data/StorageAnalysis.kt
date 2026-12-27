package dev.davide.explorer.data

import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.FileKind
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.PriorityQueue
import kotlin.coroutines.coroutineContext

/** One row of the "by category" breakdown. */
data class CategoryUsage(val kind: FileKind, val bytes: Long, val files: Int)

/** A direct child of the analysed folder, with its whole subtree measured. */
data class UsageEntry(val item: FileItem, val bytes: Long, val files: Int)

/** What [StorageAnalysis.analyze] found under one folder. */
data class StorageReport(
    val dir: File,
    val bytes: Long,
    val files: Int,
    /** Direct children, biggest first — the list you drill down through. */
    val children: List<UsageEntry>,
    /** Non-empty categories, biggest first. */
    val categories: List<CategoryUsage>,
    /** The single biggest files anywhere below [dir]. */
    val largest: List<FileItem>,
) {
    /** Scale for the bars: every child is drawn relative to the biggest one. */
    val biggestChild: Long get() = children.firstOrNull()?.bytes ?: 0L

    fun share(part: Long): Float =
        if (bytes <= 0L) 0f else (part.toDouble() / bytes.toDouble()).toFloat().coerceIn(0f, 1f)
}

/**
 * Measures a folder tree: total bytes, where they sit, and what kind of file they are.
 *
 * Two rules keep a full-volume scan affordable. Files are classified from their name,
 * never from a stat — [FileKind.ofExtension] needs no syscall — and a [FileItem] is
 * only built for a file that actually makes the "largest" list, so the common case
 * costs exactly one `length()` per file.
 *
 * It suspends purely so that leaving the screen mid-scan actually stops it: this is
 * the longest-running walk in the app, and by then nobody is waiting for the answer.
 */
object StorageAnalysis {

    /** Deep enough for any real tree; a guard against a symlink the check below missed. */
    private const val MAX_DEPTH = 24

    const val LARGEST_COUNT = 20

    suspend fun analyze(dir: File, showHidden: Boolean): StorageReport {
        val kinds = FileKind.entries
        val bytesByKind = LongArray(kinds.size)
        val filesByKind = IntArray(kinds.size)
        val largest = TopFiles(LARGEST_COUNT)
        val children = mutableListOf<UsageEntry>()
        var bytes = 0L
        var files = 0

        for (child in dir.listFiles().orEmpty()) {
            if (!showHidden && child.name.startsWith(".")) continue
            if (isAppSandbox(child)) continue
            if (child.isDirectory) {
                val sub = Sum()
                measure(child, showHidden, bytesByKind, filesByKind, largest, sub, 1)
                children += UsageEntry(FileOps.item(child), sub.bytes, sub.files)
                bytes += sub.bytes
                files += sub.files
            } else {
                val size = child.length()
                record(child, size, bytesByKind, filesByKind, largest)
                children += UsageEntry(FileOps.item(child), size, 1)
                bytes += size
                files++
            }
        }

        val categories = kinds
            .mapIndexedNotNull { index, kind ->
                if (bytesByKind[index] <= 0L) null
                else CategoryUsage(kind, bytesByKind[index], filesByKind[index])
            }
            .sortedByDescending { it.bytes }

        return StorageReport(
            dir = dir,
            bytes = bytes,
            files = files,
            children = children.sortedByDescending { it.bytes },
            categories = categories,
            largest = largest.result(),
        )
    }

    private class Sum(var bytes: Long = 0L, var files: Int = 0)

    private suspend fun measure(
        dir: File,
        showHidden: Boolean,
        bytesByKind: LongArray,
        filesByKind: IntArray,
        largest: TopFiles,
        into: Sum,
        depth: Int,
    ) {
        coroutineContext.ensureActive()
        if (depth > MAX_DEPTH || isSymlink(dir)) return
        for (child in dir.listFiles().orEmpty()) {
            if (!showHidden && child.name.startsWith(".")) continue
            if (isAppSandbox(child)) continue
            if (child.isDirectory) {
                measure(child, showHidden, bytesByKind, filesByKind, largest, into, depth + 1)
            } else {
                val size = child.length()
                record(child, size, bytesByKind, filesByKind, largest)
                into.bytes += size
                into.files++
            }
        }
    }

    private fun record(
        file: File,
        size: Long,
        bytesByKind: LongArray,
        filesByKind: IntArray,
        largest: TopFiles,
    ) {
        val kind = FileKind.ofExtension(FileKind.extensionOf(file.name))
        bytesByKind[kind.ordinal] += size
        filesByKind[kind.ordinal]++
        largest.offer(file, size)
    }

    /** Android/data and Android/obb are unreadable without extra consent — skip them. */
    private fun isAppSandbox(file: File): Boolean =
        (file.name == "data" || file.name == "obb") && file.parentFile?.name == "Android"

    /** Devices routinely bind-mount a volume twice; descending a link double-counts it. */
    private fun isSymlink(dir: File): Boolean = try {
        dir.canonicalPath != dir.absolutePath
    } catch (e: Exception) {
        true
    }

    /**
     * A bounded min-heap: the smallest of the leaders sits on top, so admitting a file
     * is one comparison, and a [FileItem] — three more stats — is only built for the
     * few that get in.
     */
    private class TopFiles(private val cap: Int) {
        private val heap = PriorityQueue<FileItem>(cap + 1, compareBy<FileItem> { it.size })

        fun offer(file: File, size: Long) {
            if (heap.size < cap) {
                heap.add(FileOps.item(file))
            } else if ((heap.peek()?.size ?: 0L) < size) {
                heap.poll()
                heap.add(FileOps.item(file))
            }
        }

        fun result(): List<FileItem> = heap.sortedByDescending { it.size }
    }
}
