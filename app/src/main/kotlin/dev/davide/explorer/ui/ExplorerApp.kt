package dev.davide.explorer.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dev.davide.explorer.data.FileOps
import dev.davide.explorer.data.OpResult
import dev.davide.explorer.data.Apps
import dev.davide.explorer.data.Archives
import dev.davide.explorer.data.AppSettings
import dev.davide.explorer.data.InstalledApp
import dev.davide.explorer.data.Storage
import dev.davide.explorer.net.WebServer
import dev.davide.explorer.net.WebServerService
import dev.davide.explorer.net.WebServerState
import dev.davide.explorer.model.Clipboard
import dev.davide.explorer.model.ClipboardMode
import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.FileKind
import dev.davide.explorer.model.RecentFilter
import dev.davide.explorer.model.SortBy
import dev.davide.explorer.model.ViewMode
import dev.davide.explorer.model.VirtualFolder
import dev.davide.explorer.model.isTextEditable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerApp(darkTheme: Boolean, onToggleTheme: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val roots = remember { Storage.roots(context) }
    val settings = remember { AppSettings(context) }
    val panes = remember {
        List(2) { index ->
            PaneState(settings.lastDir(index) ?: Storage.internal(), settings, index)
        }
    }
    // Recomposes the drawer when a bookmark is added or removed.
    var userBookmarks by remember { mutableStateOf(settings.bookmarks) }
    val pagerState = rememberPagerState(pageCount = { panes.size })
    val pane = panes[pagerState.currentPage]

    var clipboard by remember { mutableStateOf<Clipboard?>(null) }
    var editing by remember { mutableStateOf<File?>(null) }
    var viewingImage by remember { mutableStateOf<FileItem?>(null) }
    var showWifiDialog by remember { mutableStateOf(false) }
    var analyzing by remember { mutableStateOf(false) }

    // Dialog / sheet state
    var sheetItem by remember { mutableStateOf<FileItem?>(null) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var propsTarget by remember { mutableStateOf<FileItem?>(null) }
    var deleteTargets by remember { mutableStateOf<List<File>?>(null) }
    var installConsent by remember { mutableStateOf<FileItem?>(null) }
    var appSheetItem by remember { mutableStateOf<InstalledApp?>(null) }
    var appSaveTarget by remember { mutableStateOf<InstalledApp?>(null) }
    var extractTarget by remember { mutableStateOf<FileItem?>(null) }
    var extractPickerFor by remember { mutableStateOf<FileItem?>(null) }
    var compressSources by remember { mutableStateOf<List<File>?>(null) }
    var pendingInstall by remember { mutableStateOf<FileItem?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showNewFile by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var showFolderPicker by remember { mutableStateOf<ClipboardMode?>(null) }
    var pendingPaste by remember { mutableStateOf<Pair<File, Int>?>(null) }
    var overflowOpen by remember { mutableStateOf(false) }
    var selectionOverflowOpen by remember { mutableStateOf(false) }
    var fabOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { panes.forEach { it.refresh() } }

    suspend fun refreshAll() = panes.forEach { it.refresh() }

    fun report(result: OpResult, successMessage: String) {
        scope.launch {
            refreshAll()
            snackbar.showSnackbar(result.message ?: successMessage)
        }
    }

    fun contentUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /**
     * Hands the APK to the system package installer. Two things have to be true or
     * Android just swallows the intent: the manifest declares REQUEST_INSTALL_PACKAGES,
     * and the user has granted Explorer the per-app "install unknown apps" consent.
     * Only the second one can fail at runtime, so check it and ask.
     */
    fun installApk(item: FileItem) {
        // .apks / .xapk are split-APK bundles — a plain ACTION_VIEW cannot install them.
        if (item.extension != "apk") {
            scope.launch {
                snackbar.showSnackbar(
                    "Explorer can only install single .apk files, not .${item.extension} bundles"
                )
            }
            return
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            installConsent = item
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                // No chooser: the read grant has to reach the installer intact.
                setDataAndType(contentUri(item.file), FileOps.mimeType(item))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("This device has no package installer") }
        } catch (e: Exception) {
            scope.launch { snackbar.showSnackbar(e.message ?: "Could not install this APK") }
        }
    }

    fun openExternally(item: FileItem) {
        if (item.kind == FileKind.APK) {
            installApk(item)
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri(item.file), FileOps.mimeType(item))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open ${item.name}"))
        } catch (e: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("No app can open .${item.extension} files") }
        } catch (e: Exception) {
            scope.launch { snackbar.showSnackbar(e.message ?: "Could not open this file") }
        }
    }

    // Returning from the unknown-sources screen: re-check the real permission
    // (the result code says nothing useful) and pick the install back up.
    val unknownSourcesSettings = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val item = pendingInstall ?: return@rememberLauncherForActivityResult
        pendingInstall = null
        if (context.packageManager.canRequestPackageInstalls()) {
            installApk(item)
        } else {
            scope.launch { snackbar.showSnackbar("Install permission was not granted") }
        }
    }

    fun share(files: List<File>) {
        try {
            val uris = ArrayList(files.filter { it.isFile }.map { contentUri(it) })
            if (uris.isEmpty()) {
                scope.launch { snackbar.showSnackbar("Folders cannot be shared") }
                return
            }
            val intent = Intent().apply {
                if (uris.size == 1) {
                    action = Intent.ACTION_SEND
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                } else {
                    action = Intent.ACTION_SEND_MULTIPLE
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
                type = "*/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share"))
        } catch (e: Exception) {
            scope.launch { snackbar.showSnackbar(e.message ?: "Could not share") }
        }
    }

    /**
     * Copies the base APK into the cache under a readable name, then hands that to
     * the share sheet. Sharing app.sourceDir directly would put "base.apk" in every
     * message, and split installs need the warning anyway.
     */
    fun shareApp(app: InstalledApp) {
        scope.launch {
            snackbar.showSnackbar(
                if (app.hasSplits) "Bundling ${app.label} and its splits…"
                else "Preparing ${app.label}…"
            )
            val result = withContext(Dispatchers.IO) {
                Apps.clearExports(context)
                Apps.export(context, app)
            }
            result.fold(
                onSuccess = { file ->
                    try {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_STREAM, contentUri(file))
                            // .apks is not a package archive; octet-stream keeps
                            // every share target willing to accept it.
                            type = if (app.hasSplits) "application/octet-stream"
                            else "application/vnd.android.package-archive"
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Send ${app.label}"))
                    } catch (e: Exception) {
                        snackbar.showSnackbar(e.message ?: "Could not share this app")
                    }
                },
                onFailure = { snackbar.showSnackbar(it.message ?: "Could not read the APK") },
            )
        }
    }

    fun saveApp(app: InstalledApp, dest: File) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { Apps.saveTo(app, dest) }
            refreshAll()
            snackbar.showSnackbar(result.message ?: "Saved ${app.fileName}")
        }
    }

    fun launchApp(app: InstalledApp) {
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
        if (intent == null) {
            scope.launch { snackbar.showSnackbar("${app.label} has no launcher screen") }
            return
        }
        try {
            context.startActivity(intent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        } catch (e: Exception) {
            scope.launch { snackbar.showSnackbar(e.message ?: "Could not open ${app.label}") }
        }
    }

    fun appInfo(app: InstalledApp) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${app.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (e: Exception) {
            scope.launch { snackbar.showSnackbar(e.message ?: "Could not open app info") }
        }
    }

    fun extractTo(item: FileItem, dest: File) {
        scope.launch {
            snackbar.showSnackbar("Extracting ${item.name}…")
            val result = withContext(Dispatchers.IO) { Archives.extract(item.file, dest) }
            refreshAll()
            snackbar.showSnackbar(
                result.message ?: "Extracted ${result.done} item${if (result.done == 1) "" else "s"}"
            )
        }
    }

    /** Unpacks into a sibling folder named after the archive, like every desktop
     *  manager does, rather than spraying entries across the current folder. */
    fun extractHere(item: FileItem) {
        val dest = FileOps.uniqueTarget(item.file.parentFile ?: pane.dir, item.baseName)
        extractTo(item, dest)
    }

    fun compress(sources: List<File>, name: String) {
        scope.launch {
            val target = FileOps.uniqueTarget(pane.dir, if (name.endsWith(".zip")) name else "$name.zip")
            snackbar.showSnackbar("Compressing ${sources.size} item${if (sources.size == 1) "" else "s"}…")
            val result = withContext(Dispatchers.IO) { Archives.compress(sources, target) }
            pane.clearSelection()
            refreshAll()
            snackbar.showSnackbar(result.message ?: "Created ${target.name}")
        }
    }

    // Android 13+ hides the ongoing notification without this; the server still runs.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { WebServerService.start(context) }

    fun startWifiTransfer() {
        if (WebServer.localAddress() == null) {
            scope.launch { snackbar.showSnackbar("Not connected to Wi-Fi") }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            WebServerService.start(context)
        }
    }

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Explorer", text))
        scope.launch { snackbar.showSnackbar("Address copied") }
    }

    fun toggleBookmark(dir: File) {
        val added = settings.toggleBookmark(dir)
        userBookmarks = settings.bookmarks
        scope.launch {
            snackbar.showSnackbar(
                if (added) "Bookmarked ${dir.name}" else "Removed ${dir.name} from bookmarks"
            )
        }
    }

    fun openItem(item: FileItem) {
        if (item.isDirectory) {
            scope.launch { pane.navigateTo(item.file) }
        } else if (item.kind == FileKind.IMAGE) {
            viewingImage = item
        } else if (item.isTextEditable()) {
            editing = item.file
        } else {
            openExternally(item)
        }
    }

    fun stash(mode: ClipboardMode, files: List<File> = pane.selectedFiles) {
        if (files.isEmpty()) return
        clipboard = Clipboard(files, mode)
        pane.clearSelection()
        scope.launch {
            snackbar.showSnackbar(
                "${files.size} item${if (files.size == 1) "" else "s"} ready to " +
                    if (mode == ClipboardMode.MOVE) "move" else "copy"
            )
        }
    }

    fun performTransfer(items: List<File>, mode: ClipboardMode, dest: File, overwrite: Boolean) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                if (mode == ClipboardMode.MOVE) FileOps.move(items, dest, overwrite)
                else FileOps.copy(items, dest, overwrite)
            }
            if (mode == ClipboardMode.MOVE && result.ok) clipboard = null
            if (mode == ClipboardMode.COPY && result.ok) clipboard = null
            val verb = if (mode == ClipboardMode.MOVE) "Moved" else "Copied"
            report(result, "$verb ${result.done} item${if (result.done == 1) "" else "s"}")
        }
    }

    /** Paste, asking about name clashes first. */
    fun paste(dest: File) {
        val cb = clipboard ?: return
        val conflicts = cb.items.count { File(dest, it.name).exists() }
        if (conflicts > 0) pendingPaste = dest to conflicts
        else performTransfer(cb.items, cb.mode, dest, overwrite = false)
    }

    /**
     * The other half of a dual-pane manager: push the selection straight across
     * instead of round-tripping through a folder picker.
     */
    fun sendToOtherPane(mode: ClipboardMode) {
        val other = panes[(pagerState.currentPage + 1) % panes.size]
        if (other.virtual != null) {
            scope.launch { snackbar.showSnackbar("The other pane is not showing a folder") }
            return
        }
        if (other.dir.absolutePath == pane.dir.absolutePath) {
            scope.launch { snackbar.showSnackbar("Both panes are in the same folder") }
            return
        }
        val files = pane.selectedFiles
        pane.clearSelection()
        performTransfer(files, mode, other.dir, overwrite = false)
    }

    fun moveSelectionTo(dest: File, mode: ClipboardMode) {
        val files = pane.selectedFiles
        pane.clearSelection()
        performTransfer(files, mode, dest, overwrite = false)
    }

    // ---- navigation ---------------------------------------------------------

    BackHandler {
        scope.launch {
            when {
                drawerState.isOpen -> drawerState.close()
                fabOpen -> fabOpen = false
                !pane.goBack() -> (context as? Activity)?.finish()
            }
        }
    }

    viewingImage?.let { item ->
        val images = pane.visibleItems.filter { it.kind == FileKind.IMAGE }
        ImageViewerScreen(
            images = images,
            startIndex = images.indexOfFirst { it.path == item.path }.coerceAtLeast(0),
            onClose = { viewingImage = null },
            onShare = { share(listOf(it.file)) },
        )
        return
    }

    if (analyzing) {
        StorageAnalyzerScreen(
            roots = roots,
            showHidden = pane.showHidden,
            onClose = { analyzing = false },
            onOpenFolder = { dir ->
                analyzing = false
                scope.launch { pane.navigateTo(dir) }
            },
        )
        return
    }

    editing?.let { file ->
        TextEditorScreen(file = file, onClose = {
            editing = null
            scope.launch { refreshAll() }
        })
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !pane.inSelectionMode,
        drawerContent = {
            DrawerContent(
                roots = roots,
                currentDir = pane.dir,
                darkTheme = darkTheme,
                userBookmarks = userBookmarks,
                onRemoveBookmark = { dir -> toggleBookmark(dir) },
                activeVirtual = pane.virtual,
                onToggleTheme = onToggleTheme,
                onNavigate = { dir ->
                    scope.launch {
                        drawerState.close()
                        pane.navigateTo(dir)
                    }
                },
                onShowVirtual = { kind ->
                    scope.launch {
                        drawerState.close()
                        // Apps come from the package manager, the rest scan storage.
                        val scanRoots =
                            if (kind == VirtualFolder.APPS) emptyList() else roots.map { it.dir }
                        pane.showVirtual(kind, scanRoots, context)
                    }
                },
                wifiRunning = WebServerState.running,
                onWifiTransfer = {
                    scope.launch { drawerState.close() }
                    showWifiDialog = true
                },
                onAnalyzeStorage = {
                    scope.launch { drawerState.close() }
                    analyzing = true
                },
            )
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (pane.inSelectionMode) {
                    SelectionBar(
                        count = pane.selection.size,
                        singleItem = pane.visibleItems.firstOrNull { it.path in pane.selection }
                            .takeIf { pane.selection.size == 1 },
                        overflowOpen = selectionOverflowOpen,
                        onOverflowChange = { selectionOverflowOpen = it },
                        onClose = { pane.clearSelection() },
                        onCopy = { stash(ClipboardMode.COPY) },
                        onCut = { stash(ClipboardMode.MOVE) },
                        onDelete = { deleteTargets = pane.selectedFiles },
                        onRename = { item -> renameTarget = item },
                        onMoveTo = { showFolderPicker = ClipboardMode.MOVE },
                        onCopyTo = { showFolderPicker = ClipboardMode.COPY },
                        onSelectAll = { pane.selectAll() },
                        onShare = { share(pane.selectedFiles) },
                        onCompress = { compressSources = pane.selectedFiles },
                        onSendToOtherPane = { mode -> sendToOtherPane(mode) },
                        onProperties = { item -> propsTarget = item },
                    )
                } else {
                    BrowseBar(
                        pane = pane,
                        overflowOpen = overflowOpen,
                        onOverflowChange = { overflowOpen = it },
                        onMenu = { scope.launch { drawerState.open() } },
                        onSort = { showSort = true },
                        onRefresh = { scope.launch { refreshAll() } },
                        onSelectAll = { pane.selectAll() },
                        onDeepSearch = { term -> scope.launch { pane.searchBelow(term) } },
                        onContentSearch = { term ->
                            scope.launch { pane.searchContentBelow(term) }
                        },
                        onToggleHidden = {
                            scope.launch {
                                if (pane.virtual == VirtualFolder.APPS) {
                                    pane.setIncludeSystemApps(!pane.includeSystemApps)
                                } else {
                                    pane.setShowHidden(!pane.showHidden)
                                }
                            }
                        },
                    )
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = clipboard != null && !pane.inSelectionMode && pane.virtual == null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    clipboard?.let { cb ->
                        ClipboardBar(
                            clipboard = cb,
                            onPaste = { paste(pane.dir) },
                            onCancel = { clipboard = null },
                        )
                    }
                }
            },
            floatingActionButton = {
                // Nothing here can target a scanned listing — it has no directory.
                if (!pane.inSelectionMode && pane.virtual == null) {
                    ExpandableFab(
                        open = fabOpen,
                        hasClipboard = clipboard != null,
                        onToggle = { fabOpen = !fabOpen },
                        onNewFolder = { fabOpen = false; showNewFolder = true },
                        onNewFile = { fabOpen = false; showNewFile = true },
                        onPaste = { fabOpen = false; paste(pane.dir) },
                    )
                }
            },
        ) { padding ->
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                userScrollEnabled = !panes.any { it.inSelectionMode },
            ) { page ->
                PaneScreen(
                    pane = panes[page],
                    roots = roots,
                    paneLabel = "${page + 1}/${panes.size}",
                    contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 88.dp),
                    onOpen = { item ->
                        if (page == pagerState.currentPage) openItem(item)
                    },
                    onNavigate = { dir -> scope.launch { panes[page].navigateTo(dir) } },
                    onItemMenu = { item -> sheetItem = item },
                    onAppOpen = { app -> if (page == pagerState.currentPage) launchApp(app) },
                    onAppMenu = { app -> appSheetItem = app },
                    onSelectRedundant = { panes[page].selectRedundantDuplicates() },
                    onRecentFilter = { filter ->
                        scope.launch { panes[page].setRecentFilter(filter) }
                    },
                )
            }
        }
    }

    // ---- sheets & dialogs ---------------------------------------------------

    sheetItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { sheetItem = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            ItemSheet(
                item = item,
                onOpen = { sheetItem = null; openItem(item) },
                onOpenWith = { sheetItem = null; openExternally(item) },
                onExtract = { sheetItem = null; extractTarget = item },
                bookmarked = settings.isBookmarked(item.file),
                onToggleBookmark = { sheetItem = null; toggleBookmark(item.file) },
                onEditText = { sheetItem = null; editing = item.file },
                onRename = { sheetItem = null; renameTarget = item },
                onCopy = { sheetItem = null; stash(ClipboardMode.COPY, listOf(item.file)) },
                onCut = { sheetItem = null; stash(ClipboardMode.MOVE, listOf(item.file)) },
                onDelete = { sheetItem = null; deleteTargets = listOf(item.file) },
                onShare = { sheetItem = null; share(listOf(item.file)) },
                onProperties = { sheetItem = null; propsTarget = item },
            )
        }
    }

    appSheetItem?.let { app ->
        ModalBottomSheet(
            onDismissRequest = { appSheetItem = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            AppSheet(
                app = app,
                onSend = { appSheetItem = null; shareApp(app) },
                onSave = { appSheetItem = null; appSaveTarget = app },
                onOpen = { appSheetItem = null; launchApp(app) },
                onInfo = { appSheetItem = null; appInfo(app) },
            )
        }
    }

    if (showWifiDialog) {
        WifiTransferDialog(
            running = WebServerState.running,
            url = WebServerState.url,
            onStart = { startWifiTransfer() },
            onStop = { WebServerService.stop(context) },
            onCopy = { copyToClipboard(it) },
            onDismiss = { showWifiDialog = false },
        )
    }

    extractTarget?.let { item ->
        ExtractDialog(
            item = item,
            onDismiss = { extractTarget = null },
            onHere = { extractTarget = null; extractHere(item) },
            onChoose = { extractTarget = null; extractPickerFor = item },
        )
    }

    extractPickerFor?.let { item ->
        FolderPickerDialog(
            startDir = pane.dir,
            title = "Extract ${item.name} to…",
            confirmLabel = "Extract here",
            onDismiss = { extractPickerFor = null },
            onConfirm = { dest ->
                extractPickerFor = null
                extractTo(item, dest)
            },
        )
    }

    compressSources?.let { sources ->
        TextInputDialog(
            title = "Compress ${sources.size} item${if (sources.size == 1) "" else "s"}",
            label = "Archive name",
            initial = Archives.defaultName(sources),
            confirmLabel = "Compress",
            onDismiss = { compressSources = null },
            onConfirm = { name ->
                compressSources = null
                compress(sources, name)
            },
        )
    }

    appSaveTarget?.let { app ->
        FolderPickerDialog(
            startDir = pane.dir,
            title = "Save ${app.fileName}",
            confirmLabel = "Save here",
            onDismiss = { appSaveTarget = null },
            onConfirm = { dest ->
                appSaveTarget = null
                saveApp(app, dest)
            },
        )
    }

    renameTarget?.let { item ->
        RenameDialog(
            item = item,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) { FileOps.rename(item.file, newName) }
                    pane.clearSelection()
                    report(result, "Renamed to $newName")
                }
            },
        )
    }

    installConsent?.let { item ->
        InstallConsentDialog(
            item = item,
            onDismiss = { installConsent = null },
            onOpenSettings = {
                installConsent = null
                pendingInstall = item
                unknownSourcesSettings.launch(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            },
        )
    }

    propsTarget?.let { item ->
        PropertiesDialog(item = item, onDismiss = { propsTarget = null })
    }

    deleteTargets?.let { files ->
        DeleteConfirmDialog(
            files = files,
            onDismiss = { deleteTargets = null },
            onConfirm = {
                deleteTargets = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) { FileOps.delete(files) }
                    pane.clearSelection()
                    report(result, "Deleted ${result.done} item${if (result.done == 1) "" else "s"}")
                }
            },
        )
    }

    if (showNewFolder) {
        TextInputDialog(
            title = "New folder",
            label = "Folder name",
            onDismiss = { showNewFolder = false },
            onConfirm = { name ->
                showNewFolder = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) { FileOps.createFolder(pane.dir, name) }
                    report(result, "Created $name")
                }
            },
        )
    }

    if (showNewFile) {
        TextInputDialog(
            title = "New file",
            label = "File name with extension",
            initial = ".txt",
            onDismiss = { showNewFile = false },
            onConfirm = { name ->
                showNewFile = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) { FileOps.createFile(pane.dir, name) }
                    report(result, "Created $name")
                }
            },
        )
    }

    if (showSort) {
        SortDialog(
            current = pane.sortBy,
            ascending = pane.ascending,
            showHidden = pane.showHidden,
            onDismiss = { showSort = false },
            onApply = { by, asc ->
                showSort = false
                scope.launch { pane.setSort(by, asc) }
            },
            onShowHiddenChange = { scope.launch { pane.setShowHidden(it) } },
        )
    }

    showFolderPicker?.let { mode ->
        FolderPickerDialog(
            startDir = pane.dir,
            title = if (mode == ClipboardMode.MOVE) "Move to…" else "Copy to…",
            confirmLabel = if (mode == ClipboardMode.MOVE) "Move here" else "Copy here",
            onDismiss = { showFolderPicker = null },
            onConfirm = { dest ->
                showFolderPicker = null
                moveSelectionTo(dest, mode)
            },
        )
    }

    pendingPaste?.let { (dest, conflicts) ->
        ConflictDialog(
            count = conflicts,
            onDismiss = { pendingPaste = null },
            onKeepBoth = {
                pendingPaste = null
                clipboard?.let { performTransfer(it.items, it.mode, dest, overwrite = false) }
            },
            onOverwrite = {
                pendingPaste = null
                clipboard?.let { performTransfer(it.items, it.mode, dest, overwrite = true) }
            },
        )
    }
}

