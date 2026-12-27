package dev.davide.explorer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import dev.davide.explorer.data.Apps
import dev.davide.explorer.data.FileOps
import dev.davide.explorer.data.InstalledApp
import dev.davide.explorer.data.AppSettings
import dev.davide.explorer.data.ContentHit
import dev.davide.explorer.data.ContentSearch
import dev.davide.explorer.data.DuplicateGroup
import dev.davide.explorer.data.Duplicates
import dev.davide.explorer.data.Media
import dev.davide.explorer.data.Recents
import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.RecentFilter
import dev.davide.explorer.model.SortBy
import dev.davide.explorer.model.ViewMode
import dev.davide.explorer.model.VirtualFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Everything one panel owns. Solid Explorer keeps two of these side by side and
 * lets you swipe between them, so each pane carries its own history and settings.
 */
class PaneState(
    initialDir: File,
    private val settings: AppSettings? = null,
    private val index: Int = 0,
) {

    var dir by mutableStateOf(initialDir)
        private set

    var items by mutableStateOf<List<FileItem>>(emptyList())
        private set

    var loading by mutableStateOf(false)
        private set

    var selection by mutableStateOf<Set<String>>(emptySet())

    var sortBy by mutableStateOf(settings?.sortBy ?: SortBy.NAME)
        private set

    var ascending by mutableStateOf(settings?.ascending ?: true)
        private set

    var showHidden by mutableStateOf(settings?.showHidden ?: false)
        private set

    var viewMode by mutableStateOf(settings?.viewMode ?: ViewMode.LIST)
        private set

    fun changeViewMode(mode: ViewMode) {
        viewMode = mode
        settings?.viewMode = mode
    }

    /** null = the search field is closed. */
    var query by mutableStateOf<String?>(null)

    /** Non-null while the pane shows a scanned listing rather than [dir]. */
    var virtual by mutableStateOf<VirtualFolder?>(null)
        private set

    private var virtualRoots: List<File> = emptyList()

    /** The term behind a [VirtualFolder.SEARCH] listing. */
    var searchTerm by mutableStateOf("")
        private set

    /** The term behind a [VirtualFolder.CONTENT] listing. */
    var contentTerm by mutableStateOf("")
        private set

    /** Populated only while [virtual] is [VirtualFolder.CONTENT]. */
    var contentHits by mutableStateOf<List<ContentHit>>(emptyList())
        private set

    /** Populated only while [virtual] is [VirtualFolder.DUPLICATES]. */
    var duplicates by mutableStateOf<List<DuplicateGroup>>(emptyList())
        private set

    val reclaimable: Long get() = duplicates.sumOf { it.wasted }

    /** Populated only while [virtual] is [VirtualFolder.APPS]. */
    var apps by mutableStateOf<List<InstalledApp>>(emptyList())
        private set

    var includeSystemApps by mutableStateOf(settings?.includeSystemApps ?: false)
        private set

    /** Narrows a [VirtualFolder.RECENT] listing. Deliberately not persisted. */
    var recentFilter by mutableStateOf(RecentFilter.ALL)
        private set

    private var appContext: Context? = null

    private val backStack = ArrayDeque<File>()

    val inSelectionMode: Boolean get() = selection.isNotEmpty()

    val visibleItems: List<FileItem>
        get() {
            val q = query?.trim()?.lowercase()
            return if (q.isNullOrEmpty()) items
            else items.filter { it.name.lowercase().contains(q) }
        }

    /** Search matches the label or the package name, whichever the user typed. */
    val visibleApps: List<InstalledApp>
        get() {
            val q = query?.trim()?.lowercase()
            return if (q.isNullOrEmpty()) apps
            else apps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }

    /** Row count for the current mode, whichever listing is driving the pane. */
    val entryCount: Int
        get() = if (virtual == VirtualFolder.APPS) apps.size else items.size

    val selectedFiles: List<File>
        get() = items.filter { it.path in selection }.map { it.file }

    suspend fun refresh() {
        loading = true
        // A local copy: `virtual` is observable state, which cannot be smart-cast.
        val mode = virtual
        items = withContext(Dispatchers.IO) {
            when (mode) {
                null -> FileOps.list(dir, showHidden, sortBy, ascending)
                VirtualFolder.RECENT -> FileOps.sort(
                    Recents.load(appContext, virtualRoots, showHidden, recentFilter),
                    sortBy,
                    ascending,
                )
                VirtualFolder.IMAGES, VirtualFolder.VIDEOS,
                VirtualFolder.AUDIO, VirtualFolder.DOCUMENTS -> FileOps.sort(
                    Media.load(appContext, virtualRoots, showHidden, mode),
                    sortBy,
                    ascending,
                )
                VirtualFolder.APKS ->
                    FileOps.sort(FileOps.findApks(virtualRoots, showHidden), sortBy, ascending)
                VirtualFolder.APPS -> emptyList() // apps are not files; loaded below
                VirtualFolder.SEARCH ->
                    FileOps.sort(FileOps.search(virtualRoots, showHidden, searchTerm), sortBy, ascending)
                VirtualFolder.CONTENT -> emptyList() // grouped by file; loaded below
                VirtualFolder.DUPLICATES -> emptyList() // grouped; loaded below
            }
        }

        if (mode == VirtualFolder.DUPLICATES) {
            val found = withContext(Dispatchers.IO) { Duplicates.find(virtualRoots, showHidden) }
            duplicates = found
            // Flatten into `items` too, so selection, delete and share keep working.
            items = found.flatMap { it.files }
        } else if (duplicates.isNotEmpty()) {
            duplicates = emptyList()
        }

        if (mode == VirtualFolder.CONTENT) {
            val found = withContext(Dispatchers.IO) {
                ContentSearch.find(virtualRoots, showHidden, contentTerm)
            }
            contentHits = found
            items = found.map { it.item }
        } else if (contentHits.isNotEmpty()) {
            contentHits = emptyList()
        }

        if (mode == VirtualFolder.APPS) {
            val context = appContext
            apps = if (context == null) emptyList() else withContext(Dispatchers.IO) {
                Apps.sort(Apps.installed(context, includeSystemApps), appSortKey(), ascending)
            }
        } else if (apps.isNotEmpty()) {
            apps = emptyList()
        }

        // Drop selections for files that vanished.
        val alive = items.map { it.path }.toSet()
        if (selection.isNotEmpty()) selection = selection.intersect(alive)
        loading = false
    }

    /** The file sort menu has no "package" option, so TYPE stands in for it. */
    private fun appSortKey(): Apps.SortKey = when (sortBy) {
        SortBy.NAME -> Apps.SortKey.NAME
        SortBy.SIZE -> Apps.SortKey.SIZE
        SortBy.DATE -> Apps.SortKey.DATE
        SortBy.TYPE -> Apps.SortKey.PACKAGE
    }

    suspend fun setIncludeSystemApps(value: Boolean) {
        includeSystemApps = value
        settings?.includeSystemApps = value
        if (virtual == VirtualFolder.APPS) refresh()
    }

    suspend fun setRecentFilter(value: RecentFilter) {
        recentFilter = value
        if (virtual == VirtualFolder.RECENT) refresh()
    }

    /** Recursive search rooted at the folder currently open. */
    suspend fun searchBelow(term: String) {
        if (term.isBlank()) return
        searchTerm = term
        query = null
        showVirtual(VirtualFolder.SEARCH, listOf(dir))
    }

    /** Grep for [term] in the text files below the folder currently open. */
    suspend fun searchContentBelow(term: String) {
        if (term.isBlank()) return
        contentTerm = term
        query = null
        showVirtual(VirtualFolder.CONTENT, listOf(dir))
    }

    /** Swaps the pane over to a scanned listing; [goBack] returns to the real folder. */
    suspend fun showVirtual(kind: VirtualFolder, scanRoots: List<File>, context: Context? = null) {
        if (virtual == null) backStack.addLast(dir)
        virtual = kind
        virtualRoots = scanRoots
        if (context != null) appContext = context.applicationContext
        // A saved NAME sort would render "Recent" alphabetically, which defeats it.
        // Overridden in memory only — [applySortPreference] puts the choice back.
        if (kind == VirtualFolder.RECENT) {
            sortBy = SortBy.DATE
            ascending = false
            recentFilter = RecentFilter.ALL
        }
        clearSelection()
        query = null
        refresh()
    }

    /** Restores the persisted sort after a virtual listing borrowed it. */
    private fun applySortPreference() {
        sortBy = settings?.sortBy ?: SortBy.NAME
        ascending = settings?.ascending ?: true
    }

    suspend fun navigateTo(target: File, remember: Boolean = true) {
        if (!target.isDirectory) return
        // Leaving virtual mode: the pre-scan folder is already on the stack.
        if (remember && virtual == null && target.absolutePath != dir.absolutePath) {
            backStack.addLast(dir)
        }
        virtual = null
        applySortPreference()
        dir = target
        settings?.setLastDir(index, target)
        clearSelection()
        query = null
        refresh()
    }

    /** Returns false when there is nowhere left to go, so the activity can finish. */
    suspend fun goBack(): Boolean {
        if (inSelectionMode) {
            clearSelection()
            return true
        }
        if (query != null) {
            query = null
            return true
        }
        if (virtual != null) {
            virtual = null
            applySortPreference()
            clearSelection()
            if (backStack.isNotEmpty()) dir = backStack.removeLast()
            refresh()
            return true
        }
        if (backStack.isNotEmpty()) {
            val previous = backStack.removeLast()
            dir = previous
            clearSelection()
            refresh()
            return true
        }
        val parent = dir.parentFile
        return if (parent != null && parent.canRead()) {
            navigateTo(parent, remember = false)
            true
        } else {
            false
        }
    }

    suspend fun goUp() {
        dir.parentFile?.let { navigateTo(it) }
    }

    suspend fun setSort(by: SortBy, asc: Boolean) {
        sortBy = by
        ascending = asc
        settings?.sortBy = by
        settings?.ascending = asc
        if (virtual == VirtualFolder.APPS) apps = Apps.sort(apps, appSortKey(), asc)
        else items = FileOps.sort(items, by, asc)
    }

    suspend fun setShowHidden(value: Boolean) {
        showHidden = value
        settings?.showHidden = value
        refresh()
    }

    fun toggleSelection(item: FileItem) {
        selection = if (item.path in selection) selection - item.path else selection + item.path
    }

    /** Every copy except the oldest in each group — the safe default to delete. */
    fun selectRedundantDuplicates() {
        selection = duplicates.flatMap { it.files.drop(1) }.map { it.path }.toSet()
    }

    fun selectAll() {
        selection = visibleItems.map { it.path }.toSet()
    }

    fun clearSelection() {
        selection = emptySet()
    }
}
