package dev.davide.explorer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/**
 * Renders [content] as a QR code.
 *
 * Always drawn dark-on-white regardless of app theme — a scanner needs the light
 * modules genuinely light, and a dark-theme background would kill the contrast.
 * The white card doubles as the quiet zone the spec requires around the symbol.
 */
@Composable
fun QrCode(
    content: String,
    modifier: Modifier = Modifier,
    size: Dp = 190.dp,
) {
    val matrix = remember(content) {
        runCatching {
            Encoder.encode(
                content,
                ErrorCorrectionLevel.M,
                mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"),
            ).matrix
        }.getOrNull()
    } ?: return

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val modules = matrix.width
            if (modules <= 0) return@Canvas
            // Snap to whole pixels; fractional module edges make codes hard to read.
            val cell = kotlin.math.floor(this.size.width / modules)
            val origin = (this.size.width - cell * modules) / 2f
            for (y in 0 until matrix.height) {
                for (x in 0 until modules) {
                    if (matrix.get(x, y).toInt() == 1) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(origin + x * cell, origin + y * cell),
                            size = Size(cell, cell),
                        )
                    }
                }
            }
        }
    }
}
