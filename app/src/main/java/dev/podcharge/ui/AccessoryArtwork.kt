package dev.podcharge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import dev.podcharge.model.AccessoryInfo

enum class AccessoryPart { EARBUDS, CASE }

/** The slot receives the accessory model and the available drawing area. */
typealias AccessoryArtwork = @Composable (AccessoryPart, AccessoryInfo, Modifier) -> Unit

@Composable
internal fun PlaceholderArtwork(part: AccessoryPart, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val unit = size.minDimension / 48f
        val corner = CornerRadius(7 * unit)
        translate(left = (size.width - 48 * unit) / 2, top = (size.height - 48 * unit) / 2) {
            when (part) {
                AccessoryPart.EARBUDS -> {
                    drawRoundRect(color, Offset(4 * unit, 8 * unit), Size(17 * unit, 13 * unit), corner)
                    drawRoundRect(color, Offset(6 * unit, 17 * unit), Size(6 * unit, 23 * unit), corner)
                    drawRoundRect(color, Offset(27 * unit, 8 * unit), Size(17 * unit, 13 * unit), corner)
                    drawRoundRect(color, Offset(36 * unit, 17 * unit), Size(6 * unit, 23 * unit), corner)
                }
                AccessoryPart.CASE -> {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(5 * unit, 10 * unit),
                        size = Size(38 * unit, 28 * unit),
                        cornerRadius = corner,
                        style = Stroke(2 * unit),
                    )
                    drawLine(color, Offset(5 * unit, 21 * unit), Offset(43 * unit, 21 * unit), 2 * unit)
                    drawCircle(color, 1.5f * unit, Offset(24 * unit, 29 * unit))
                }
            }
        }
    }
}

@Composable
internal fun ChargingBolt(modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val bolt = Path().apply {
            moveTo(size.width * .58f, 0f)
            lineTo(size.width * .12f, size.height * .57f)
            lineTo(size.width * .46f, size.height * .57f)
            lineTo(size.width * .40f, size.height)
            lineTo(size.width * .88f, size.height * .42f)
            lineTo(size.width * .54f, size.height * .42f)
            close()
        }
        drawPath(bolt, color)
    }
}
