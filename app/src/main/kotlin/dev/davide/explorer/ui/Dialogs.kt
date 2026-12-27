package dev.davide.explorer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.davide.explorer.data.FileOps
import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.SortBy
import java.io.File

/**
 * Rename dialog. The extension is fully editable — the base name starts selected
 * (as in Solid Explorer) and a warning appears the moment the extension changes.
 */
@Composable
fun RenameDialog(item: FileItem, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    var value by remember {
        mutableStateOf(
            TextFieldValue(item.name, selection = TextRange(0, item.baseName.length))
        )
    }
    val newExt = value.text.substringAfterLast('.', "").lowercase()
    val extensionChanged = !item.isDirectory && newExt != item.extension

    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item.isDirectory) "Rename folder" else "Rename file") },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    label = { Text("Name with extension") },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                if (item.extension.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Current extension: .${item.extension}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (extensionChanged) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (newExt.isEmpty()) "Removing the extension may stop the file from opening."
                            else "Changing the extension to .$newExt may stop the file from opening.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value.text.trim()) },
                enabled = value.text.isNotBlank(),
            ) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String = "",
    confirmLabel: String = "Create",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.text.trim()) },
                enabled = text.text.isNotBlank(),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun DeleteConfirmDialog(files: List<File>, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val folders = files.count { it.isDirectory }
    val description = when {
        files.size == 1 && files[0].isDirectory ->
            "Delete the folder \"${files[0].name}\" and everything inside it?"
        files.size == 1 -> "Delete \"${files[0].name}\"?"
        folders > 0 -> "Delete ${files.size} items, including $folders folder(s) and their contents?"
        else -> "Delete ${files.size} items?"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("Delete") },
        text = { Text("$description\n\nThis cannot be undone.") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun PropertiesDialog(item: FileItem, onDismiss: () -> Unit) {
    var computedSize by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(item.path) {
        computedSize = if (item.isDirectory) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FileOps.sizeOf(item.file) }
        } else {
            item.size
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name, maxLines = 2) },
        text = {
            Column {
                PropertyRow("Type", if (item.isDirectory) "Folder" else item.kind.label)
                PropertyRow("Extension", if (item.extension.isEmpty()) "none" else ".${item.extension}")
                PropertyRow("Size", computedSize?.let { FileOps.formatSize(it) } ?: "calculating…")
                if (item.isDirectory) {
                    PropertyRow("Contains", "${FileOps.childCount(item.file)} item(s)")
                }
                PropertyRow("Modified", FileOps.formatDate(item.lastModified))
                PropertyRow("Path", item.path)
                PropertyRow(
                    "Permissions",
                    buildString {
                        append(if (item.file.canRead()) "r" else "-")
                        append(if (item.file.canWrite()) "w" else "-")
                        append(if (item.file.canExecute()) "x" else "-")
                    }
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            label,
            modifier = Modifier.width(96.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun SortDialog(
    current: SortBy,
    ascending: Boolean,
    showHidden: Boolean,
    onDismiss: () -> Unit,
    onApply: (SortBy, Boolean) -> Unit,
    onShowHiddenChange: (Boolean) -> Unit,
) {
    var by by remember { mutableStateOf(current) }
    var asc by remember { mutableStateOf(ascending) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sort & view") },
        text = {
            Column {
                SortBy.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { by = option }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = by == option, onClick = { by = option })
                        Text(option.label)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { asc = !asc }
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (asc) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(if (asc) "Ascending" else "Descending", fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Show hidden files")
                    Switch(checked = showHidden, onCheckedChange = onShowHiddenChange)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(by, asc) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConflictDialog(
    count: Int,
    onDismiss: () -> Unit,
    onKeepBoth: () -> Unit,
    onOverwrite: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name conflict") },
        text = {
            Text(
                if (count == 1) "An item with the same name already exists here."
                else "$count items with the same name already exist here."
            )
        },
        confirmButton = { TextButton(onClick = onKeepBoth) { Text("Keep both") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = onOverwrite) {
                    Text("Overwrite", color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

/**
 * Android 8+ gates APK installs behind a per-app "install unknown apps" switch that
 * only the user can flip. Explain why, then drop them on the exact settings screen.
 */
@Composable
fun InstallConsentDialog(item: FileItem, onDismiss: () -> Unit, onOpenSettings: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Android, contentDescription = null) },
        title = { Text("Allow Explorer to install apps?") },
        text = {
            Text(
                "Android needs your permission before Explorer can install \"${item.name}\". " +
                    "Turn on \"Allow from this source\" on the next screen, then come back — " +
                    "the install resumes on its own.\n\n" +
                    "If the switch is greyed out, open Settings › Apps › Explorer, tap ⋮ and " +
                    "choose \"Allow restricted settings\" first."
            )
        },
        confirmButton = { TextButton(onClick = onOpenSettings) { Text("Open settings") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Archives get their own step because "extract here" and "extract to…" are both
 * common enough that silently picking one would be wrong half the time.
 */
@Composable
fun ExtractDialog(
    item: FileItem,
    onDismiss: () -> Unit,
    onHere: () -> Unit,
    onChoose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extract ${item.name}") },
        text = {
            Text(
                "\"Extract here\" unpacks into a new ${item.baseName} folder next to the " +
                    "archive. Nothing is overwritten either way."
            )
        },
        confirmButton = { TextButton(onClick = onHere) { Text("Extract here") } },
        dismissButton = { TextButton(onClick = onChoose) { Text("Choose folder…") } },
    )
}

/**
 * Wi-Fi transfer panel. The URL carries a random per-session token, so being on
 * the same network is not by itself enough to reach the phone's storage.
 */
@Composable
fun WifiTransferDialog(
    running: Boolean,
    url: String?,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Wifi, contentDescription = null) },
        title = { Text(if (running) "Wi-Fi transfer is on" else "Wi-Fi transfer") },
        text = {
            Column {
                if (running && url != null) {
                    Text(
                        "Scan this, or type the address below:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    QrCode(
                        content = url,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        url,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable { onCopy(url) }
                            .padding(10.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Tap the address to copy it. Anyone with this link can read and " +
                            "write your storage while the server is on — stop it when you're done.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "Turns this phone into a small web server so a computer on the " +
                            "same Wi-Fi can browse, download and upload files — no cable, " +
                            "nothing to install on the other machine.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = if (running) onStop else onStart) {
                Text(if (running) "Stop server" else "Start server")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
