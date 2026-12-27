package dev.davide.explorer.data

import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Zip reading and writing on top of java.util.zip — no third-party dependency.
 * RAR and 7z stay classified as archives but unsupported; they need a decoder
 * Android does not ship.
 */
object Archives {

    /** Everything that is really a zip underneath, APK bundles included. */
    val zipExtensions = setOf("zip", "jar", "apk", "apks", "xapk", "aar")
    val gzipExtensions = setOf("gz")

    fun canExtract(extension: String): Boolean =
        extension in zipExtensions || extension in gzipExtensions

    fun extract(archive: File, destDir: File): OpResult {
        if (!destDir.isDirectory && !destDir.mkdirs()) {
            return OpResult(0, 1, "Could not create the destination folder")
        }
        val ext = archive.name.substringAfterLast('.', "").lowercase()
        return when {
            ext in zipExtensions -> extractZip(archive, destDir)
            ext in gzipExtensions -> extractGzip(archive, destDir)
            else -> OpResult(0, 1, "Explorer cannot open .$ext archives")
        }
    }

    private fun extractZip(archive: File, destDir: File): OpResult {
        var done = 0
        var failed = 0
        var blocked = 0
        val root = try { destDir.canonicalPath } catch (e: Exception) { destDir.absolutePath }

        try {
            ZipFile(archive).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val target = File(destDir, entry.name)
                    val path = try {
                        target.canonicalPath
                    } catch (e: Exception) {
                        failed++
                        continue
                    }
                    // Zip Slip: an entry named "../../x" must never escape destDir.
                    if (path != root && !path.startsWith(root + File.separator)) {
                        blocked++
                        continue
                    }
                    if (entry.isDirectory) {
                        target.mkdirs()
                        continue
                    }
                    target.parentFile?.mkdirs()
                    try {
                        zip.getInputStream(entry).use { input ->
                            target.outputStream().use { output -> input.copyTo(output) }
                        }
                        done++
                    } catch (e: Exception) {
                        failed++
                    }
                }
            }
        } catch (e: Exception) {
            return OpResult(0, 1, e.message ?: "Could not read the archive")
        }

        val message = when {
            blocked > 0 -> "Extracted $done · skipped $blocked unsafe path${if (blocked == 1) "" else "s"}"
            failed > 0 -> "Extracted $done · $failed failed"
            else -> null
        }
        return OpResult(done, failed + blocked, message)
    }

    /** A lone .gz holds one stream; "notes.txt.gz" becomes "notes.txt". */
    private fun extractGzip(archive: File, destDir: File): OpResult {
        val inner = archive.name.removeSuffix(".gz").ifEmpty { "${archive.nameWithoutExtension}.out" }
        val target = FileOps.uniqueTarget(destDir, inner)
        return try {
            GZIPInputStream(archive.inputStream().buffered()).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            if (inner.endsWith(".tar")) {
                OpResult(1, 0, "Unpacked to $inner — Explorer cannot open .tar itself")
            } else {
                OpResult(1, 0)
            }
        } catch (e: Exception) {
            target.delete()
            OpResult(0, 1, e.message ?: "Could not decompress this file")
        }
    }

    /** Zips [sources] into [target], keeping folder structure. */
    fun compress(sources: List<File>, target: File): OpResult {
        if (sources.isEmpty()) return OpResult(0, 1, "Nothing selected")
        var count = 0
        return try {
            ZipOutputStream(target.outputStream().buffered()).use { zip ->
                sources.forEach { count += addEntry(zip, it, it.name) }
            }
            OpResult(count, 0)
        } catch (e: Exception) {
            target.delete() // never leave a half-written archive behind
            OpResult(0, 1, e.message ?: "Could not create the archive")
        }
    }

    private fun addEntry(zip: ZipOutputStream, file: File, path: String): Int {
        if (file.isDirectory) {
            zip.putNextEntry(ZipEntry("$path/"))
            zip.closeEntry()
            var written = 0
            file.listFiles()?.forEach { written += addEntry(zip, it, "$path/${it.name}") }
            return written
        }
        zip.putNextEntry(ZipEntry(path))
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
        return 1
    }

    /** "Photos.zip" for one item, "Archive.zip" for a mixed selection. */
    fun defaultName(sources: List<File>): String =
        if (sources.size == 1) "${sources[0].nameWithoutExtension}.zip" else "Archive.zip"
}
