package app.cosmic.icons

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Shader.TileMode.CLAMP
import android.graphics.Shader.TileMode.REPEAT
import androidx.core.graphics.ColorUtils.setAlphaComponent
import androidx.core.graphics.PathParser
import androidx.core.graphics.withClip
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import kotlin.random.Random

/** What is shown on a material. */
sealed interface Motif {
    /** One of our own drawings. */
    class Drawn(val index: Int) : Motif

    /** An app's one-coloured mark, as an alpha mask. */
    class Mark(val mask: Bitmap) : Motif

    /** An app's normal icon, for apps that have no mark. */
    class Own(val icon: Bitmap) : Motif
}

/**
 * The seven materials that icons are made of. Everything is drawn on a field of 96 by 96, as in the design. Launchpad has
 * none: its icons are the apps' own.
 */
object Materials {

    /** Draws a whole icon in [size] pixels. Slow enough to be done on a worker thread. */
    fun render(pack: String, accent: Int, motif: Motif, turn: Int, size: Int): Bitmap {
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        // Rings and light may reach a little over the edge of the field.
        canvas.scale(size / FIELD, size / FIELD)
        val quarter = turn.mod(4)
        when (pack) {
            "lyra" -> lyra(canvas, motif)
            "umbra" -> umbra(canvas, motif, accent)
            "cassini" -> cassini(canvas, motif, accent)
            "europa" -> europa(canvas, motif, quarter)
            "voyager" -> voyager(canvas, motif)
            "cygnus" -> cygnus(canvas, motif, accent)
            "olympus" -> olympus(canvas, motif, quarter)
            else -> put(canvas, motif, Color.WHITE, Color.WHITE)
        }
        return result
    }

    /** Only the drawing in two colours, for docks that are a plate themselves. Null for an app that has none. */
    fun renderBare(motif: Motif, one: Int, two: Int, size: Int): Bitmap? {
        if (motif is Motif.Own) return null
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val share = if (motif is Motif.Drawn) BARE else DRAWING
        canvas.scale(size / share, size / share)
        put(canvas, motif, one, two, (share - DRAWING) / 2, (share - DRAWING) / 2, 1f)
        return result
    }

    // ---- The motif -----------------------------------------------------------------------------------

    private fun put(
        canvas: Canvas,
        motif: Motif,
        one: Int,
        two: Int,
        x: Float = 21f,
        y: Float = 21f,
        scale: Float = 1.125f,
        shader: Shader? = null,
        alpha: Int = 255,
    ) {
        when (motif) {
            is Motif.Drawn -> {
                val body = paint(one)
                body.shader = shader
                Drawing.at(motif.index).draw(canvas, body, two, x, y, scale, alpha)
            }
            is Motif.Mark -> {
                // Marks have a wide margin of their own, as adaptive icons do.
                val pen = paint(if (shader == null) one else 0xFF0B4058.toInt())
                pen.alpha = alpha
                pen.isFilterBitmap = true
                canvas.drawBitmap(motif.mask, null, around(x, y, scale, MARK_SHARE), pen)
            }
            is Motif.Own -> {
                if (alpha < 255) return
                val place = around(x, y, scale, OWN_SHARE)
                val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                pen.shader =
                    BitmapShader(motif.icon, CLAMP, CLAMP).apply {
                        setLocalMatrix(
                            Matrix().apply {
                                setRectToRect(
                                    RectF(0f, 0f, motif.icon.width.toFloat(), motif.icon.height.toFloat()),
                                    place,
                                    Matrix.ScaleToFit.FILL,
                                )
                            }
                        )
                    }
                canvas.drawCircle(place.centerX(), place.centerY(), place.width() / 2 * VISIBLE, pen)
            }
        }
    }

    /** A square around the middle of a drawing at [x], [y], [share] times as wide. */
    private fun around(x: Float, y: Float, scale: Float, share: Float): RectF {
        val half = DRAWING / 2 * scale
        return RectF(x + half - half * share, y + half - half * share, x + half + half * share, y + half + half * share)
    }

    // ---- The materials -------------------------------------------------------------------------------

