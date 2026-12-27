package dev.davide.explorer.data

import android.content.Context
import android.provider.MediaStore
import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.RecentFilter
import java.io.File
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * The newest files on the device, newest first.
 *
 * Android already indexes this: MediaStore covers every media collection plus Downloads,
 * Documents and — crucially — Android/media/<package>, which is where WhatsApp, Telegram
 * and friends keep their pictures since Android 11. Querying it takes milliseconds, where
 * the equivalent [FileOps.walk] over a full volume takes seconds.
 */
object Recents {

    /** How many rows we hand back to the pane. */
    const val LIMIT = 300

    /** How far into the cursor we are willing to read looking for [LIMIT] matches. */
    private const val SCAN_ROWS = 3000

    /** Only the fallback walk needs a cutoff — it is the expensive path. */
    private const val FALLBACK_DAYS = 90

    fun load(
        context: Context?,
        roots: List<File>,
        showHidden: Boolean,
        filter: RecentFilter,
    ): List<FileItem> {
        val indexed = if (context == null) emptyList() else fromMediaStore(context, showHidden, filter)
        // Only when the index gives us nothing at all — a volume the provider does not
        // cover, or a device whose media store was wiped — is the full sweep worth it.
        return indexed.ifEmpty { fromWalk(roots, showHidden, filter) }
    }

    /**
     * `_data` is deprecated but still populated, and "All files access" makes the path it
     * returns directly usable — which keeps every FileItem in the app backed by a real
     * java.io.File instead of a content:// URI the rest of the code could not handle.
     */
    private fun fromMediaStore(
        context: Context,
        showHidden: Boolean,
        filter: RecentFilter,
    ): List<FileItem> = try {
        // "external" rather than MediaStore.VOLUME_EXTERNAL: the constant is API 29+.
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.Files.FileColumns.DATA)
        val mediaType = when (filter) {
            RecentFilter.IMAGES -> MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
            RecentFilter.VIDEOS -> MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
            RecentFilter.AUDIO -> MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO
            else -> null
        }
        // Pushing the type into the query matters: filtering after a fixed row budget
        // would return almost no images on a phone with 300 recent non-image files.
        val selection = mediaType?.let { "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?" }
        val args = mediaType?.let { arrayOf(it.toString()) }
        val order = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

        val found = mutableListOf<FileItem>()
        val seen = mutableSetOf<String>()
        context.contentResolver.query(uri, projection, selection, args, order)?.use { cursor ->
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
            var rows = 0
            // The cursor is lazy, so stopping early really does avoid the work.
            while (cursor.moveToNext() && rows < SCAN_ROWS && found.size < LIMIT) {
                rows++
                val path = cursor.getString(pathColumn) ?: continue
                if (!seen.add(path)) continue
                val file = File(path)
                if (!file.isFile) continue
                if (!FileOps.accepts(file, showHidden)) continue
                val item = FileOps.item(file)
                if (filter.matches(item.kind)) found += item
            }
        }
        found
    } catch (e: Exception) {
        emptyList() // a provider that refuses the query just means "use the walk"
    }

    private fun fromWalk(
        roots: List<File>,
        showHidden: Boolean,
        filter: RecentFilter,
    ): List<FileItem> {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(FALLBACK_DAYS.toLong())
        return FileOps.walk(roots, showHidden) { it.isFile && it.lastModified() >= cutoff }
            .filter { filter.matches(it.kind) }
            .sortedByDescending { it.lastModified }
            .take(LIMIT)
    }

    /** Header a recent row belongs under. Buckets widen as they go back in time. */
    fun dayBucket(millis: Long): String {
        val midnight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val day = TimeUnit.DAYS.toMillis(1)
        return when {
            millis >= midnight -> "Today"
            millis >= midnight - day -> "Yesterday"
            millis >= midnight - 7 * day -> "This week"
            millis >= midnight - 30 * day -> "Last 30 days"
            else -> "Earlier"
        }
    }
}
