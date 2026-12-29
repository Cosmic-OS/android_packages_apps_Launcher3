package app.cosmic.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import app.cosmic.core.Area
import kotlin.math.roundToInt

/** Takes up [area] of the page around it. */
fun Modifier.inside(area: Area): Modifier = layout { measurable, page ->
    val left = (page.maxWidth * area.left).roundToInt()
    val top = (page.maxHeight * area.top).roundToInt()
    val width = (page.maxWidth * area.right).roundToInt() - left
    val height = (page.maxHeight * area.bottom).roundToInt() - top
    val placed = measurable.measure(Constraints.fixed(width, height))
    layout(page.maxWidth, page.maxHeight) { placed.place(left, top) }
}

/** A soft round light. [x] and [y] are fractions of the screen, [radius] is one of its width. */
fun glowAt(x: Float, y: Float, radius: Float, color: Color): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader = RadialGradientShader(
        Offset(size.width * x, size.height * y),
        (size.width * radius).coerceAtLeast(1f),
        listOf(color, color.copy(alpha = color.alpha * 0.45f), color.copy(alpha = 0f)),
        listOf(0f, 0.5f, 1f),
    )
}
