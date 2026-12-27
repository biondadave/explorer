package dev.davide.explorer.data

import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.FileKind
import java.io.File

/** One matching line. [start] and [end] index into [text], not into the raw line. */
data class LineMatch(val line: Int, val text: String, val start: Int, val end: Int)

/** Everything Explorer kept for one file that contains the term. */
data class ContentHit(val item: FileItem, val matches: List<LineMatch>, val total: Int) {
    /** Occurrences past [ContentSearch.MATCHES_PER_FILE], summarised instead of listed. */
    val hidden: Int get() = (total - matches.size).coerceAtLeast(0)
}

/**
 * Grep, over the files below a folder.
 *
 * The point of the exercise is not to read every byte on the volume but to read
 * almost none of it: the sweep only accepts files whose extension says "text", each
 * candidate is sniffed for NUL bytes before it is parsed, and both the number of
 * files reported and the matches kept per file are capped. A search that finds
 * everything is useless on a phone screen anyway.
 */
object ContentSearch {

    /** Files reported. Stops the sweep, so a term like "a" cannot run forever. */
    const val FILE_LIMIT = 200

    /** Lines listed under each file; the rest are counted into [ContentHit.hidden]. */
    const val MATCHES_PER_FILE = 6

    /** Beyond this a "text" file is a log dump, and reading it stalls the scan. */
    const val MAX_FILE_BYTES = 4L * 1024 * 1024

    /** Extension-less files are only guessed at when they are small. */
    private const val MAX_UNTYPED_BYTES = 1L * 1024 * 1024

    /** Counting past this in one file buys nothing the header does not already say. */
    private const val MAX_COUNTED = 999

    private const val MAX_LINE_CHARS = 300

    /**
     * Context kept before the match when a long line is windowed. Deliberately short:
     * roughly fifty characters fit in a row, so a longer run-up pushes the very thing
     * the row exists to show off the right edge.
     */
    private const val LEAD_CHARS = 12

    private const val SNIFF_BYTES = 2048

    fun find(
        roots: List<File>,
        showHidden: Boolean,
        term: String,
        ignoreCase: Boolean = true,
    ): List<ContentHit> {
        if (term.isBlank()) return emptyList()
        val candidates = FileOps.walk(roots, showHidden) { searchable(it) }
        val hits = mutableListOf<ContentHit>()
        for (candidate in candidates) {
            hits += scan(candidate, term, ignoreCase) ?: continue
            if (hits.size >= FILE_LIMIT) break
        }
        // Densest first: the file mentioning the term twenty times is the one wanted.
        return hits.sortedByDescending { it.total }
    }

    /** Extension-driven, so deciding costs one `length()` and no read at all. */
    private fun searchable(file: File): Boolean {
        val size = file.length()
        if (size <= 0L || size > MAX_FILE_BYTES) return false
        val extension = FileKind.extensionOf(file.name)
        if (extension.isEmpty()) return size <= MAX_UNTYPED_BYTES
        val kind = FileKind.ofExtension(extension)
        return kind == FileKind.TEXT || kind == FileKind.CODE
    }

    private fun scan(item: FileItem, term: String, ignoreCase: Boolean): ContentHit? = try {
        if (isBinary(item.file)) {
            null
        } else {
            val matches = mutableListOf<LineMatch>()
            var total = 0
            item.file.bufferedReader().use { reader ->
                var number = 0
                while (total < MAX_COUNTED) {
                    val line = reader.readLine() ?: break
                    number++
                    var from = 0
                    while (total < MAX_COUNTED) {
                        val at = line.indexOf(term, from, ignoreCase)
                        if (at < 0) break
                        total++
                        if (matches.size < MATCHES_PER_FILE) {
                            matches += snippet(number, line, at, at + term.length)
                        }
                        from = at + term.length
                    }
                }
            }
            if (total == 0) null else ContentHit(item, matches, total)
        }
    } catch (e: Exception) {
        null // unreadable or undecodable: not a match, and not worth a row
    }

    /** A NUL byte in the first page is the cheapest "this is not text" there is. */
    private fun isBinary(file: File): Boolean = try {
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(SNIFF_BYTES)
            val read = input.read(buffer)
            (0 until read.coerceAtLeast(0)).any { buffer[it] == 0.toByte() }
        }
    } catch (e: Exception) {
        true
    }

    /**
     * The line as it will be drawn, with the match offsets moved to suit. A minified
     * bundle is one 400 KB line, so long lines are windowed around the hit rather
     * than handed to the row whole.
     */
    private fun snippet(number: Int, line: String, start: Int, end: Int): LineMatch {
        // Tabs render as a single glyph in the row, so swapping them keeps offsets 1:1.
        val clean = line.replace('\t', ' ')
        if (clean.length <= MAX_LINE_CHARS) {
            // Trimming can land behind the match when the term itself ends in a space.
            val text = clean.trimEnd()
            val safeStart = start.coerceIn(0, text.length)
            return LineMatch(number, text, safeStart, end.coerceIn(safeStart, text.length))
        }
        val from = (start - LEAD_CHARS).coerceAtLeast(0)
        val to = (from + MAX_LINE_CHARS).coerceAtMost(clean.length)
        val head = if (from > 0) "…" else ""
        val tail = if (to < clean.length) "…" else ""
        val text = head + clean.substring(from, to) + tail
        val shift = head.length - from
        val shiftedStart = (start + shift).coerceIn(0, text.length)
        val shiftedEnd = (end + shift).coerceIn(shiftedStart, text.length)
        return LineMatch(number, text, shiftedStart, shiftedEnd)
    }
}