// ---- top bars ---------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseBar(
    pane: PaneState,
    overflowOpen: Boolean,
    onOverflowChange: (Boolean) -> Unit,
    onMenu: () -> Unit,
    onSort: () -> Unit,
    onRefresh: () -> Unit,
    onSelectAll: () -> Unit,
    onToggleHidden: () -> Unit,
    onDeepSearch: (String) -> Unit,
    onContentSearch: (String) -> Unit,
) {
    val searching = pane.query != null
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        navigationIcon = {
            IconButton(onClick = { if (searching) pane.query = null else onMenu() }) {
                Icon(
                    if (searching) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Menu,
                    contentDescription = if (searching) "Close search" else "Open drawer",
                )
            }
        },
        title = {
            if (searching) {
                // Opening search must land the caret in the field, or the keyboard
                // never appears and the user taps a second time to type.
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                BasicTextField(
                    value = pane.query.orEmpty(),
                    onValueChange = { pane.query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { inner ->
                        Box {
                            if (pane.query.isNullOrEmpty()) {
                                Text(
                                    "Filter this folder",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
            } else {
                Column {
                    Text(
                        pane.dir.name.ifEmpty { "/" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        // Apps are not files, so the listing they come from differs.
                        pane.entryCount.let { n -> "$n item${if (n == 1) "" else "s"}" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        actions = {
            if (searching) {
                // The field filters the open folder; these widen it to everything below —
                // by name first, then by what the files actually contain.
                IconButton(
                    onClick = { pane.query?.takeIf { it.isNotBlank() }?.let(onDeepSearch) },
                    enabled = !pane.query.isNullOrBlank(),
                ) {
                    Icon(Icons.Filled.ManageSearch, contentDescription = "Search subfolders")
                }
                IconButton(
                    onClick = { pane.query?.takeIf { it.isNotBlank() }?.let(onContentSearch) },
                    enabled = !pane.query.isNullOrBlank(),
                ) {
                    Icon(Icons.Filled.FindInPage, contentDescription = "Search inside files")
                }
            } else {
                IconButton(onClick = { pane.query = "" }) {
                    Icon(Icons.Filled.Search, contentDescription = "Search")
                }
            }
            IconButton(onClick = {
                pane.changeViewMode(if (pane.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST)
            }) {
                Icon(
                    if (pane.viewMode == ViewMode.LIST) Icons.Filled.GridView else Icons.Filled.ViewList,
                    contentDescription = "Switch view",
                )
            }
            IconButton(onClick = onSort) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort")
            }
            Box {
                IconButton(onClick = { onOverflowChange(true) }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = overflowOpen, onDismissRequest = { onOverflowChange(false) }) {
                    DropdownMenuItem(
                        text = { Text("Select all") },
                        leadingIcon = { Icon(Icons.Filled.SelectAll, null) },
                        onClick = { onOverflowChange(false); onSelectAll() },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (pane.virtual == VirtualFolder.APPS) {
                                    if (pane.includeSystemApps) "Hide system apps" else "Show system apps"
                                } else {
                                    if (pane.showHidden) "Hide hidden files" else "Show hidden files"
                                }
                            )
                        },
                        leadingIcon = { Icon(Icons.Filled.Visibility, null) },
                        onClick = { onOverflowChange(false); onToggleHidden() },
                    )
                    DropdownMenuItem(
                        text = { Text("Refresh") },
                        leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                        onClick = { onOverflowChange(false); onRefresh() },
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(
    count: Int,
    singleItem: FileItem?,
    overflowOpen: Boolean,
    onOverflowChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onRename: (FileItem) -> Unit,
    onMoveTo: () -> Unit,
    onCopyTo: () -> Unit,
    onSelectAll: () -> Unit,
    onShare: () -> Unit,
    onCompress: () -> Unit,
    onSendToOtherPane: (ClipboardMode) -> Unit,
    onProperties: (FileItem) -> Unit,
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
            }
        },
        title = { Text("$count selected", style = MaterialTheme.typography.titleMedium) },
        actions = {
            IconButton(onClick = onCut) {
                Icon(Icons.Filled.ContentCut, contentDescription = "Move")
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete")
            }
            Box {
                IconButton(onClick = { onOverflowChange(true) }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = overflowOpen, onDismissRequest = { onOverflowChange(false) }) {
                    if (singleItem != null) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) },
                            onClick = { onOverflowChange(false); onRename(singleItem) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Copy to other pane") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, null) },
                        onClick = { onOverflowChange(false); onSendToOtherPane(ClipboardMode.COPY) },
                    )
                    DropdownMenuItem(
                        text = { Text("Move to other pane") },
                        leadingIcon = { Icon(Icons.Filled.DriveFileMove, null) },
                        onClick = { onOverflowChange(false); onSendToOtherPane(ClipboardMode.MOVE) },
                    )
                    DropdownMenuItem(
                        text = { Text("Move to…") },
                        leadingIcon = { Icon(Icons.Filled.DriveFileMove, null) },
                        onClick = { onOverflowChange(false); onMoveTo() },
                    )
                    DropdownMenuItem(
                        text = { Text("Copy to…") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                        onClick = { onOverflowChange(false); onCopyTo() },
                    )
                    DropdownMenuItem(
                        text = { Text("Compress to zip") },
                        leadingIcon = { Icon(Icons.Filled.FolderZip, null) },
                        onClick = { onOverflowChange(false); onCompress() },
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(Icons.Filled.Share, null) },
                        onClick = { onOverflowChange(false); onShare() },
                    )
                    DropdownMenuItem(
                        text = { Text("Select all") },
                        leadingIcon = { Icon(Icons.Filled.SelectAll, null) },
                        onClick = { onOverflowChange(false); onSelectAll() },
                    )
                    if (singleItem != null) {
                        DropdownMenuItem(
                            text = { Text("Properties") },
                            leadingIcon = { Icon(Icons.Filled.Info, null) },
                            onClick = { onOverflowChange(false); onProperties(singleItem) },
                        )
                    }
                }
            }
        },
    )
}

// ---- FAB, clipboard bar, item sheet ------------------------------------------

@Composable
private fun ExpandableFab(
    open: Boolean,
    hasClipboard: Boolean,
    onToggle: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onPaste: () -> Unit,
) {
    val rotation by animateFloatAsState(if (open) 45f else 0f, label = "fab")
    Column(horizontalAlignment = Alignment.End) {
        AnimatedVisibility(visible = open, enter = fadeIn(), exit = fadeOut()) {
            Column(horizontalAlignment = Alignment.End) {
                if (hasClipboard) {
                    MiniFab("Paste here", Icons.Filled.ContentPaste, onPaste)
                    Spacer(Modifier.height(10.dp))
                }
                MiniFab("New file", Icons.Filled.NoteAdd, onNewFile)
                Spacer(Modifier.height(10.dp))
                MiniFab("New folder", Icons.Filled.CreateNewFolder, onNewFolder)
                Spacer(Modifier.height(12.dp))
            }
        }
        FloatingActionButton(
            onClick = onToggle,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Actions", modifier = Modifier.rotate(rotation))
        }
    }
}

@Composable
private fun MiniFab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(6.dp),
            tonalElevation = 3.dp,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Icon(icon, contentDescription = label)
        }
    }
}

@Composable
private fun ClipboardBar(clipboard: Clipboard, onPaste: () -> Unit, onCancel: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (clipboard.mode == ClipboardMode.MOVE) Icons.Filled.ContentCut
                else Icons.Filled.ContentCopy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${clipboard.items.size} item${if (clipboard.items.size == 1) "" else "s"} to " +
                        if (clipboard.mode == ClipboardMode.MOVE) "move" else "copy",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    clipboard.items.joinToString(", ") { it.name },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Filled.Close, contentDescription = "Cancel")
            }
            Spacer(Modifier.width(4.dp))
            androidx.compose.material3.Button(onClick = onPaste) { Text("Paste") }
        }
    }
}

@Composable
private fun AppSheet(
    app: InstalledApp,
    onSend: () -> Unit,
    onSave: () -> Unit,
    onOpen: () -> Unit,
    onInfo: () -> Unit,
) {
    Column(Modifier.navigationBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(
                app.label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    if (app.versionName.isNotEmpty()) append("v${app.versionName} · ")
                    append(FileOps.formatSize(app.size))
                    if (app.hasSplits) append(" · ${app.splitDirs.size + 1} parts")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SheetAction(
            label = if (app.hasSplits) "Send bundle (.apks)" else "Send APK",
            icon = Icons.Filled.Share,
            onClick = onSend,
        )
        SheetAction(
            label = if (app.hasSplits) "Save bundle to…" else "Save APK to…",
            icon = Icons.Filled.Save,
            onClick = onSave,
        )
        SheetAction(label = "Open app", icon = Icons.Filled.OpenInNew, onClick = onOpen)
        SheetAction(label = "App info", icon = Icons.Filled.Info, onClick = onInfo)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ItemSheet(
    item: FileItem,
    bookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onOpen: () -> Unit,
    onOpenWith: () -> Unit,
    onExtract: () -> Unit,
    onEditText: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onProperties: () -> Unit,
) {
    Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileIcon(item = item, selected = false)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (item.isDirectory) "Folder"
                    else "${item.kind.label} · ${FileOps.formatSize(item.size)}" +
                        if (item.extension.isNotEmpty()) " · .${item.extension}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        SheetAction("Open", Icons.Filled.OpenInNew, onOpen)
        if (!item.isDirectory) {
            if (Archives.canExtract(item.extension)) {
                SheetAction("Extract…", Icons.Filled.Unarchive, onExtract)
            }
            SheetAction("Edit as text", Icons.Filled.Edit, onEditText)
            SheetAction("Open with…", Icons.Filled.OpenInNew, onOpenWith)
        }
        if (item.isDirectory) {
            SheetAction(
                if (bookmarked) "Remove bookmark" else "Add to bookmarks",
                if (bookmarked) Icons.Filled.BookmarkRemove else Icons.Filled.BookmarkAdd,
                onToggleBookmark,
            )
        }
        SheetAction("Rename", Icons.Filled.DriveFileRenameOutline, onRename)
        SheetAction("Move", Icons.Filled.ContentCut, onCut)
        SheetAction("Copy", Icons.Filled.ContentCopy, onCopy)
        if (!item.isDirectory) SheetAction("Share", Icons.Filled.Share, onShare)
        SheetAction("Delete", Icons.Filled.Delete, onDelete, destructive = true)
        SheetAction("Properties", Icons.Filled.Info, onProperties)
    }
}

@Composable
private fun SheetAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    destructive: Boolean = false,
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(18.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (destructive) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface,
        )
    }
}
