package dev.davide.explorer.model

import androidx.compose.ui.graphics.Color
import java.io.File

/** A single row in a file listing. */
data class FileItem(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val isHidden: Boolean,
) {
    val path: String get() = file.absolutePath

    /** Extension without the dot, lowercase. Empty for folders / extension-less files. */
    val extension: String
        get() = if (isDirectory) "" else FileKind.extensionOf(name)

    /** File name without its extension. */
    val baseName: String
        get() {
            val ext = extension
            return if (ext.isEmpty()) name else name.dropLast(ext.length + 1)
        }

    val kind: FileKind get() = FileKind.of(this)
}

/**
 * File categories, each with the circular tinted icon Solid Explorer uses.
 */
enum class FileKind(val label: String, val color: Color) {
    FOLDER("Folder", Color(0xFFF6BF4F)),
    IMAGE("Image", Color(0xFF43B77A)),
    VIDEO("Video", Color(0xFFE5735A)),
    AUDIO("Audio", Color(0xFFA46FE0)),
    ARCHIVE("Archive", Color(0xFFC08A55)),
    DOCUMENT("Document", Color(0xFF4C8DFF)),
    PDF("PDF", Color(0xFFE5484D)),
    TEXT("Text", Color(0xFF5B9BD5)),
    CODE("Code", Color(0xFF3FBFB0)),
    APK("App", Color(0xFF7AC142)),
    UNKNOWN("File", Color(0xFF78859A));

    companion object {
        private val images = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "ico", "tiff", "dng", "raw")
        private val videos = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "wmv", "m4v", "mpg", "mpeg", "ts")
        private val audios = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "wma", "amr", "mid", "midi")
        private val archives = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "jar", "tgz", "zst", "lz4")
        private val docs = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf", "epub", "mobi")
        private val texts = setOf("txt", "log", "md", "csv", "ini", "conf", "cfg", "properties", "nfo", "srt", "vtt", "list")
        /** Shared with the APK scanner so both agree on what counts as an APK. */
        val apkExtensions = setOf("apk", "apks", "xapk")

        private val code = setOf(
            "kt", "kts", "java", "c", "h", "cpp", "hpp", "cc", "cs", "py", "rb", "go", "rs", "swift", "php",
            "js", "jsx", "ts", "tsx", "html", "htm", "css", "scss", "xml", "json", "yaml", "yml", "toml",
            "sh", "bash", "zsh", "sql", "gradle", "pro", "dart", "lua", "pl", "r", "vue", "svelte"
        )

        /** Extension of a bare file name — no File and no stat involved. */
        fun extensionOf(name: String): String = name.substringAfterLast('.', "").let {
            if (it.isEmpty() || it.length > 8 || it == name) "" else it.lowercase()
        }

        fun of(item: FileItem): FileKind =
            if (item.isDirectory) FOLDER else ofExtension(item.extension)

        /** Classifies from the extension alone, for scanners that cannot afford a stat. */
        fun ofExtension(extension: String): FileKind = when (extension) {
            in images -> IMAGE
            in videos -> VIDEO
            in audios -> AUDIO
            in archives -> ARCHIVE
            in docs -> DOCUMENT
            "pdf" -> PDF
            in texts -> TEXT
            in code -> CODE
            in apkExtensions -> APK
            else -> UNKNOWN
        }
    }
}

/** True when the file is worth opening in the built-in text editor. */
fun FileItem.isTextEditable(): Boolean =
    !isDirectory && (kind == FileKind.TEXT || kind == FileKind.CODE || extension.isEmpty())

enum class SortBy(val label: String) { NAME("Name"), SIZE("Size"), DATE("Date modified"), TYPE("Type") }

enum class ViewMode { LIST, GRID }

/**
 * A listing that is not backed by a single directory — its contents are gathered
 * by scanning storage instead. Browsing into a real folder leaves the mode.
 */
enum class VirtualFolder(val label: String) {
    RECENT("Recent"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    APKS("APKs"),
    APPS("Apps"),
    SEARCH("Search"),
    CONTENT("In files"),
    DUPLICATES("Duplicates");

    /** Listings served straight out of the MediaStore index. */
    val isMediaCollection: Boolean
        get() = this == IMAGES || this == VIDEOS || this == AUDIO || this == DOCUMENTS
}

/** Narrows the [VirtualFolder.RECENT] listing to one family of files. */
enum class RecentFilter(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCS("Documents"),
    ARCHIVES("Archives"),
    APPS("APKs");

    fun matches(kind: FileKind): Boolean = when (this) {
        ALL -> true
        IMAGES -> kind == FileKind.IMAGE
        VIDEOS -> kind == FileKind.VIDEO
        AUDIO -> kind == FileKind.AUDIO
        DOCS -> kind == FileKind.DOCUMENT || kind == FileKind.PDF || kind == FileKind.TEXT
        ARCHIVES -> kind == FileKind.ARCHIVE
        APPS -> kind == FileKind.APK
    }
}

/** What a pending clipboard operation should do when pasted. */
enum class ClipboardMode { COPY, MOVE }

data class Clipboard(val items: List<File>, val mode: ClipboardMode)
