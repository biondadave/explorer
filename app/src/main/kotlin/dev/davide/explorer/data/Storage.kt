package dev.davide.explorer.data

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

data class StorageRoot(
    val name: String,
    val dir: File,
    val total: Long,
    val free: Long,
    val removable: Boolean,
) {
    val used: Long get() = (total - free).coerceAtLeast(0)
    val usedFraction: Float get() = if (total <= 0) 0f else (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

object Storage {

    fun internal(): File = Environment.getExternalStorageDirectory()

    /** Internal storage plus any mounted SD card, derived from the app's external dirs. */
    fun roots(context: Context): List<StorageRoot> {
        val roots = mutableListOf<StorageRoot>()
        val internal = internal()
        roots += describe("Internal storage", internal, removable = false)

        context.getExternalFilesDirs(null)
            .filterNotNull()
            .drop(1) // index 0 is always internal storage
            .forEach { dir ->
                val path = dir.absolutePath
                val cut = path.indexOf("/Android/data")
                if (cut > 0) {
                    val root = File(path.substring(0, cut))
                    if (root.exists() && roots.none { it.dir.absolutePath == root.absolutePath }) {
                        roots += describe("SD card", root, removable = true)
                    }
                }
            }
        return roots
    }

    private fun describe(name: String, dir: File, removable: Boolean): StorageRoot = try {
        val stat = StatFs(dir.absolutePath)
        StorageRoot(name, dir, stat.totalBytes, stat.availableBytes, removable)
    } catch (e: Exception) {
        StorageRoot(name, dir, 0, 0, removable)
    }

    /** Common shortcuts shown under "Bookmarks" in the drawer. */
    fun bookmarks(): List<Pair<String, File>> {
        val root = internal()
        val standard = listOf(
            "Download" to File(root, Environment.DIRECTORY_DOWNLOADS),
            "Documents" to File(root, Environment.DIRECTORY_DOCUMENTS),
            "Pictures" to File(root, Environment.DIRECTORY_PICTURES),
            "DCIM" to File(root, Environment.DIRECTORY_DCIM),
            "Movies" to File(root, Environment.DIRECTORY_MOVIES),
            "Music" to File(root, Environment.DIRECTORY_MUSIC),
        )
        return (standard + appMedia(root)).filter { it.second.exists() }
    }

    /**
     * Since Android 11 chat apps keep their media under Android/media/<package>, six
     * levels down and effectively unreachable by browsing. Each label takes the first
     * candidate that exists, so the pre-Android-11 locations still work on old trees.
     */
    private fun appMedia(root: File): List<Pair<String, File>> = APP_MEDIA.mapNotNull { (label, paths) ->
        paths.map { File(root, it) }.firstOrNull { it.isDirectory }?.let { label to it }
    }

    private const val WHATSAPP_SCOPED = "Android/media/com.whatsapp/WhatsApp/Media"
    private const val WHATSAPP_LEGACY = "WhatsApp/Media"

    private val APP_MEDIA = listOf(
        "Screenshots" to listOf("Pictures/Screenshots", "DCIM/Screenshots"),
        "WhatsApp Images" to listOf(
            "$WHATSAPP_SCOPED/WhatsApp Images",
            "$WHATSAPP_LEGACY/WhatsApp Images",
        ),
        "WhatsApp Video" to listOf(
            "$WHATSAPP_SCOPED/WhatsApp Video",
            "$WHATSAPP_LEGACY/WhatsApp Video",
        ),
        "WhatsApp Documents" to listOf(
            "$WHATSAPP_SCOPED/WhatsApp Documents",
            "$WHATSAPP_LEGACY/WhatsApp Documents",
        ),
        "Telegram Images" to listOf(
            "Android/media/org.telegram.messenger/Telegram/Telegram Images",
        ),
    )

    /** "Internal storage/Download/foo" style label used by the breadcrumb bar. */
    fun displayPath(file: File, roots: List<StorageRoot>): List<Pair<String, File>> {
        val match = roots
            .filter { file.absolutePath == it.dir.absolutePath || file.absolutePath.startsWith(it.dir.absolutePath + "/") }
            .maxByOrNull { it.dir.absolutePath.length }

        val crumbs = mutableListOf<Pair<String, File>>()
        if (match != null) {
            crumbs += match.name to match.dir
            val rest = file.absolutePath.removePrefix(match.dir.absolutePath).trim('/')
            if (rest.isNotEmpty()) {
                var cursor = match.dir
                rest.split('/').forEach { part ->
                    cursor = File(cursor, part)
                    crumbs += part to cursor
                }
            }
        } else {
            var cursor: File? = file
            val stack = mutableListOf<File>()
            while (cursor != null) {
                stack += cursor
                cursor = cursor.parentFile
            }
            stack.reversed().forEach { f ->
                crumbs += (if (f.name.isEmpty()) "/" else f.name) to f
            }
        }
        return crumbs
    }
}
