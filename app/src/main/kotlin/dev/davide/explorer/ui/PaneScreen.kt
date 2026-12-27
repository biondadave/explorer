package dev.davide.explorer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.davide.explorer.data.ContentSearch
import dev.davide.explorer.data.FileOps
import dev.davide.explorer.data.InstalledApp
import dev.davide.explorer.data.LineMatch
import dev.davide.explorer.data.Media
import dev.davide.explorer.data.Recents
import dev.davide.explorer.data.Storage
import dev.davide.explorer.data.StorageRoot
import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.RecentFilter
import dev.davide.explorer.model.ViewMode
import dev.davide.explorer.model.VirtualFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Chevron-separated, horizontally scrollable path bar. */
@Composable
fun BreadcrumbBar(
    dir: File,
    roots: List<StorageRoot>,
    paneLabel: String,
    onCrumb: (File) -> Unit,
) {
    val crumbs = remember(dir.absolutePath, roots) { Storage.displayPath(dir, roots) }
    val scroll = rememberScrollState()

    LaunchedEffect(dir.absolutePath) { scroll.animateScrollTo(scroll.maxValue) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scroll)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            crumbs.forEachIndexed { index, (label, target) ->
                val last = index == crumbs.lastIndex
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (last) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !last) { onCrumb(target) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                if (!last) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        // Which of the two panels you are looking at.
        Text(
            paneLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * Stands in for the breadcrumb while a scanned listing is on screen — there is no
 * single path to show, so name the category and how much it found instead.
 */
@Composable
fun VirtualHeaderBar(icon: ImageVector, label: String, detail: String, paneLabel: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            detail,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            paneLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** File name with the extension tinted, so it always reads as a separate part. */
@Composable
private fun fileNameText(item: FileItem) = buildAnnotatedString {
    val ext = item.extension
    if (ext.isEmpty()) {
        append(item.name)
    } else {
        append(item.baseName)
        withStyle(SpanStyle(color = item.kind.color, fontWeight = FontWeight.Medium)) {
            append(".$ext")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    item: FileItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit,
    /** Replaces the date in the subtitle — Recent puts the date in its group header. */
    sourceLabel: String? = null,
) {
    var childCount by remember(item.path) { mutableStateOf(-1) }
    LaunchedEffect(item.path) {
        if (item.isDirectory) {
            childCount = withContext(Dispatchers.IO) { FileOps.childCount(item.file) }
        }
    }

    val trailing = sourceLabel ?: FileOps.formatDate(item.lastModified)
    val subtitle = if (item.isDirectory) {
        val count = if (childCount < 0) "…" else "$childCount"
        "$count item${if (childCount == 1) "" else "s"} · $trailing"
    } else {
        "${FileOps.formatSize(item.size)} · $trailing"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(item = item, selected = selected)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                fileNameText(item),
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (item.isHidden) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!selectionMode) {
            IconButton(onClick = onMenu, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = "More options for ${item.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridCell(
    item: FileItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 12.dp, horizontal = 6.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FileIcon(item = item, selected = selected, size = 54.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            fileNameText(item),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.heightIn(min = 32.dp),
        )
        Text(
            if (item.isDirectory) "folder" else FileOps.formatSize(item.size),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Rasterises a package icon at [px] square. Adaptive icons are Drawables with no
 * intrinsic bitmap, so drawing them onto a canvas is the only reliable route.
 */
private fun loadAppIcon(context: Context, packageName: String, px: Int): ImageBitmap? =
    runCatching {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, px, px)
        drawable.draw(Canvas(bitmap))
        bitmap.asImageBitmap()
    }.getOrNull()

@Composable
fun AppRow(app: InstalledApp, onClick: () -> Unit, onMenu: () -> Unit) {
    val context = LocalContext.current
    // Loaded per row so a 300-app list does not rasterise 300 icons up front.
    var icon by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(app.packageName) {
        icon = withContext(Dispatchers.IO) { loadAppIcon(context, app.packageName, 128) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            val bitmap = icon
            if (bitmap != null) {
                Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(40.dp))
            } else {
                Icon(
                    Icons.Filled.Android,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                app.label,
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    if (app.versionName.isNotEmpty()) append("v${app.versionName} · ")
                    append(FileOps.formatSize(app.size))
                    if (app.hasSplits) append(" · split")
                    if (app.system) append(" · system")
                },
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onMenu, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = "More options for ${app.label}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun DuplicateGroupHeader(group: dev.davide.explorer.data.DuplicateGroup, number: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "#$number · ${group.files.size} copies · ${FileOps.formatSize(group.size)} each",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${FileOps.formatSize(group.wasted)} wasted",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * One grep hit under its file: line number, then the line with the term picked out.
 * Monospace, because a matched line is nearly always code or a log.
 */
@Composable
private fun MatchLine(match: LineMatch, onClick: () -> Unit) {
    val highlight = MaterialTheme.colorScheme.primary
    val text = buildAnnotatedString {
        append(match.text)
        val start = match.start.coerceIn(0, match.text.length)
        val end = match.end.coerceIn(start, match.text.length)
        if (end > start) {
            addStyle(
                SpanStyle(
                    color = highlight,
                    fontWeight = FontWeight.Bold,
                    background = highlight.copy(alpha = 0.18f),
                ),
                start,
                end,
            )
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 70.dp, end = 14.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            "${match.line}",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(38.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Narrows the Recent listing without touching the name-search field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecentFilterRow(selected: RecentFilter, onSelect: (RecentFilter) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(RecentFilter.entries, key = { it.name }) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** "Today" / "Yesterday" / … above each run of rows in the Recent listing. */
@Composable
private fun DayHeader(label: String) {
    Text(
        label.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

private fun VirtualFolder.icon(): ImageVector = when (this) {
    VirtualFolder.RECENT -> Icons.Filled.History
    VirtualFolder.IMAGES -> Icons.Filled.Image
    VirtualFolder.VIDEOS -> Icons.Filled.Movie
    VirtualFolder.AUDIO -> Icons.Filled.MusicNote
    VirtualFolder.DOCUMENTS -> Icons.Filled.Description
    VirtualFolder.APKS -> Icons.Filled.Android
    VirtualFolder.APPS -> Icons.Filled.Apps
    VirtualFolder.SEARCH -> Icons.Filled.ManageSearch
    VirtualFolder.CONTENT -> Icons.Filled.FindInPage
    VirtualFolder.DUPLICATES -> Icons.Filled.ContentCopy
}

/** One of the two swipeable panels: path bar + listing. */
@Composable
fun PaneScreen(
    pane: PaneState,
    roots: List<StorageRoot>,
    paneLabel: String,
    contentPadding: PaddingValues,
    onOpen: (FileItem) -> Unit,
    onNavigate: (File) -> Unit,
    onItemMenu: (FileItem) -> Unit,
    onAppOpen: (InstalledApp) -> Unit,
    onAppMenu: (InstalledApp) -> Unit,
    onSelectRedundant: () -> Unit,
    onRecentFilter: (RecentFilter) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val virtual = pane.virtual
        if (virtual != null) {
            val count = if (virtual == VirtualFolder.APPS) pane.apps.size else pane.items.size
            VirtualHeaderBar(
                icon = virtual.icon(),
                label = when (virtual) {
                    VirtualFolder.SEARCH -> "\"${pane.searchTerm}\""
                    VirtualFolder.CONTENT -> "\"${pane.contentTerm}\" in files"
                    else -> virtual.label
                },
                detail = when {
                    pane.loading -> if (virtual == VirtualFolder.APPS) "loading…" else "scanning…"
                    virtual == VirtualFolder.DUPLICATES -> {
                        val n = pane.duplicates.size
                        "$n group${if (n == 1) "" else "s"} · " +
                            "${FileOps.formatSize(pane.reclaimable)} reclaimable"
                    }
                    virtual == VirtualFolder.APPS -> "$count installed"
                    virtual == VirtualFolder.RECENT && count >= Recents.LIMIT ->
                        "newest $count"
                    virtual == VirtualFolder.RECENT -> "$count recent"
                    virtual == VirtualFolder.SEARCH && count >= FileOps.SEARCH_LIMIT ->
                        "first $count matches"
                    virtual == VirtualFolder.SEARCH -> "$count match${if (count == 1) "" else "es"}"
                    virtual == VirtualFolder.CONTENT -> {
                        val hits = pane.contentHits.sumOf { it.total }
                        val prefix = if (count >= ContentSearch.FILE_LIMIT) "first " else ""
                        "$hits in $prefix$count file${if (count == 1) "" else "s"}"
                    }
                    virtual.isMediaCollection && count >= Media.LIMIT -> "newest $count"
                    else -> "$count found"
                },
                paneLabel = paneLabel,
            )
        } else {
            BreadcrumbBar(dir = pane.dir, roots = roots, paneLabel = paneLabel, onCrumb = onNavigate)
        }

        if (virtual == VirtualFolder.RECENT) {
            RecentFilterRow(selected = pane.recentFilter, onSelect = onRecentFilter)
        }

        if (pane.loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        }

        if (virtual == VirtualFolder.DUPLICATES) {
            if (pane.duplicates.isEmpty() && !pane.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No duplicates found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding,
                ) {
                    item(key = "dup-actions") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onSelectRedundant) {
                                Text("Select every copy but the oldest")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    pane.duplicates.forEachIndexed { index, group ->
                        item(key = "dup-head-$index") {
                            DuplicateGroupHeader(group, index + 1)
                        }
                        items(group.files, key = { it.path }) { item ->
                            FileRow(
                                item = item,
                                selected = item.path in pane.selection,
                                selectionMode = pane.inSelectionMode,
                                // Tapping picks copies to remove; the ⋮ sheet still opens them.
                                onClick = { pane.toggleSelection(item) },
                                onLongClick = { pane.toggleSelection(item) },
                                onMenu = { onItemMenu(item) },
                            )
                        }
                    }
                }
            }
            return@Column
        }

        if (virtual == VirtualFolder.CONTENT) {
            if (pane.contentHits.isEmpty() && !pane.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No text file below this folder contains \"${pane.contentTerm}\"",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(32.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding,
                ) {
                    pane.contentHits.forEach { hit ->
                        item(key = "hit-${hit.item.path}") {
                            FileRow(
                                item = hit.item,
                                selected = hit.item.path in pane.selection,
                                selectionMode = pane.inSelectionMode,
                                onClick = {
                                    if (pane.inSelectionMode) pane.toggleSelection(hit.item)
                                    else onOpen(hit.item)
                                },
                                onLongClick = { pane.toggleSelection(hit.item) },
                                onMenu = { onItemMenu(hit.item) },
                                // The date matters less here than how strong the hit is.
                                sourceLabel = "${hit.total} match${if (hit.total == 1) "" else "es"}",
                            )
                        }
                        // Keyed by position, not by offset: [LineMatch.start] is a
                        // display coordinate, and every match past the window edge of
                        // one long line shares the same one.
                        itemsIndexed(
                            hit.matches,
                            key = { index, _ -> "${hit.item.path}#$index" },
                        ) { _, match ->
                            MatchLine(match) {
                                if (pane.inSelectionMode) pane.toggleSelection(hit.item)
                                else onOpen(hit.item)
                            }
                        }
                        if (hit.hidden > 0) {
                            item(key = "more-${hit.item.path}") {
                                Text(
                                    "+${hit.hidden} more in this file",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(
                                        start = 118.dp,
                                        top = 2.dp,
                                        bottom = 6.dp,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            return@Column
        }

        // Grid view falls through to the shared grid below — a photo wall is the
        // natural way to skim recent pictures, and it keeps the chip row above it.
        if (virtual == VirtualFolder.RECENT && pane.viewMode == ViewMode.LIST) {
            val recent = pane.visibleItems
            if (recent.isEmpty() && !pane.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (pane.recentFilter == RecentFilter.ALL) "Nothing recent found"
                        else "No recent ${pane.recentFilter.label.lowercase()}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding,
                ) {
                    // The listing is already newest-first, and groupBy keeps encounter
                    // order, so the buckets come out in time order for free.
                    recent.groupBy { Recents.dayBucket(it.lastModified) }
                        .forEach { (bucket, rows) ->
                            item(key = "day-$bucket") { DayHeader(bucket) }
                            items(rows, key = { it.path }) { item ->
                                FileRow(
                                    item = item,
                                    selected = item.path in pane.selection,
                                    selectionMode = pane.inSelectionMode,
                                    onClick = {
                                        if (pane.inSelectionMode) pane.toggleSelection(item)
                                        else onOpen(item)
                                    },
                                    onLongClick = { pane.toggleSelection(item) },
                                    onMenu = { onItemMenu(item) },
                                    sourceLabel = item.file.parentFile?.name,
                                )
                            }
                        }
                }
            }
            return@Column
        }

        if (virtual == VirtualFolder.APPS) {
            val appList = pane.visibleApps
            if (appList.isEmpty() && !pane.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (pane.query.isNullOrBlank()) "No apps installed" else "No matches",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding,
                ) {
                    items(appList, key = { it.packageName }) { app ->
                        AppRow(
                            app = app,
                            onClick = { onAppOpen(app) },
                            onMenu = { onAppMenu(app) },
                        )
                    }
                }
            }
            return@Column
        }

        val items = pane.visibleItems
        if (items.isEmpty() && !pane.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        virtual?.icon() ?: Icons.Filled.FolderOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(52.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when {
                            !pane.query.isNullOrBlank() -> "No matches"
                            virtual == VirtualFolder.SEARCH ->
                                "Nothing matching \"${pane.searchTerm}\" below this folder"
                            virtual == VirtualFolder.APKS -> "No APKs found on this device"
                            virtual == VirtualFolder.RECENT -> "Nothing recent found"
                            virtual?.isMediaCollection == true ->
                                "No ${virtual.label.lowercase()} found on this device"
                            else -> "This folder is empty"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Column
        }

        when (pane.viewMode) {
            ViewMode.LIST -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
            ) {
                items(items, key = { it.path }) { item ->
                    FileRow(
                        item = item,
                        selected = item.path in pane.selection,
                        selectionMode = pane.inSelectionMode,
                        onClick = {
                            if (pane.inSelectionMode) pane.toggleSelection(item) else onOpen(item)
                        },
                        onLongClick = { pane.toggleSelection(item) },
                        onMenu = { onItemMenu(item) },
                    )
                }
            }

            ViewMode.GRID -> LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(items, key = { it.path }) { item ->
                    FileGridCell(
                        item = item,
                        selected = item.path in pane.selection,
                        onClick = {
                            if (pane.inSelectionMode) pane.toggleSelection(item) else onOpen(item)
                        },
                        onLongClick = { pane.toggleSelection(item) },
                    )
                }
            }
        }
    }
}