    /** A drop of glowing gas. */
    private fun lyra(canvas: Canvas, motif: Motif) {
        canvas.drawPath(
            DROP,
            radial(
                DROP, .44f, .42f, .78f,
                0f to 0xFF0B3B43, .4f to 0xFF1C6C74, .62f to 0xFF7D5A63, .78f to 0xFFB9604F, .92f to 0xFF5D2F58, 1f to 0xFF251A40,
            ),
        )
        canvas.drawPath(
            DROP,
            radial(DROP, .4f, .38f, .72f, 0f to 0x00FFB9A6, .7f to 0x00FFB9A6, .82f to 0x80FFD2C2, .94f to 0x00FFB9A6, 1f to 0x00FFB9A6),
        )
        canvas.drawPath(DROP, stroke(0x57FBE9DC, 1.4f))
        put(canvas, motif, 0xFFFFF6EA.toInt(), 0xFFFFC6B6.toInt())
    }

    /** A black tile, lit from behind along one edge. */
    private fun umbra(canvas: Canvas, motif: Motif, accent: Int) {
        val tile = RectF(4f, 4f, 92f, 92f)
        canvas.drawRoundRect(tile, 8f, 8f, linear(tile, 0f, 0f, 0f, 1f, 0f to 0xFF1D191E, 1f to 0xFF0A080B))
        canvas.drawRoundRect(
            tile, 8f, 8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = gradient(4f + 88 * .62f, 4f + 88 * 1.02f, 88 * .62f, 0f to clear(accent, .5f), .5f to clear(accent, .14f), 1f to clear(accent, 0f))
            },
        )
        val edge = RectF(6f, 89f, 90f, 92f)
        val light =
            linear(
                edge, 0f, 0f, 1f, 0f,
                0f to clear(accent, 0f), .35f to clear(accent, .55f), .62f to 0xFFFFF1E4, .85f to clear(accent, .8f), 1f to clear(accent, 0f),
            )
        light.maskFilter = BlurMaskFilter(2.6f, BlurMaskFilter.Blur.NORMAL)
        canvas.drawRect(4f, 87f, 92f, 94f, light)
        light.maskFilter = null
        canvas.drawRoundRect(edge, 1.5f, 1.5f, light)
        put(canvas, motif, 0xFFF4EBDF.toInt(), accent, y = 19f)
    }

    /** A dark world with a gold ring passing round it. */
    private fun cassini(canvas: Canvas, motif: Motif, accent: Int) {
        val ring = RectF(-3f, 33f, 99f, 63f)
        val gold =
            linear(ring, 0f, 0f, 1f, 0f, 0f to 0x808D7049, .3f to 0xFFE9CD95, .55f to 0xFFFFF0CC, 1f to 0xB3A5834F)
        gold.style = Paint.Style.STROKE
        canvas.withScaled(.95f) {
            withRotation(-20f, 48f, 48f) {
                gold.strokeWidth = 5.5f
                gold.alpha = 140
                drawArc(ring, 180f, 180f, false, gold)
            }
            drawCircle(
                48f, 48f, 39f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = gradient(9f + 78 * .34f, 9f + 78 * .28f, 78 * .85f, 0f to 0xFF5A4430, .55f to 0xFF33261B, 1f to 0xFF15100C)
                },
            )
            drawCircle(48f, 48f, 38.3f, stroke(0x47F0D6A6, 1.4f))
            withRotation(-20f, 48f, 48f) {
                drawArc(ring, 0f, 180f, false, stroke(0x800C0805.toInt(), 11f))
                gold.strokeWidth = 6f
                gold.alpha = 255
                drawArc(ring, 0f, 180f, false, gold)
                drawArc(ring, 0f, 180f, false, stroke(0xA63A2A19.toInt(), 1.2f))
            }
        }
        put(canvas, motif, 0xFFFFF5E2.toInt(), accent, 24f, 17f, 1f)
    }

    /** A broken floe, the drawing set in deep water. */
    private fun europa(canvas: Canvas, motif: Motif, turn: Int) {
        canvas.withSave {
            translate(1f, 4f)
            rotate(turn * 90f, 48f, 48f)
            drawPath(FLOE, paint(0x736F9AB3))
        }
        canvas.withRotation(turn * 90f, 48f, 48f) {
            withClip(FLOE) {
                drawPath(FLOE, linear(bounds(FLOE), .1f, 0f, .8f, 1f, 0f to 0xFFFFFFFF, .55f to 0xFFE3EFF6, 1f to 0xFFAECBDC))
                drawPath(CRACKS, stroke(0xF2FFFFFF.toInt(), 1.6f))
                drawPath(STAINS, stroke(0x66A8512F, 1.3f))
            }
        }
        val water = LinearGradient(0f, 4f, 0f, 44f, 0xFF1F6D8F.toInt(), 0xFF06293E.toInt(), CLAMP)
        put(canvas, motif, Color.BLACK, 0xFFB4552F.toInt(), 22.5f, 21.5f, 1.07f, water)
    }

    /** Etched in metal, like the cover of the record. */
    private fun voyager(canvas: Canvas, motif: Motif) {
        val plate = RectF(5f, 5f, 91f, 91f)
        val outline = Path().apply { addRoundRect(plate, 4f, 4f, Path.Direction.CW) }
        canvas.drawPath(outline, linear(plate, 0f, 0f, 1f, 1f, 0f to 0xFFFBEEC4, .38f to 0xFFE2BB6E, 1f to 0xFFB98A3E))
        canvas.withClip(outline) {
            var r = 66f
            while (r <= 102f) {
                drawCircle(100f, 100f, r, stroke(0x426B4716, 1f))
                r += 6f
            }
            drawPath(outline, stroke(0xFFFFF6D8.toInt(), 3f))
        }
        put(canvas, motif, 0xFFFFF4CD.toInt(), 0xFFFFF4CD.toInt(), 21.5f, 22.3f, alpha = 191)
        put(canvas, motif, 0xFF4A2F0C.toInt(), 0xFF8A2413.toInt())
    }

    /** A black hole bending light round the drawing. */
    private fun cygnus(canvas: Canvas, motif: Motif, accent: Int) {
        canvas.drawCircle(
            48f, 48f, 47f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader =
                    gradient(
                        48f, 48f, 47f,
                        0f to 0xFF000000, .79f to 0xFF070403, .835f to clear(accent, 1f), .862f to 0xFFFFF3E2, .9f to clear(accent, .55f),
                        1f to clear(accent, 0f),
                    )
            },
        )
        canvas.withRotation(-12f, 48f, 48f) {
            drawPath(
                LENS,
                linear(
                    bounds(LENS), 0f, 0f, 1f, 0f,
                    0f to clear(accent, 0f), .25f to 0xF2FFE3C4, .75f to clear(accent, .9f), 1f to clear(accent, 0f),
                ),
            )
        }
        canvas.drawCircle(48f, 48f, 47f, linear(RectF(1f, 1f, 95f, 95f), 0f, .2f, 1f, .8f, 0f to 0, .45f to 0, 1f to 0xB3000000))
        put(canvas, motif, Color.WHITE, accent, 24f, 20f, 1f)
    }

    /** Cut into red stone, worn by dust. */
    private fun olympus(canvas: Canvas, motif: Motif, turn: Int) {
        canvas.withSave {
            translate(0f, 4f)
            rotate(turn * 90f, 48f, 48f)
            drawPath(STONE, paint(0x661C0805))
        }
        // The light stays where it is while the stones lie differently.
        val (x1, y1, x2, y2) = LIGHTS[turn]
        val place = bounds(STONE)
        canvas.withRotation(turn * 90f, 48f, 48f) {
            drawPath(STONE, linear(place, x1, y1, x2, y2, 0f to 0xFFEAA582, .5f to 0xFFC4735A, 1f to 0xFF8A4433))
            drawPath(STONE, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = GRAIN })
            val rim = linear(place, x1, y1, x2, y2, 0f to 0xCCFFD8BF, .5f to 0x1AFFD8BF, 1f to 0x00FFD8BF)
            rim.style = Paint.Style.STROKE
            rim.strokeWidth = 1.8f
            drawPath(STONE, rim)
        }
        put(canvas, motif, 0xFFF7B795.toInt(), 0xFFF7B795.toInt(), y = 23f, alpha = 178)
        put(canvas, motif, 0xFF260B06.toInt(), 0xFFFFD9BD.toInt())
    }

    // ---- Tools ---------------------------------------------------------------------------------------

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroke(color: Int, width: Float) =
        paint(color).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
        }

    private fun clear(color: Int, alpha: Float): Long =
        setAlphaComponent(color, (alpha * 255).toInt()).toLong() and 0xFFFFFFFF

    private fun bounds(path: Path) = RectF().also { path.computeBounds(it, true) }

    private fun colors(stops: Array<out Pair<Float, Number>>) = IntArray(stops.size) { stops[it].second.toInt() }

    private fun places(stops: Array<out Pair<Float, Number>>) = FloatArray(stops.size) { stops[it].first }

    /** A gradient whose ends are given in parts of [place], as in SVG. */
    private fun linear(place: RectF, x1: Float, y1: Float, x2: Float, y2: Float, vararg stops: Pair<Float, Number>) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                LinearGradient(
                    place.left + x1 * place.width(), place.top + y1 * place.height(), place.left + x2 * place.width(),
                    place.top + y2 * place.height(), colors(stops), places(stops), CLAMP,
                )
        }

    private fun radial(path: Path, x: Float, y: Float, r: Float, vararg stops: Pair<Float, Number>): Paint {
        val place = bounds(path)
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = gradient(place.left + x * place.width(), place.top + y * place.height(), r * place.width(), *stops)
        }
    }

    private fun gradient(x: Float, y: Float, r: Float, vararg stops: Pair<Float, Number>) =
        RadialGradient(x, y, r, colors(stops), places(stops), CLAMP)

    private inline fun Canvas.withScaled(scale: Float, block: Canvas.() -> Unit) = withSave {
        scale(scale, scale, 48f, 48f)
        block()
    }

    private const val FIELD = 96f
    private const val DRAWING = 48f

    /** Drawings leave this much of their field free on their own. */
    private const val BARE = 44f
    private const val MARK_SHARE = 1.72f
    private const val OWN_SHARE = 1.02f

    /** The part of an icon bitmap that the icon itself takes up. */
    private const val VISIBLE = 0.92f

    private val DROP = PathParser.createPathFromPathData("M48 3C78 3 93 18 93 48S78 93 48 93 3 78 3 48 18 3 48 3z")
    private val FLOE = PathParser.createPathFromPathData("M9 16L30 6l22 4 27-3 10 21-3 24 5 20-15 17-25-2-22 5L9 77l3-24-7-17z")
    private val STONE = PathParser.createPathFromPathData("M44 5C68 2 88 18 91 44s-13 46-41 48S7 80 5 54 18 8 44 5z")
    private val LENS = PathParser.createPathFromPathData("M-1 54c15 18 83 18 98 0-15 11-83 11-98 0z")
    private val CRACKS =
        PathParser.createPathFromPathData("M9 16l21 12 22-18M30 28L12 53M86 52L70 66l21 6M54 87l16-21M79 7l7 45")
    private val STAINS = PathParser.createPathFromPathData("M5 36l13 5 5 13 14 5M89 28l-11 5-3 11")

    private val LIGHTS =
        listOf(listOf(.2f, 0f, .75f, 1f), listOf(0f, .8f, 1f, .25f), listOf(.8f, 1f, .25f, 0f), listOf(1f, .2f, 0f, .75f))

    /** Fine dark dust, the same on every stone. */
    private val GRAIN by lazy {
        val dice = Random(4)
        val dust = IntArray(64 * 64) { Color.argb((dice.nextFloat() * dice.nextFloat() * 110).toInt(), 20, 5, 3) }
        BitmapShader(Bitmap.createBitmap(dust, 64, 64, Bitmap.Config.ARGB_8888), REPEAT, REPEAT)
    }
}
