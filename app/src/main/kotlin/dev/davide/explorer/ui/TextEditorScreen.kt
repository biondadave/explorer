package dev.davide.explorer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.davide.explorer.data.FileOps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Minimal text editor: load, edit, save, with an unsaved-changes guard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextEditorScreen(file: File, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var text by remember { mutableStateOf("") }
    var original by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var wrap by remember { mutableStateOf(true) }
    var askDiscard by remember { mutableStateOf(false) }

    val dirty = text != original

    LaunchedEffect(file.absolutePath) {
        loading = true
        val result = withContext(Dispatchers.IO) { FileOps.readText(file) }
        result.onSuccess {
            text = it
            original = it
        }.onFailure {
            error = it.message ?: "Could not open this file"
        }
        loading = false
    }

    fun save(then: () -> Unit = {}) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { FileOps.writeText(file, text) }
            result.onSuccess {
                original = text
                snackbar.showSnackbar("Saved ${file.name}")
                then()
            }.onFailure {
                snackbar.showSnackbar(it.message ?: "Could not save")
            }
        }
    }

    fun attemptClose() {
        if (dirty) askDiscard = true else onClose()
    }

    BackHandler { attemptClose() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { attemptClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            (if (dirty) "• " else "") + file.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "${text.length} chars · ${text.count { it == '\n' } + 1} lines · UTF-8",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { wrap = !wrap }) {
                        Icon(
                            Icons.AutoMirrored.Filled.WrapText,
                            contentDescription = "Toggle word wrap",
                            tint = if (wrap) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { save() }, enabled = dirty && error == null) {
                        Icon(
                            Icons.Filled.Save,
                            contentDescription = "Save",
                            tint = if (dirty) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> Text(
                    error!!,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    color = MaterialTheme.colorScheme.error,
                )
                else -> {
                    val editorStyle = LocalTextStyle.current.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val scroll = rememberScrollState()
                    val hScroll = rememberScrollState()
                    Box(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .imePadding()
                    ) {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            textStyle = editorStyle,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .then(if (wrap) Modifier.fillMaxWidth() else Modifier.horizontalScroll(hScroll))
                                .padding(14.dp),
                        )
                    }
                }
            }
        }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Unsaved changes") },
            text = { Text("Save your changes to ${file.name} before closing?") },
            confirmButton = {
                TextButton(onClick = {
                    askDiscard = false
                    save { onClose() }
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { askDiscard = false }) { Text("Cancel") }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { askDiscard = false; onClose() }) { Text("Discard") }
                }
            },
        )
    }
}
