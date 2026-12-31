package app.cosmic.sky

import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.os.Looper
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.util.lerp
import app.cosmic.core.Column
import app.cosmic.core.Skin
import app.cosmic.lock.ARRIVED
import app.cosmic.lock.LivingPicture
import app.cosmic.lock.LockScene
import app.cosmic.motion.SkyMotion
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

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
 * The rendered pictures of the lock screen's scenes, and those made for home from the same models. They are read away from
 * the screen's thread, and whatever draws one is drawn again once it is there.
 */
object Scenery {
    /** Enough for the largest home and the one that is being left. */
    private const val ROOM = 150 * 1024
    private val kept = object : LruCache<String, LivingPicture>(ROOM) {
        override fun sizeOf(key: String, value: LivingPicture) = value.image.width * value.image.height / 256
    }
    private val asked = mutableSetOf<String>()
    private var arrived by mutableIntStateOf(0)

    /** The picture [name], such as "sun/back", or null while it is on its way. [small] is a share of its size, for when it is far away. */
    fun of(name: String, life: LockScene.Life = LockScene.Life.STILL, small: Int = 1): LivingPicture? {
        arrived
        val key = "$name $life $small"
        kept[key]?.let { return it }
        // A still for the lock screen is drawn on a thread of its own, once and for all.
        if (!Looper.getMainLooper().isCurrentThread) return read(key, name, life, small)
        synchronized(asked) { if (!asked.add(key)) return null }
        thread(name = "Scenery") {
            // What can't be read isn't asked for again.
            if (read(key, name, life, small) != null) synchronized(asked) { asked -= key }
            arrived++
        }
        return null
    }

    private fun read(key: String, name: String, life: LockScene.Life, small: Int): LivingPicture? = runCatching {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(LockScene.FOLDER, "$name.webp"))) { decoder, info, _ ->
            if (small > 1) decoder.setTargetSize(info.size.width / small, info.size.height / small)
        }
        LivingPicture(bitmap.asImageBitmap(), life).also { kept.put(key, it) }
    }.onFailure { Log.w("Scenery", "Could not read $name", it) }.getOrNull()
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

/** Something that stands free, [width] wide, with the place [anchor] of it at [at]. Turned by [turn] degrees. */
fun DrawScope.sprite(
    picture: LivingPicture?, at: Offset, width: Float, turn: Float = 0f, alpha: Float = 1f, filter: ColorFilter? = null, anchor: Offset = Offset(0.5f, 0.5f),
) {
    if (picture == null || width <= 0f || alpha <= 0.004f) return
    val image = picture.image
    val by = width / image.width
    withTransform({
        rotate(turn, at)
        translate(at.x - anchor.x * width, at.y - anchor.y * image.height * by)
        scale(by, by, Offset.Zero)
    }) { drawImage(image, alpha = alpha.coerceIn(0f, 1f), colorFilter = filter, filterQuality = FilterQuality.Medium) }
}

/** Changes the colours of a picture, for a theme that is worn in another one of its own. */
object Dyes {
    private var last: Pair<List<Any>, ColorFilter?>? = null

    /** What glows in [from] glows in [to] instead, on top of [always], in degrees. Null if nothing changes, or [to] has no colour. */
    fun turn(from: Color, to: Color, always: Float = 0f): ColorFilter? {
        val asked = listOf(from, to, always)
        last?.let { if (it.first == asked) return it.second }
        val (one, two) = FloatArray(3) to FloatArray(3)
        AndroidColor.colorToHSV(from.toArgb(), one)
        AndroidColor.colorToHSV(to.toArgb(), two)
        val by = two[0] - one[0]
        val turn = always + if (two[1] < 0.08f || abs(by) < 3f) 0f else by
        val made = if (turn == 0f) null else ColorFilter.colorMatrix(turned(turn))
        last = asked to made
        return made
    }

    /** Turns every colour by [degrees] and keeps how bright it is, as the lock screen does. */
    private fun turned(degrees: Float): ColorMatrix {
        val c = cos(Math.toRadians(degrees.toDouble())).toFloat()
        val s = sin(Math.toRadians(degrees.toDouble())).toFloat()
        return ColorMatrix(
            floatArrayOf(
                0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
                0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
                0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }

    /** Turns one colour into another and a second one into a third, and leaves white white. */
    fun swap(one: Color, first: Color, two: Color, second: Color): ColorFilter {
        val from = Matrix3(one, two)
        val to = Matrix3(first, second)
        val m = to * from.inverse()
        return ColorFilter.colorMatrix(
            ColorMatrix(floatArrayOf(m[0, 0], m[0, 1], m[0, 2], 0f, 0f, m[1, 0], m[1, 1], m[1, 2], 0f, 0f, m[2, 0], m[2, 1], m[2, 2], 0f, 0f, 0f, 0f, 0f, 1f, 0f)),
        )
    }

    /** Two colours and white, each in a column. */
    private class Matrix3(val v: FloatArray) {
        constructor(a: Color, b: Color) : this(floatArrayOf(a.red, b.red, 1f, a.green, b.green, 1f, a.blue, b.blue, 1f))

        operator fun get(row: Int, column: Int) = v[row * 3 + column]

        operator fun times(o: Matrix3) = Matrix3(FloatArray(9) { i -> (0..2).sumOf { k -> (this[i / 3, k] * o[k, i % 3]).toDouble() }.toFloat() })

        fun inverse(): Matrix3 {
            fun minor(r: Int, c: Int) = this[(r + 1) % 3, (c + 1) % 3] * this[(r + 2) % 3, (c + 2) % 3] - this[(r + 1) % 3, (c + 2) % 3] * this[(r + 2) % 3, (c + 1) % 3]
            val whole = (0..2).sumOf { (this[0, it] * minor(0, it)).toDouble() }.toFloat()
            return Matrix3(FloatArray(9) { i -> minor(i % 3, i / 3) / whole })
        }
    }
}

/** Dust or dark between here and there: [much] of [colour] over a picture. */
fun haze(colour: Color, much: Float): ColorFilter {
    val clear = 1 - much
    return ColorFilter.lighting(Color(clear, clear, clear), Color(colour.red * much, colour.green * much, colour.blue * much))
}
