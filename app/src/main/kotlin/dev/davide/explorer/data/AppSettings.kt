package dev.davide.explorer.data

import android.content.Context
import dev.davide.explorer.model.SortBy
import dev.davide.explorer.model.ViewMode
import java.io.File

/**
 * Thin wrapper over SharedPreferences. Every instance talks to the same file, so
 * the panes, the drawer and the activity can each hold their own without drifting.
 */
class AppSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("explorer_settings", Context.MODE_PRIVATE)

    var darkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK, true)
        set(value) = prefs.edit().putBoolean(KEY_DARK, value).apply()

    var sortBy: SortBy
        get() = enumOrDefault(prefs.getString(KEY_SORT, null), SortBy.NAME)
        set(value) = prefs.edit().putString(KEY_SORT, value.name).apply()

    var ascending: Boolean
        get() = prefs.getBoolean(KEY_ASC, true)
        set(value) = prefs.edit().putBoolean(KEY_ASC, value).apply()

    var showHidden: Boolean
        get() = prefs.getBoolean(KEY_HIDDEN, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDDEN, value).apply()

    var viewMode: ViewMode
        get() = enumOrDefault(prefs.getString(KEY_VIEW, null), ViewMode.LIST)
        set(value) = prefs.edit().putString(KEY_VIEW, value.name).apply()

    var includeSystemApps: Boolean
        get() = prefs.getBoolean(KEY_SYSTEM_APPS, false)
        set(value) = prefs.edit().putBoolean(KEY_SYSTEM_APPS, value).apply()

    /** Null when the stored folder no longer exists — an SD card can go away. */
    fun lastDir(pane: Int): File? = prefs.getString("$KEY_LAST_DIR$pane", null)
        ?.let { File(it) }
        ?.takeIf { it.isDirectory && it.canRead() }

    fun setLastDir(pane: Int, dir: File) {
        prefs.edit().putString("$KEY_LAST_DIR$pane", dir.absolutePath).apply()
    }

    /** User-added folders, kept separate from the built-in shortcuts. */
    var bookmarks: List<File>
        get() = prefs.getStringSet(KEY_BOOKMARKS, emptySet())
            .orEmpty()
            .map(::File)
            .filter { it.isDirectory }
            .sortedBy { it.name.lowercase() }
        set(value) = prefs.edit()
            .putStringSet(KEY_BOOKMARKS, value.map { it.absolutePath }.toSet())
            .apply()

    fun isBookmarked(dir: File): Boolean =
        prefs.getStringSet(KEY_BOOKMARKS, emptySet()).orEmpty().contains(dir.absolutePath)

    fun toggleBookmark(dir: File): Boolean {
        val current = prefs.getStringSet(KEY_BOOKMARKS, emptySet()).orEmpty().toMutableSet()
        val added = current.add(dir.absolutePath)
        if (!added) current.remove(dir.absolutePath)
        prefs.edit().putStringSet(KEY_BOOKMARKS, current).apply()
        return added
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, fallback: T): T =
        runCatching { enumValueOf<T>(name ?: "") }.getOrDefault(fallback)

    private companion object {
        const val KEY_DARK = "dark_theme"
        const val KEY_SORT = "sort_by"
        const val KEY_ASC = "sort_ascending"
        const val KEY_HIDDEN = "show_hidden"
        const val KEY_VIEW = "view_mode"
        const val KEY_SYSTEM_APPS = "include_system_apps"
        const val KEY_LAST_DIR = "last_dir_"
        const val KEY_BOOKMARKS = "bookmarks"
    }
}
