package dev.davide.explorer.data

import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.FileKind
import dev.davide.explorer.model.SortBy
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Result of a bulk operation, so the UI can report what actually happened. */
data class OpResult(val done: Int, val failed: Int, val message: String? = null) {
    val ok: Boolean get() = failed == 0
}

object FileOps {

    fun list(dir: File, showHidden: Boolean, sortBy: SortBy, ascending: Boolean): List<FileItem> {
        val children = dir.listFiles() ?: return emptyList()
        val items = children.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .map { item(it) }
            .toList()
        return sort(items, sortBy, ascending)
    }

    fun sort(items: List<FileItem>, sortBy: SortBy, ascending: Boolean): List<FileItem> {
        val cmp: Comparator<FileItem> = when (sortBy) {
            SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.SIZE -> compareBy { it.size }
            SortBy.DATE -> compareBy { it.lastModified }
            SortBy.TYPE -> compareBy<FileItem> { it.extension }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        val directed = if (ascending) cmp else cmp.reversed()
        // Folders always float to the top, exactly like Solid Explorer.
        return items.sortedWith(compareByDescending<FileItem> { it.isDirectory }.then(directed))
    }

    fun childCount(dir: File): Int = dir.list()?.size ?: 0

    /** How deep the APK sweep will walk before giving up on a branch. */
    private const val SCAN_MAX_DEPTH = 12

    /**
     * Breadth-first sweep from [roots], collecting everything [matches] accepts.
     * Directories are always descended into; they only land in the result when
     * [includeDirs] is set (search wants them, the APK scan does not).
     *
     * Android/data and Android/obb are skipped: they hold gigabytes of per-app
     * sandboxes that are unreadable without extra consent. Canonical paths guard
     * against symlink loops, common on devices that bind-mount a volume twice.
     */
    fun walk(
        roots: List<File>,
        showHidden: Boolean,
        includeDirs: Boolean = false,
        limit: Int = Int.MAX_VALUE,
        matches: (File) -> Boolean,
    ): List<FileItem> {
        val found = mutableListOf<FileItem>()
        val seen = mutableSetOf<String>()
        var frontier = roots.filter { it.isDirectory }
        var depth = 0

        while (frontier.isNotEmpty() && depth <= SCAN_MAX_DEPTH && found.size < limit) {
            val next = mutableListOf<File>()
            for (dir in frontier) {
                val children = dir.listFiles() ?: continue
                for (child in children) {
                    if (!showHidden && child.name.startsWith(".")) continue
                    if (child.isDirectory) {
                        val isAppSandbox = (child.name == "data" || child.name == "obb") &&
                            child.parentFile?.name == "Android"
                        if (isAppSandbox) continue
                        if (includeDirs && matches(child)) found += item(child)
                        val key = try { child.canonicalPath } catch (e: Exception) { child.absolutePath }
                        if (seen.add(key)) next += child
                    } else if (matches(child)) {
                        found += item(child)
                    }
                    if (found.size >= limit) return found
                }
            }
            frontier = next
            depth++
        }
        return found
    }

    fun findApks(roots: List<File>, showHidden: Boolean): List<FileItem> =
        walk(roots, showHidden) { it.extensionLower() in FileKind.apkExtensions }

    /** Substring match on the name, folders included, capped so a root-level
     *  search for "a" cannot blow up the listing. */
    fun search(roots: List<File>, showHidden: Boolean, term: String): List<FileItem> {
        val q = term.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return walk(roots, showHidden, includeDirs = true, limit = SEARCH_LIMIT) {
            it.name.lowercase().contains(q)
        }
    }

    const val SEARCH_LIMIT = 500

    private fun File.extensionLower(): String = name.substringAfterLast('.', "").lowercase()

    /**
     * The exclusions [walk] applies, for listings that arrive from an index instead
     * of a sweep — so a MediaStore row and a walked row agree on what exists.
     */
    fun accepts(file: File, showHidden: Boolean): Boolean {
        val path = file.absolutePath
        if (path.contains("/Android/data/") || path.contains("/Android/obb/")) return false
        return showHidden || !path.contains("/.")
    }

    fun item(file: File): FileItem = FileItem(
        file = file,
        name = file.name,
        isDirectory = file.isDirectory,
        size = if (file.isDirectory) 0L else file.length(),
        lastModified = file.lastModified(),
        isHidden = file.name.startsWith("."),
    )

    /** Recursive size, used by the properties sheet. */
    fun sizeOf(file: File): Long =
        if (file.isFile) file.length()
        else file.listFiles()?.sumOf { sizeOf(it) } ?: 0L

    fun createFolder(parent: File, name: String): OpResult {
        val target = File(parent, name)
        if (target.exists()) return OpResult(0, 1, "\"$name\" already exists")
        return if (target.mkdirs()) OpResult(1, 0) else OpResult(0, 1, "Could not create folder")
    }

    fun createFile(parent: File, name: String): OpResult {
        val target = File(parent, name)
        if (target.exists()) return OpResult(0, 1, "\"$name\" already exists")
        return try {
            if (target.createNewFile()) OpResult(1, 0) else OpResult(0, 1, "Could not create file")
        } catch (e: Exception) {
            OpResult(0, 1, e.message ?: "Could not create file")
        }
    }

    fun rename(file: File, newName: String): OpResult {
        if (newName.isBlank()) return OpResult(0, 1, "Name cannot be empty")
        if (newName.contains('/')) return OpResult(0, 1, "Name cannot contain \"/\"")
        val target = File(file.parentFile, newName)
        if (target.exists() && target.absolutePath != file.absolutePath) {
            return OpResult(0, 1, "\"$newName\" already exists")
        }
        return if (file.renameTo(target)) OpResult(1, 0) else OpResult(0, 1, "Rename failed")
    }

    fun delete(files: List<File>): OpResult {
        var done = 0
        var failed = 0
        files.forEach { if (deleteRecursively(it)) done++ else failed++ }
        return OpResult(done, failed, if (failed > 0) "$failed item(s) could not be deleted" else null)
    }

    private fun deleteRecursively(file: File): Boolean {
        if (file.isDirectory) file.listFiles()?.forEach { deleteRecursively(it) }
        return file.delete()
    }

    /** Appends " (2)", " (3)"… before the extension until the name is free. */
    fun uniqueTarget(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base ($i)$ext")
            i++
        }
        return candidate
    }

