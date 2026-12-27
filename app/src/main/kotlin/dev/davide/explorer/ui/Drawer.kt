package dev.davide.explorer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.davide.explorer.data.FileOps
import dev.davide.explorer.data.Storage
import dev.davide.explorer.data.StorageRoot
import dev.davide.explorer.model.VirtualFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun DrawerContent(
    roots: List<StorageRoot>,
    currentDir: File,
    darkTheme: Boolean,
    userBookmarks: List<File>,
    onRemoveBookmark: (File) -> Unit,
    activeVirtual: VirtualFolder?,
    onToggleTheme: (Boolean) -> Unit,
    onNavigate: (File) -> Unit,
    onShowVirtual: (VirtualFolder) -> Unit,
    wifiRunning: Boolean,
    onWifiTransfer: () -> Unit,
    onAnalyzeStorage: () -> Unit,
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.width(300.dp),
    ) {
        Column(Modifier.fillMaxHeight()) {
            // Gradient header, like Solid Explorer's drawer banner.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            )
                        )
                    )
                    .padding(18.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                Column {
                    Text(
                        "Explorer",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Dual panel file manager",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                    )
                }
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                DrawerSectionLabel("Storages")
                roots.forEach { root ->
                    StorageEntry(root, onClick = { onNavigate(root.dir) })
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DrawerSectionLabel("Categories")
                CATEGORIES.forEach { (kind, icon) ->
                    DrawerRow(
                        title = kind.label,
                        selected = activeVirtual == kind,
                        leading = {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onShowVirtual(kind) },
                    )
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DrawerSectionLabel("Tools")
                DrawerRow(
                    title = "Storage analyzer",
                    selected = false,
                    leading = {
                        Icon(
                            Icons.Filled.PieChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = onAnalyzeStorage,
                )
                DrawerRow(
                    title = if (wifiRunning) "Wi-Fi transfer · on" else "Wi-Fi transfer",
                    selected = wifiRunning,
                    leading = {
                        Icon(
                            Icons.Filled.Wifi,
                            contentDescription = null,
                            tint = if (wifiRunning) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = onWifiTransfer,
                )

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DrawerSectionLabel("Bookmarks")
                // Stats a dozen-odd paths, so not on every recomposition.
                val shortcuts = remember { Storage.bookmarks() }
                shortcuts.forEach { (name, dir) ->
                    DrawerRow(
                        title = name,
                        selected = activeVirtual == null &&
                            currentDir.absolutePath == dir.absolutePath,
                        leading = {
                            Icon(
                                Icons.Filled.Bookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onNavigate(dir) },
                    )
                }
                userBookmarks.forEach { dir ->
                    DrawerRow(
                        title = dir.name.ifEmpty { dir.absolutePath },
                        selected = activeVirtual == null &&
                            currentDir.absolutePath == dir.absolutePath,
                        leading = {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onNavigate(dir) },
                        onLongClick = { onRemoveBookmark(dir) },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onToggleTheme(!darkTheme) }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (darkTheme) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(14.dp))
                    Text("Dark theme", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = darkTheme, onCheckedChange = onToggleTheme)
            }

            Text(
                "developed by biondadave",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
            )
        }
    }
}

/**
 * Recent leads: it is the one people reach for most. SEARCH and CONTENT are reached
 * from the search field instead — both need a term before they mean anything.
 */
private val CATEGORIES = listOf(
    VirtualFolder.RECENT to Icons.Filled.History,
    VirtualFolder.IMAGES to Icons.Filled.Image,
    VirtualFolder.VIDEOS to Icons.Filled.Movie,
    VirtualFolder.AUDIO to Icons.Filled.MusicNote,
    VirtualFolder.DOCUMENTS to Icons.Filled.Description,
    VirtualFolder.APKS to Icons.Filled.Android,
    VirtualFolder.APPS to Icons.Filled.Apps,
    VirtualFolder.DUPLICATES to Icons.Filled.ContentCopy,
)

@Composable
private fun DrawerSectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun StorageEntry(root: StorageRoot, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (root.removable) Icons.Filled.SdCard else Icons.Filled.PhoneAndroid,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(root.name, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(5.dp))
            LinearProgressIndicator(
                progress = { root.usedFraction },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${FileOps.formatSize(root.free)} free of ${FileOps.formatSize(root.total)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerRow(
    title: String,
    selected: Boolean,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Folder browser used by "Move to…" / "Copy to…".
 */
@Composable
fun FolderPickerDialog(
    startDir: File,
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (File) -> Unit,
) {
    var dir by remember { mutableStateOf(startDir) }
    var folders by remember { mutableStateOf<List<File>>(emptyList()) }

    LaunchedEffect(dir.absolutePath) {
        folders = withContext(Dispatchers.IO) {
            dir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(vertical = 16.dp)
                .fillMaxWidth()
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { dir.parentFile?.let { dir = it } },
                    enabled = dir.parentFile?.canRead() == true,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up")
                }
                Text(
                    dir.absolutePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LazyColumn(Modifier.heightIn(min = 120.dp, max = 320.dp)) {
                items(folders) { folder ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { dir = folder }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Folder,
                            contentDescription = null,
                            tint = Color(0xFFF6BF4F),
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(folder.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                }
                if (folders.isEmpty()) {
                    item {
                        Text(
                            "No sub-folders here",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(4.dp))
                Button(onClick = { onConfirm(dir) }) { Text(confirmLabel) }
            }
        }
    }
}
