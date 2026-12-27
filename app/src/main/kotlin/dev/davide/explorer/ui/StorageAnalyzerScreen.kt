package dev.davide.explorer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.davide.explorer.data.CategoryUsage
import dev.davide.explorer.data.FileOps
import dev.davide.explorer.data.Storage
import dev.davide.explorer.data.StorageAnalysis
import dev.davide.explorer.data.StorageReport
import dev.davide.explorer.data.StorageRoot
import dev.davide.explorer.data.UsageEntry
import dev.davide.explorer.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * "What is eating my storage": measure a folder, show where the bytes sit, drill in.
 *
 * Every level is a fresh [StorageAnalysis.analyze], which is why finished reports are
 * kept in a map — walking back up a tree you just walked down should be instant, and
 * a volume scan is the one operation in the app that takes real seconds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageAnalyzerScreen(
    roots: List<StorageRoot>,
    showHidden: Boolean,
    onClose: () -> Unit,
    onOpenFolder: (File) -> Unit,
) {
    val start = roots.firstOrNull()?.dir ?: Storage.internal()
    var dir by remember { mutableStateOf(start) }
    var report by remember { mutableStateOf<StorageReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var generation by remember { mutableStateOf(0) }

    val cache = remember { mutableMapOf<String, StorageReport>() }
    val trail = remember { mutableStateListOf<File>() }

    LaunchedEffect(dir.absolutePath, showHidden, generation) {
        val cached = cache[dir.absolutePath]
        if (cached != null) {
            report = cached
            loading = false
            return@LaunchedEffect
        }
        report = null
        loading = true
        val measured = withContext(Dispatchers.IO) { StorageAnalysis.analyze(dir, showHidden) }
        cache[dir.absolutePath] = measured
        report = measured
        loading = false
    }

    fun open(target: File) {
        if (target.absolutePath == dir.absolutePath) return
        trail += dir
        dir = target
    }

    fun back() {
        if (trail.isEmpty()) onClose() else dir = trail.removeAt(trail.lastIndex)
    }

    BackHandler { back() }

    val root = roots.firstOrNull { dir.absolutePath == it.dir.absolutePath }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(onClick = { back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("Storage analyzer", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (loading) "scanning ${dir.name.ifEmpty { "/" }}…"
                            else report?.let {
                                "${FileOps.formatSize(it.bytes)} · ${it.files} file" +
                                    if (it.files == 1) "" else "s"
                            } ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { cache.remove(dir.absolutePath); generation++ },
                        enabled = !loading,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Rescan")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            AnalyzerCrumbs(dir = dir, roots = roots, onCrumb = { open(it) })

            if (roots.size > 1) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(roots, key = { it.dir.absolutePath }) { candidate ->
                        FilterChip(
                            selected = dir.absolutePath.startsWith(candidate.dir.absolutePath),
                            onClick = {
                                trail.clear()
                                dir = candidate.dir
                            },
                            label = {
                                Text(candidate.name, style = MaterialTheme.typography.labelMedium)
                            },
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))

            val current = report
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Measuring ${dir.name.ifEmpty { "/" }}…",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@Column
            }

            if (current.files == 0 && current.children.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Nothing to measure here",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@Column
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp),
            ) {
                item(key = "summary") { Summary(report = current, root = root) }

                if (current.categories.isNotEmpty()) {
                    item(key = "cat-head") { SectionLabel("By category") }
                    items(current.categories, key = { "cat-${it.kind.name}" }) { usage ->
                        CategoryRow(usage = usage, share = current.share(usage.bytes))
                    }
                }

                if (current.children.isNotEmpty()) {
                    item(key = "child-head") { SectionLabel("Contents") }
                    items(current.children, key = { "child-${it.item.path}" }) { entry ->
                        UsageRow(
                            entry = entry,
                            scale = current.biggestChild,
                            onClick = {
                                if (entry.item.isDirectory) open(entry.item.file)
                                else entry.item.file.parentFile?.let(onOpenFolder)
                            },
                        )
                    }
                }

                if (current.largest.isNotEmpty()) {
                    item(key = "big-head") {
                        SectionLabel("Largest files")
                    }
                    items(current.largest, key = { "big-${it.path}" }) { item ->
                        LargestRow(
                            item = item,
                            base = current.dir,
                            onClick = { item.file.parentFile?.let(onOpenFolder) },
                        )
                    }
                }
            }
        }
    }
}

/** Clickable path, so a wrong turn three levels down is one tap to undo. */
@Composable
private fun AnalyzerCrumbs(dir: File, roots: List<StorageRoot>, onCrumb: (File) -> Unit) {
    val crumbs = remember(dir.absolutePath, roots) { Storage.displayPath(dir, roots) }
    val scroll = rememberScrollState()
    LaunchedEffect(dir.absolutePath) { scroll.animateScrollTo(scroll.maxValue) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .horizontalScroll(scroll)
            .padding(horizontal = 8.dp, vertical = 6.dp),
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
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * The headline number. At a storage root the volume's own used/free bar is added —
 * it is the only place where "how much is left" is a question the walk cannot answer.
 */
@Composable
private fun Summary(report: StorageReport, root: StorageRoot?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                FileOps.formatSize(report.bytes),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "in ${report.files} file${if (report.files == 1) "" else "s"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (root != null) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { root.usedFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${FileOps.formatSize(root.used)} used · " +
                    "${FileOps.formatSize(root.free)} free of ${FileOps.formatSize(root.total)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (root.used > report.bytes) {
                Spacer(Modifier.height(4.dp))
                Text(
                    // Android/data and Android/obb are off limits even with all-files access.
                    "${FileOps.formatSize(root.used - report.bytes)} sits in app sandboxes " +
                        "and system data this scan cannot read",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 18.dp, vertical = 7.dp),
    )
}

@Composable
private fun CategoryRow(usage: CategoryUsage, share: Float) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(12.dp).clip(CircleShape).background(usage.kind.color)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    usage.kind.label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    FileOps.formatSize(usage.bytes),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(5.dp))
            LinearProgressIndicator(
                progress = { share },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = usage.kind.color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "${usage.files} file${if (usage.files == 1) "" else "s"} · " +
                    "${(share * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A direct child, drawn against the biggest sibling so the hog is obvious. */
@Composable
private fun UsageRow(entry: UsageEntry, scale: Long, onClick: () -> Unit) {
    val fraction = if (scale <= 0L) 0f
    else (entry.bytes.toDouble() / scale.toDouble()).toFloat().coerceIn(0f, 1f)

    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(item = entry.item, selected = false, size = 38.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    FileOps.formatSize(entry.bytes),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(5.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                if (entry.item.isDirectory) {
                    "${entry.files} file${if (entry.files == 1) "" else "s"} inside"
                } else {
                    entry.item.kind.label
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (entry.item.isDirectory) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open ${entry.item.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** A biggest-file row: the size leads, and the path says where it is hiding. */
@Composable
private fun LargestRow(item: FileItem, base: File, onClick: () -> Unit) {
    val where = item.file.parentFile?.absolutePath
        ?.removePrefix(base.absolutePath)
        ?.trim('/')
        .orEmpty()

    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(item = item, selected = false, size = 38.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    where.ifEmpty { "here" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            FileOps.formatSize(item.size),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}
