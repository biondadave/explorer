package dev.davide.explorer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.FileKind
import java.io.File

/**
 * Decodes image and video previews at icon size. Everything is deliberately small:
 * a 96px thumbnail is ~36 KB, so a few hundred fit comfortably in the cache and
 * scrolling back up never re-decodes.
 */
object Thumbnails {

    private const val TARGET_PX = 96

    /** Keyed by path+mtime so editing a file invalidates its preview. */
    private val cache = object : LruCache<String, ImageBitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun supports(item: FileItem): Boolean =
        !item.isDirectory && (item.kind == FileKind.IMAGE || item.kind == FileKind.VIDEO)

    /** Blocking; call from a background dispatcher. Null means "just draw the icon". */
    fun load(item: FileItem): ImageBitmap? {
        if (!supports(item)) return null
        val key = "${item.path}:${item.lastModified}"
        cache.get(key)?.let { return it }

        val bitmap = when (item.kind) {
            FileKind.IMAGE -> decodeImage(item.file)
            FileKind.VIDEO -> decodeVideoFrame(item.file)
            else -> null
        } ?: return null

        val result = bitmap.asImageBitmap()
        cache.put(key, result)
        return result
    }

    /**
     * Full-screen decode for the viewer: same subsampling trick, bigger target, and
     * deliberately not cached — a 1440px bitmap is ~8 MB, and the pager keeps three
     * of them alive so the next and previous pictures are ready before you swipe.
     */
    fun loadPreview(file: File, maxPx: Int = 1440): ImageBitmap? =
        decodeImage(file, maxPx)?.asImageBitmap()

    /**
     * Two passes: read the header for dimensions, then decode subsampled. Loading a
     * 50 MP photo at full size just to shrink it would blow the heap.
     */
    private fun decodeImage(file: File, targetPx: Int = TARGET_PX): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= targetPx &&
                bounds.outHeight / (sample * 2) >= targetPx
            ) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
        }
    } catch (e: Throwable) {
        null // corrupt files and OOM both mean "no preview"
    }

    private fun decodeVideoFrame(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(0)
        } catch (e: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
