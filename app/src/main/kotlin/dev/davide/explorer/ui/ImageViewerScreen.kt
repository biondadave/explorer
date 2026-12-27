package dev.davide.explorer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.davide.explorer.data.FileOps
import dev.davide.explorer.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full-screen gallery over the images in the current folder. Swiping moves between
 * them, pinch and double-tap zoom; the pager is disabled while zoomed in so a pan
 * gesture is not stolen to flip the page.
 */
@Composable
fun ImageViewerScreen(
    images: List<FileItem>,
    startIndex: Int,
    onClose: () -> Unit,
    onShare: (FileItem) -> Unit,
) {
    if (images.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size },
    )
    var zoomed by remember { mutableStateOf(false) }
    val current = images[pagerState.currentPage.coerceIn(0, images.lastIndex)]

    // Registered after the browser's handler, so back closes the viewer first.
    BackHandler { onClose() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = !zoomed,
            // Decode the neighbours up front, or every swipe lands on a spinner.
            beyondViewportPageCount = 1,
        ) { page ->
            ZoomableImage(
                item = images[page],
                active = page == pagerState.currentPage,
                onZoomChange = { zoomed = it },
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    current.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${pagerState.currentPage + 1} of ${images.size} · " +
                        FileOps.formatSize(current.size),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                )
            }
            IconButton(onClick = { onShare(current) }) {
                Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White)
            }
        }
    }
}

private const val MAX_SCALE = 6f

/** Anything at or below this counts as "not zoomed" — float drift makes == useless. */
private const val ZOOM_EPSILON = 1.01f

/** What ContentScale.Fit actually draws inside [box] — the bounds panning clamps to. */
private fun fittedSize(image: ImageBitmap?, box: Size): Size {
    if (image == null || box == Size.Zero || image.width <= 0 || image.height <= 0) return Size.Zero
    val fit = minOf(box.width / image.width, box.height / image.height)
    return Size(image.width * fit, image.height * fit)
}

/**
 * How far the image may be dragged before its edge would pull inside the viewport.
 * [content] is the ContentScale.Fit size, so at scale 1 both axes clamp to zero.
 */
private fun clampOffset(raw: Offset, scale: Float, box: Size, content: Size): Offset {
    if (scale <= 1f || box.width <= 0f || content.width <= 0f) return Offset.Zero
    val maxX = ((content.width * scale - box.width) / 2f).coerceAtLeast(0f)
    val maxY = ((content.height * scale - box.height) / 2f).coerceAtLeast(0f)
    return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
}

@Composable
private fun ZoomableImage(
    item: FileItem,
    active: Boolean,
    onZoomChange: (Boolean) -> Unit,
) {
    var bitmap by remember(item.path) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(item.path) { mutableStateOf(false) }
    var scale by remember(item.path) { mutableStateOf(1f) }
    var offset by remember(item.path) { mutableStateOf(Offset.Zero) }
    var boxSize by remember(item.path) { mutableStateOf(Size.Zero) }

    LaunchedEffect(item.path) {
        val loaded = withContext(Dispatchers.IO) { Thumbnails.loadPreview(item.file) }
        bitmap = loaded
        failed = loaded == null
    }

    // Leaving the page resets its transform, so coming back is never mid-zoom.
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
        }
        if (active) onZoomChange(scale > ZOOM_EPSILON)
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(item.path, active) {
                // Hand-rolled rather than detectTransformGestures, which consumes every
                // drag past touch slop — one-finger swipes included. Those belong to the
                // pager, and consuming them is what used to stop it flipping the page.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        val moved = event.changes.filter { it.positionChanged() }
                        val stillDown = event.changes.any { it.pressed }
                        // Only movement tells us whether someone else owns the gesture:
                        // the double-tap detector consumes the down, and treating that
                        // as a loss would kill zooming outright.
                        val ours = event.changes.count { it.pressed } > 1 || scale > ZOOM_EPSILON
                        if (moved.isEmpty() || moved.any { it.isConsumed } || !ours) {
                            if (!stillDown) break else continue
                        }
                        val next = (scale * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                        scale = next
                        offset = clampOffset(
                            offset + event.calculatePan(),
                            next,
                            boxSize,
                            fittedSize(bitmap, boxSize),
                        )
                        if (active) onZoomChange(next > ZOOM_EPSILON)
                        moved.forEach { it.consume() }
                        if (!stillDown) break
                    }
                }
            }
            .pointerInput(item.path, active) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = if (scale > ZOOM_EPSILON) 1f else 2.5f
                        offset = Offset.Zero
                        if (active) onZoomChange(scale > ZOOM_EPSILON)
                    }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        when {
            image != null -> Image(
                bitmap = image,
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )

            failed -> Text(
                "Cannot preview ${item.name}",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium,
            )

            else -> CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}
