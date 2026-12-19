package dev.teffun.calc.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

object CalcIcons {
    val History: ImageVector by lazy {
        strokeIcon("History") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 6f, 18.0f)
                moveTo(3.5f, 7.2f)
                lineTo(3.5f, 12f)
                lineTo(8.3f, 12f)
                moveTo(12f, 7.5f)
                lineTo(12f, 12.2f)
                lineTo(15.2f, 14.1f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            val cx = 12f
            val cy = 12f
            val rInner = 6.95f
            val rOuter = 9.55f
            val rHole = 3.15f
            val teeth = 8
            val step = 360.0 / teeth
            val flankHalf = 14.5
            val tipHalf = 8.0

            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                for (i in 0 until teeth) {
                    val centerDeg = -90.0 + i * step
                    val p0 = polarPoint(cx, cy, rInner, centerDeg - flankHalf)
                    val p1 = polarPoint(cx, cy, rOuter, centerDeg - tipHalf)
                    val p2 = polarPoint(cx, cy, rOuter, centerDeg + tipHalf)
                    val p3 = polarPoint(cx, cy, rInner, centerDeg + flankHalf)
                    if (i == 0) moveTo(p0.first, p0.second) else lineTo(p0.first, p0.second)
                    lineTo(p1.first, p1.second)
                    lineTo(p2.first, p2.second)
                    lineTo(p3.first, p3.second)
                }
                close()
                moveTo(cx + rHole, cy)
                arcTo(rHole, rHole, 0f, isMoreThanHalf = true, isPositiveArc = false, cx - rHole, cy)
                arcTo(rHole, rHole, 0f, isMoreThanHalf = true, isPositiveArc = false, cx + rHole, cy)
                close()
            }
        }
    }

    val Back: ImageVector by lazy {
        strokeIcon("Back") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19.5f, 12f)
                lineTo(5.5f, 12f)
                moveTo(11.5f, 6f)
                lineTo(5.5f, 12f)
                lineTo(11.5f, 18f)
            }
        }
    }

    val Backspace: ImageVector by lazy {
        strokeIcon("Backspace") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 6f)
                lineTo(9.2f, 6f)
                lineTo(3.5f, 12f)
                lineTo(9.2f, 18f)
                lineTo(20f, 18f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 21.5f, 16.5f)
                lineTo(21.5f, 7.5f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 20f, 6f)
                close()
                moveTo(12.2f, 9.5f)
                lineTo(17.2f, 14.5f)
                moveTo(17.2f, 9.5f)
                lineTo(12.2f, 14.5f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 7f)
                lineTo(19.5f, 7f)
                moveTo(9.2f, 7f)
                lineTo(9.8f, 4.5f)
                lineTo(14.2f, 4.5f)
                lineTo(14.8f, 7f)
                moveTo(6.8f, 7f)
                lineTo(7.6f, 19.2f)
                arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 9f, 20.5f)
                lineTo(15f, 20.5f)
                arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 16.4f, 19.2f)
                lineTo(17.2f, 7f)
                moveTo(10.5f, 10.5f)
                lineTo(10.5f, 16.5f)
                moveTo(13.5f, 10.5f)
                lineTo(13.5f, 16.5f)
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12.5f)
                lineTo(9.8f, 17.2f)
                lineTo(19f, 7.2f)
            }
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4.5f)
                lineTo(12f, 15.0f)
                moveTo(7.5f, 10.8f)
                lineTo(12f, 15.3f)
                lineTo(16.5f, 10.8f)
                moveTo(5f, 19.2f)
                lineTo(19f, 19.2f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19.2f, 9.2f)
                arcTo(7.6f, 7.6f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6.1f, 7.0f)
                moveTo(4.8f, 14.8f)
                arcTo(7.6f, 7.6f, 0f, isMoreThanHalf = false, isPositiveArc = false, 17.9f, 17.0f)
                moveTo(19.5f, 4.5f)
                lineTo(19.5f, 9.5f)
                lineTo(14.5f, 9.5f)
                moveTo(4.5f, 19.5f)
                lineTo(4.5f, 14.5f)
                lineTo(9.5f, 14.5f)
            }
        }
    }

    val ArrowOut: ImageVector by lazy {
        strokeIcon("ArrowOut") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 16f)
                lineTo(16.5f, 7.5f)
                moveTo(10f, 7.5f)
                lineTo(16.5f, 7.5f)
                lineTo(16.5f, 14f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 7f)
                lineTo(17f, 17f)
                moveTo(17f, 7f)
                lineTo(7f, 17f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 6f)
                lineTo(12f, 18f)
                moveTo(6f, 12f)
                lineTo(18f, 12f)
            }
        }
    }

    val Minus: ImageVector by lazy {
        strokeIcon("Minus") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 12f)
                lineTo(17.5f, 12f)
            }
        }
    }

    val Swap: ImageVector by lazy {
        strokeIcon("Swap") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 9f)
                lineTo(17.5f, 9f)
                moveTo(14.5f, 6f)
                lineTo(17.5f, 9f)
                lineTo(14.5f, 12f)
                moveTo(17.5f, 15.5f)
                lineTo(6.5f, 15.5f)
                moveTo(9.5f, 12.5f)
                lineTo(6.5f, 15.5f)
                lineTo(9.5f, 18.5f)
            }
        }
    }

    val AlertCircle: ImageVector by lazy {
        strokeIcon("AlertCircle") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12.01f, 3.5f)
                moveTo(12f, 8f)
                lineTo(12f, 12.8f)
                moveTo(12f, 16.2f)
                lineTo(12f, 16.4f)
            }
        }
    }

    private fun polarPoint(cx: Float, cy: Float, radius: Float, degrees: Double): Pair<Float, Float> {
        val rad = Math.toRadians(degrees)
        return (cx + radius * cos(rad).toFloat()) to (cy + radius * sin(rad).toFloat())
    }

    private fun strokeIcon(name: String, builder: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(builder).build()
}