    fun move(sources: List<File>, destDir: File, overwrite: Boolean): OpResult {
        var done = 0
        var failed = 0
        var message: String? = null
        for (src in sources) {
            if (isInsideSelf(src, destDir)) {
                failed++
                message = "Cannot move a folder into itself"
                continue
            }
            val target = resolveTarget(src, destDir, overwrite) ?: run { failed++; null } ?: continue
            // Same volume: a rename is instant. Otherwise fall back to copy + delete.
            if (src.renameTo(target)) {
                done++
            } else if (copyRecursively(src, target) && deleteRecursively(src)) {
                done++
            } else {
                failed++
            }
        }
        return OpResult(done, failed, message ?: if (failed > 0) "$failed item(s) could not be moved" else null)
    }

    fun copy(sources: List<File>, destDir: File, overwrite: Boolean): OpResult {
        var done = 0
        var failed = 0
        var message: String? = null
        for (src in sources) {
            if (isInsideSelf(src, destDir)) {
                failed++
                message = "Cannot copy a folder into itself"
                continue
            }
            val target = resolveTarget(src, destDir, overwrite) ?: run { failed++; null } ?: continue
            if (copyRecursively(src, target)) done++ else failed++
        }
        return OpResult(done, failed, message ?: if (failed > 0) "$failed item(s) could not be copied" else null)
    }

    private fun resolveTarget(src: File, destDir: File, overwrite: Boolean): File? {
        val direct = File(destDir, src.name)
        if (!direct.exists()) return direct
        if (src.absolutePath == direct.absolutePath) return null
        return if (overwrite) {
            if (deleteRecursively(direct)) direct else null
        } else {
            uniqueTarget(destDir, src.name)
        }
    }

    /** Guards against dropping a folder inside one of its own descendants. */
    private fun isInsideSelf(src: File, destDir: File): Boolean {
        if (!src.isDirectory) return false
        val s = src.canonicalPath
        val d = destDir.canonicalPath
        return d == s || d.startsWith("$s/")
    }

    private fun copyRecursively(src: File, dest: File): Boolean = try {
        if (src.isDirectory) {
            dest.mkdirs()
            src.listFiles()?.all { copyRecursively(it, File(dest, it.name)) } ?: true
        } else {
            dest.parentFile?.mkdirs()
            src.inputStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
            dest.setLastModified(src.lastModified())
            true
        }
    } catch (e: Exception) {
        false
    }

    const val MAX_EDITABLE_BYTES = 5L * 1024 * 1024

    fun readText(file: File): Result<String> = try {
        if (file.length() > MAX_EDITABLE_BYTES) {
            Result.failure(IllegalStateException("File is larger than 5 MB"))
        } else {
            Result.success(file.readText())
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun writeText(file: File, text: String): Result<Unit> = try {
        file.writeText(text)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---- formatting helpers -------------------------------------------------

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024
        var i = 0
        while (value >= 1024 && i < units.lastIndex) {
            value /= 1024
            i++
        }
        return if (value >= 100) String.format(Locale.US, "%.0f %s", value, units[i])
        else String.format(Locale.US, "%.1f %s", value, units[i])
    }

    private val dateFormat = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())

    fun formatDate(millis: Long): String =
        if (millis <= 0) "—" else dateFormat.format(Date(millis))

    fun mimeType(item: FileItem): String = when (item.kind) {
        FileKind.IMAGE -> "image/*"
        FileKind.VIDEO -> "video/*"
        FileKind.AUDIO -> "audio/*"
        FileKind.PDF -> "application/pdf"
        FileKind.TEXT, FileKind.CODE -> "text/plain"
        FileKind.APK -> "application/vnd.android.package-archive"
        else -> "*/*"
    }
}
