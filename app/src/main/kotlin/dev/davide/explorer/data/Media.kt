package dev.davide.explorer.data

import android.content.Context
import android.provider.MediaStore
import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.FileKind
import dev.davide.explorer.model.VirtualFolder
import java.io.File

/**
 * The Images / Videos / Audio / Documents listings.
 *
 * Same bargain as [Recents]: ask MediaStore instead of walking the volume, and read
 * `_data` so every row stays a real java.io.File the rest of the app can act on. The
 * sweep is only a fallback for a volume the provider does not index.
 */
object Media {

    /** Rows handed to the pane. A photo library is routinely larger than this. */
    const val LIMIT = 2000

    /** How far into the cursor we read looking for [LIMIT] matches. */
    private const val SCAN_ROWS = 20_000

    /** Which [FileKind]s belong in a given collection. Empty for non-media folders. */
    fun kinds(folder: VirtualFolder): Set<FileKind> = when (folder) {
        VirtualFolder.IMAGES -> setOf(FileKind.IMAGE)
        VirtualFolder.VIDEOS -> setOf(FileKind.VIDEO)
        VirtualFolder.AUDIO -> setOf(FileKind.AUDIO)
        VirtualFolder.DOCUMENTS -> setOf(FileKind.DOCUMENT, FileKind.PDF, FileKind.TEXT)
        else -> emptySet()
    }

    fun load(
        context: Context?,
        roots: List<File>,
        showHidden: Boolean,
        folder: VirtualFolder,
    ): List<FileItem> {
        val kinds = kinds(folder)
        if (kinds.isEmpty()) return emptyList()
        val indexed =
            if (context == null) emptyList() else fromMediaStore(context, showHidden, folder, kinds)
        return indexed.ifEmpty { fromWalk(roots, showHidden, kinds) }
    }

    private fun fromMediaStore(
        context: Context,
        showHidden: Boolean,
        folder: VirtualFolder,
        kinds: Set<FileKind>,
    ): List<FileItem> = try {
        // "external" rather than MediaStore.VOLUME_EXTERNAL: the constant is API 29+.
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.Files.FileColumns.DATA)
        val (selection, args) = selectionFor(folder)
        // Newest first, so a library past [LIMIT] is truncated at the far end rather
        // than wherever the provider's natural order happened to stop.
        val order = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

        val found = mutableListOf<FileItem>()
        val seen = mutableSetOf<String>()
        context.contentResolver.query(uri, projection, selection, args, order)?.use { cursor ->
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
            var rows = 0
            while (cursor.moveToNext() && rows < SCAN_ROWS && found.size < LIMIT) {
                rows++
                val path = cursor.getString(pathColumn) ?: continue
                if (!seen.add(path)) continue
                val file = File(path)
                // Checked before the stat: the name alone rules most rows out.
                if (FileKind.ofExtension(FileKind.extensionOf(file.name)) !in kinds) continue
                if (!file.isFile) continue
                if (!FileOps.accepts(file, showHidden)) continue
                found += FileOps.item(file)
            }
        }
        found
    } catch (e: Exception) {
        emptyList() // a provider that refuses the query just means "use the walk"
    }

    /**
     * MEDIA_TYPE_DOCUMENT only exists from API 30, so Documents is expressed as
     * "everything the scanner did not file as media" and narrowed by extension after.
     */
    private fun selectionFor(folder: VirtualFolder): Pair<String, Array<String>> {
        val column = MediaStore.Files.FileColumns.MEDIA_TYPE
        val type = when (folder) {
            VirtualFolder.IMAGES -> MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
            VirtualFolder.VIDEOS -> MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
            VirtualFolder.AUDIO -> MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO
            else -> null
        }
        if (type != null) return "$column = ?" to arrayOf(type.toString())
        return "$column NOT IN (?, ?, ?)" to arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString(),
        )
    }

    private fun fromWalk(
        roots: List<File>,
        showHidden: Boolean,
        kinds: Set<FileKind>,
    ): List<FileItem> =
        FileOps.walk(roots, showHidden) { FileKind.ofExtension(FileKind.extensionOf(it.name)) in kinds }
            .sortedByDescending { it.lastModified }
            .take(LIMIT)
}
