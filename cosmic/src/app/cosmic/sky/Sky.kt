package app.cosmic.sky

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.util.lerp
import app.cosmic.core.Column
import app.cosmic.core.Skin
import app.cosmic.lock.ARRIVED
import app.cosmic.lock.LivingPicture
import app.cosmic.motion.SkyMotion
import kotlin.math.max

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

/**
 * Stands in a place as large as the lock screen leaves it when it is unlocked. It moves by [drift] of the screen's width
 * from page to page, as far as the picture goes, and [down] by a share of the height.
 * On the pages with cards and names it is darker by [dusk].
 */
fun DrawScope.place(picture: LivingPicture?, motion: SkyMotion, near: Float = ARRIVED, drift: Float = 0.045f, down: Float = 0f, dusk: Float = 0f, filter: ColorFilter? = null) {
    if (picture == null) return
    val dark = dusk * smooth(0f, 1f, motion.page)
    val all = canvas
    val image = picture.image
    val by = near * motion.zoom
    val scale = maxOf(all.width / image.width, all.height / image.height) * maxOf(by, 1f)
    val room = (image.width * scale - all.width) / 2
    val x = (-motion.page * drift * all.width).coerceIn(-room, room)
    fun draw(by: Float) = withTransform({
        translate(all.left + x, down * all.height)
        scale(by, by, Offset(all.width / 2, all.height / 2))
    }) { inset(0f, 0f, size.width - all.width, size.height - all.height) { picture.fill(this, motion.time, filter) } }
    if (by >= 1f) {
        draw(by)
        if (dark > 0f) drawRect(Color.Black, all.topLeft, all.size, alpha = dark)
        return
    }
    // Seen from further away it ends within the screen: what is outside the frame then is the same place, larger.
    draw(1f)
    val frame = 1 + (motion.backSize - 1) * motion.back
    clipRect(all.center.x - all.width * frame / 2, all.center.y - all.height * frame / 2, all.center.x + all.width * frame / 2, all.center.y + all.height * frame / 2) { draw(by) }
}

/** Dust or dark between here and there: [much] of [colour] over a picture. */
fun haze(colour: Color, much: Float): ColorFilter {
    val clear = 1 - much
    return ColorFilter.lighting(Color(clear, clear, clear), Color(colour.red * much, colour.green * much, colour.blue * much))
}
