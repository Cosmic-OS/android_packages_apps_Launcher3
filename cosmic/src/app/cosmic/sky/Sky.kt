package app.cosmic.sky

import androidx.compose.ui.graphics.drawscope.translate
import app.cosmic.core.Column
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.lerp
import app.cosmic.core.Skin
import app.cosmic.motion.SkyMotion
import app.cosmic.ui.smooth
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * One layer of a living wallpaper. [detail] is the share of the pixels it is drawn with in each direction:
 * gas has no edges, so a third looks the same as all of them. The [centrepiece] can stay in front of a picture,
 * and what is [near] always does: that is where you are, not what you see.
 */
class SkyLayer(
    val detail: Float = 1f,
    val centrepiece: Boolean = false,
    val near: Boolean = false,
    val draw: DrawScope.(motion: SkyMotion, skin: Skin) -> Unit,
)

/** Where a layer draws: [size] is the world's [Column], and the canvas goes on for [left] and [right] beside it and [below] under it. */
class SkyScope(scope: DrawScope, val left: Float, val right: Float, val below: Float = 0f) : DrawScope by scope

/** Everything there is to draw on, seen from the world's column. */
val DrawScope.canvas: Rect
    get() = if (this is SkyScope) Rect(-left, 0f, size.width + right, size.height + below) else Rect(Offset.Zero, size)

/** How far a page is from the next. */
val DrawScope.stride: Float get() = canvas.width

fun SkyLayer.paint(scope: DrawScope, motion: SkyMotion, skin: Skin) {
    val column = Column.of(scope.size.width, scope.size.height, motion.twoPages)
    val right = scope.size.width - column.left - column.width
    // It reaches down to the edge again, so that nothing is left bare below.
    val lift = scope.size.height * motion.lift
    scope.inset(column.left, 0f, right, 0f) {
        if (lift == 0f) draw(SkyScope(this, column.left, right), motion, skin) else translate(top = -lift) { draw(SkyScope(this, column.left, right, maxOf(0f, lift)), motion, skin) }
    }
}

/** A theme's living wallpaper, or only its centrepiece. What moves is read while drawing, so nothing recomposes. */
@Composable
fun LivingSky(skin: Skin, motion: SkyMotion, shown: (SkyLayer) -> Boolean = { true }) = Box(Modifier.fillMaxSize().clipToBounds()) {
    skin.theme.sky.forEach { layer ->
        if (shown(layer)) Canvas(Modifier.fillMaxSize().coarse(layer.detail)) { layer.paint(this, motion, skin) }
    }
}

/** Draws with fewer pixels and scales the result up. */
private fun Modifier.coarse(detail: Float) = if (detail >= 1f) {
    this
} else {
    layout { measurable, constraints ->
        val placed = measurable.measure(
            Constraints.fixed((constraints.maxWidth * detail).roundToInt(), (constraints.maxHeight * detail).roundToInt()),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            placed.placeWithLayer(0, 0) {
                scaleX = constraints.maxWidth / placed.width.toFloat()
                scaleY = constraints.maxHeight / placed.height.toFloat()
                transformOrigin = TransformOrigin(0f, 0f)
                compositingStrategy = CompositingStrategy.Offscreen
            }
        }
    }
}

/** Skies are drawn for a screen of 390 by 844. This is one of its units, whatever the size of the canvas. */
val DrawScope.unit: Float get() = Column.of(size.width, size.height).width / 390f

/** The empty sky behind everything. */
fun DrawScope.wash(top: Color, bottom: Color) =
    drawRect(Brush.verticalGradient(listOf(top, bottom), endY = size.height * 1.05f), canvas.topLeft, canvas.size)

private class Star(val x: Float, val y: Float, val depth: Float, val light: Float)

private val stars = Random(7).let { dice ->
    List(170) { Star(dice.nextFloat() * 1.5f - 0.2f, dice.nextFloat() * 1.2f - 0.1f, dice.nextFloat(), 0.25f + dice.nextFloat() * 0.75f) }
}

/** Stars at many depths, which part when moving in and close up when moving out. */
fun DrawScope.stars(alpha: Float, zoom: Float = 1f, page: Float = 0f, below: Float = 1f) {
    if (alpha <= 0.01f) return
    val sky = canvas
    stars.forEach { star ->
        val near = 0.25f + star.depth * star.depth
        val spread = 1 + (zoom - 1) * near * 1.5f
        val y = (star.y - 0.5f) * spread + 0.5f
        if (y > below) return@forEach
        val x = (star.x - 0.5f) * spread + 0.5f - page * 0.1f * near
        drawCircle(
            Color.White, (0.55f + star.depth * star.depth * 1.05f) * unit, Offset(sky.left + x * sky.width, y * size.height),
            alpha = (alpha * star.light).coerceIn(0f, 1f),
        )
    }
}

/** Where something stands on the first page, and where it goes on the way to the second. Radius in widths. */
class Orbit(val x: Float, val y: Float, val radius: Float, val then: Orbit? = null) {
    fun centre(scope: DrawScope, motion: SkyMotion): Offset = with(scope) {
        val t = smooth(0f, 1f, motion.page)
        // With nowhere to go it only drifts, and what is large and near drifts less.
        val at = if (then != null) lerp(x, then.x, t) else x - motion.page * (if (radius > 0.6f) 0.06f else 0.12f)
        val low = if (then != null) lerp(y, then.y, t) else y
        Offset((0.5f + (at - 0.5f) * motion.zoom) * size.width, (0.5f + (low - 0.5f) * motion.zoom) * size.height)
    }

    fun size(scope: DrawScope, motion: SkyMotion): Float =
        (if (then != null) lerp(radius, then.radius, smooth(0f, 1f, motion.page)) else radius) * scope.size.width * motion.zoom
}

/** Where the sun stands for an Earth below: overhead at one, and behind it at night. */
fun sunlight(hour: Float): Light {
    val a = (hour - 13) / 24 * 2 * PI.toFloat()
    return Light(sin(a) * 0.9f, -0.05f - 0.5f * cos(a), 0.1f + 0.8f * cos(a))
}

/** The bead of light that goes round once an hour. */
fun minuteLight(): Light {
    val a = LocalTime.now().minute / 60f * 2 * PI.toFloat() - PI.toFloat() / 2
    return Light(cos(a), sin(a), 0.2f)
}

fun daylight(hour: Float): Float = smooth(5.5f, 8.5f, hour) * (1 - smooth(17f, 20f, hour))

fun twilight(hour: Float): Float = max(0f, max(1 - kotlin.math.abs(hour - 6.7f) / 1.9f, 1 - kotlin.math.abs(hour - 18.7f) / 1.9f))
