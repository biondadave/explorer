package dev.davide.explorer.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.davide.explorer.model.FileItem
import dev.davide.explorer.model.FileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun FileKind.icon(): ImageVector = when (this) {
    FileKind.FOLDER -> Icons.Filled.Folder
    FileKind.IMAGE -> Icons.Filled.Image
    FileKind.VIDEO -> Icons.Filled.Movie
    FileKind.AUDIO -> Icons.Filled.MusicNote
    FileKind.ARCHIVE -> Icons.Filled.FolderZip
    FileKind.DOCUMENT -> Icons.Filled.Description
    FileKind.PDF -> Icons.Filled.PictureAsPdf
    FileKind.TEXT -> Icons.Filled.Article
    FileKind.CODE -> Icons.Filled.Code
    FileKind.APK -> Icons.Filled.Android
    FileKind.UNKNOWN -> Icons.Filled.InsertDriveFile
}

/**
 * The round tinted badge Solid Explorer puts at the start of every row.
 * Unrecognised types show their extension inside the circle instead of a glyph,
 * which doubles as the always-visible extension hint.
 */
@Composable
fun FileIcon(
    item: FileItem,
    selected: Boolean,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier,
) {
    val kind = item.kind
    val selectProgress by animateFloatAsState(if (selected) 1f else 0f, label = "select")

    // Decoded off the main thread, per row, so only visible items pay for it.
    var thumbnail by remember(item.path, item.lastModified) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.path, item.lastModified) {
        if (Thumbnails.supports(item)) {
            thumbnail = withContext(Dispatchers.IO) { Thumbnails.load(item) }
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    val background = lerpColor(kind.color, accent, selectProgress)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (selectProgress > 0.5f) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "Selected",
                tint = Color.White,
                modifier = Modifier.size(size * 0.55f).scale(selectProgress),
            )
        } else if (thumbnail != null) {
            Image(
                bitmap = thumbnail!!,
                contentDescription = kind.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        } else {
            val ext = item.extension
            if (kind == FileKind.UNKNOWN && ext.isNotEmpty()) {
                Text(
                    text = ext.uppercase().take(4),
                    color = Color.White,
                    fontSize = if (ext.length > 3) 9.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            } else {
                Icon(
                    kind.icon(),
                    contentDescription = kind.label,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.55f),
                )
            }
        }
    }
}

private fun lerpColor(from: Color, to: Color, t: Float): Color = Color(
    red = from.red + (to.red - from.red) * t,
    green = from.green + (to.green - from.green) * t,
    blue = from.blue + (to.blue - from.blue) * t,
    alpha = 1f,
)
