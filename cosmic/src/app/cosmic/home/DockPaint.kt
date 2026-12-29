package app.cosmic.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import app.cosmic.base.launcher
import app.cosmic.core.DockSpec
import app.cosmic.core.DockStyle
import app.cosmic.core.Skin
import app.cosmic.glass.GlassKind
import app.cosmic.glass.GlassPane
import app.cosmic.ui.Drawings
import com.android.launcher3.R

/** Draws what a dock's apps lie on: rings, glass, ice and stones. Sizes are in dp, as in [DockSpec]. */
internal class DockPaint(private val context: Context, private val spec: DockSpec) {
    private val metrics = context.resources.displayMetrics
    private val dp = metrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val skin: Skin? get() = CosmicHome.skin(context)

    private fun fill(color: Int): Paint = paint.apply {
        reset()
        isAntiAlias = true
        this.color = color
    }

    private fun line(color: Int, width: Float): Paint = fill(color).apply {
        style = Paint.Style.STROKE
        strokeWidth = width * dp
    }

    private fun writing(size: Float, color: Int, align: Paint.Align = Paint.Align.CENTER): TextPaint = text.apply {
        reset()
        isAntiAlias = true
        textSize = size * metrics.scaledDensity
        typeface = skin?.body?.typeface
        this.color = color
        textAlign = align
    }

    /** Where text has to stand to be in the middle of a line at [y]. */
    private fun TextPaint.base(y: Float) = y - (fontMetrics.ascent + fontMetrics.descent) / 2

    // ---- Round icons ---------------------------------------------------------------------------------

    private val panes = mutableMapOf<Int, GlassPane>()
    private val place = Matrix()

    /** Glass with its middle at a point of [host], drawn [scale] times its size. False where there is nothing to see through. */
    private fun glass(canvas: Canvas, host: View, key: Int, left: Float, top: Float, width: Float, height: Float, corner: Float, tint: ComposeColor, kind: GlassKind, scale: Float = 1f): Boolean {
        val behind = runCatching { host.context.launcher }.getOrNull()?.cosmicHome?.env?.backdrop ?: return false
        behind.watch(host)
        place.reset()
        host.transformMatrixToGlobal(place)
        place.preTranslate(left + width / 2, top + height / 2)
        place.preScale(scale, scale)
        place.preTranslate(-width / 2, -height / 2)
        canvas.save()
        canvas.translate(left, top)
        val done = panes.getOrPut(key, ::GlassPane).draw(canvas, behind, place, width, height, corner, tint, kind, dp, skin?.look?.glass ?: 0.5f)
        canvas.restore()
        return done
    }

    fun disc(canvas: Canvas, x: Float, y: Float, radius: Float, front: Boolean, host: View, index: Int, scale: Float) {
        val palette = skin?.palette ?: return
        val kind = if (front) GlassKind.CHOSEN else if (spec.style == DockStyle.SPIRAL) GlassKind.CARD else GlassKind.CHIP
        val tint = if (front) palette.accent else palette.sheet
        if (glass(canvas, host, index, x - radius, y - radius, 2 * radius, 2 * radius, radius, tint, kind, scale)) return
        canvas.drawCircle(x, y, radius, fill(if (front) palette.accent.toArgb() else ColorUtils.setAlphaComponent(palette.sheet.toArgb(), 0xDC)))
        canvas.drawCircle(x, y, radius - dp / 2, line(palette.line.toArgb(), 1f))
    }

    /** The bar apps stand on. */
    fun bar(canvas: Canvas, host: View, left: Float, right: Float, height: Float) {
        val palette = skin?.palette ?: return
        if (glass(canvas, host, -1, left, 0f, right - left, height, height / 2, palette.sheet, GlassKind.CHIP)) return
        canvas.drawRoundRect(left, 0f, right, height, height / 2, height / 2, fill(ColorUtils.setAlphaComponent(palette.sheet.toArgb(), 0xB0)))
    }

    /** What is written on the search bar. */
    fun search(canvas: Canvas, width: Float, height: Float) {
        val ink = skin?.palette?.ink?.toArgb() ?: return
        val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        fun icon(name: String, x: Float) {
            canvas.save()
            canvas.translate(if (rtl) width - x - 19 * dp else x, height / 2 - 9.5f * dp)
            Drawings.draw(canvas, name, 19 * dp, ink)
            canvas.restore()
        }
        icon("find", 20 * dp)
        if (runCatching { context.launcher.cosmicHome.env.voiceSearch() }.getOrNull() != null) icon("mic", width - 39 * dp)
        val pen = writing(16f, ink, if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT)
        val room = width - 52 * dp - 52 * dp
        val text = TextUtils.ellipsize(context.getString(R.string.cosmic_search_or_open), pen, room, TextUtils.TruncateAt.END).toString()
        canvas.drawText(text, if (rtl) width - 52 * dp else 52 * dp, pen.base(height / 2), pen)
    }

    /** Draws something in one colour that can be read on the accent. */
    fun inFront(canvas: Canvas, x: Float, y: Float, half: Float, draw: () -> Boolean): Boolean {
        val palette = skin?.palette ?: return draw()
        paint.reset()
        paint.colorFilter = PorterDuffColorFilter(palette.onAccent.toArgb(), PorterDuff.Mode.SRC_IN)
        canvas.saveLayer(x - half, y - half, x + half, y + half, paint)
        return draw().also { canvas.restore() }
    }

    fun name(canvas: Canvas, name: String, x: Float, y: Float, alpha: Float) {
        val palette = skin?.palette ?: return
        if (alpha <= 0.02f || name.isEmpty()) return
        val pen = writing(14.5f, palette.ink.copy(alpha = alpha).toArgb())
        pen.setShadowLayer(4 * dp, 0f, dp, ColorUtils.setAlphaComponent(Color.BLACK, (alpha * 140).toInt()))
        canvas.drawText(name, x, pen.base(y), pen)
    }

    private var ringsFor = 0f
    private var ringShader: RadialGradient? = null

    /** A second set of rings, seen from close by. */
    fun rings(canvas: Canvas, centre: PointF, width: Int, bottom: Int) {
        val radius = 410 * dp
        if (ringsFor != centre.y) {
            ringsFor = centre.y
            // From the inside out: how far, and how strong the ice is there.
            val bands = listOf(
                0f to 0x008C7555L, 0.886f to 0x008C7555L, 0.89f to 0x388C7555L, 0.91f to 0x38D9C6A4L, 0.916f to 0x238C7555L, 0.93f to 0x33D9C6A4L,
                0.942f to 0x126D5A40L, 0.944f to 0x006D5A40L, 0.949f to 0x00CDB994L, 0.951f to 0x2FCDB994L, 0.975f to 0x2AA08A6AL, 0.986f to 0x38D9C6A4L,
                0.99f to 0x00D9C6A4L, 1f to 0x00D9C6A4L,
            )
            ringShader = RadialGradient(
                centre.x, centre.y, radius, bands.map { it.second.toInt() }.toIntArray(), bands.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP,
            )
        }
        fill(Color.BLACK).shader = ringShader
        val side = 14 * dp
        canvas.drawRect(-side, centre.y - radius, width + side, bottom.toFloat(), paint)
    }

    // ---- Ice ------------------------------------------------------------------------------------------

    private fun shape(canvas: Canvas, place: Rect, points: FloatArray, top: Int, bottom: Int) {
        val path = Path()
        for (i in points.indices step 2) {
            val x = place.left + points[i] / 100 * place.width()
            val y = place.top + points[i + 1] / 100 * place.height()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        fill(Color.WHITE).shader = LinearGradient(0f, place.top.toFloat(), place.width() * 0.17f, place.bottom.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        canvas.drawPath(path, paint)
    }

    fun floe(canvas: Canvas, place: Rect, index: Int) = shape(canvas, place, FLOES[index % FLOES.size], 0xF2FFFFFF.toInt(), 0xE6E3EEF5.toInt())

    fun searchFloe(canvas: Canvas, place: Rect) {
        shape(canvas, place, SEARCH_FLOE, 0xF2EEF5F9.toInt(), 0xF2D3E2EC.toInt())
        val y = place.exactCenterY()
        val x = place.left + 26 * dp
        canvas.save()
        canvas.translate(x, y - 8.5f * dp)
        Drawings.draw(canvas, "find", 17 * dp, SEARCH_INK)
        canvas.restore()
        val pen = writing(14.5f, SEARCH_INK, Paint.Align.LEFT)
        canvas.drawText(context.getString(R.string.cosmic_search_or_open), x + 25 * dp, pen.base(y), pen)
    }

    // ---- Words ----------------------------------------------------------------------------------------

    fun wordWidth(word: String): Int = writing(spec.textSize, Color.WHITE).measureText(word.lowercase()).toInt()

    fun word(canvas: Canvas, word: String, x: Float, y: Float, height: Int, dot: Boolean) {
        val palette = skin?.palette ?: return
        val pen = writing(spec.textSize, palette.ink.toArgb(), Paint.Align.LEFT)
        shade(pen)
        val fit = TextUtils.ellipsize(word.lowercase(), pen, 158 * dp, TextUtils.TruncateAt.END).toString()
        canvas.drawText(fit, x, pen.base(y + height / 2f), pen)
        if (dot) canvas.drawCircle(x + pen.measureText(fit) + 9 * dp, y + height / 2f - 5 * dp, 3.5f * dp, fill(palette.accent.toArgb()))
    }

    private fun shade(pen: TextPaint) {
        if (skin?.overPicture == true) pen.setShadowLayer(4 * dp, 0f, dp, 0x8C000000.toInt())
    }

    fun allApps(canvas: Canvas, width: Float, height: Float) {
        val palette = skin?.palette ?: return
        val pen = writing(spec.textSize, palette.ink.toArgb(), Paint.Align.RIGHT)
        shade(pen)
        val word = context.getString(R.string.cosmic_all_apps_word)
        val base = pen.base(height / 2)
        canvas.drawText(word, width, base, pen)
        val foot = base + 7 * dp
        canvas.drawLine(width - pen.measureText(word), foot, width, foot, line(palette.accent.toArgb(), 1f))
    }

    fun allAppsPill(canvas: Canvas, width: Float, height: Float) {
        val palette = skin?.palette ?: return
        val pen = writing(14.5f, palette.ink.toArgb())
        canvas.drawText(context.getString(R.string.cosmic_all_apps_key), width / 2, pen.base(height / 2), pen)
    }

    // ---- Stones ------------------------------------------------------------------------------

    fun stone(canvas: Canvas, x: Float, y: Float, index: Int) {
        box.set(x - 30 * dp, y - 28 * dp, x + 30 * dp, y + 28 * dp)
        val shadow = RectF(box.left + 5 * dp, box.bottom - 9 * dp, box.right - 5 * dp, box.bottom + 9 * dp)
        fill(Color.BLACK).shader = RadialGradient(0f, 0f, 1f, 0xA01A0805.toInt(), 0x001A0805, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(android.graphics.Matrix().apply {
                setScale(shadow.width() / 2, shadow.height() / 2)
                postTranslate(shadow.centerX(), shadow.centerY())
            })
        }
        canvas.drawRect(shadow, paint)
        val even = index % 2 == 1
        fill(Color.BLACK).shader = LinearGradient(
            box.centerX(), box.top, box.centerX() + 10 * dp, box.top + box.height() * 0.78f,
            if (even) 0xFF8A4B38.toInt() else 0xFF7B4232.toInt(), if (even) 0xFF4A241C.toInt() else 0xFF43201A.toInt(), Shader.TileMode.CLAMP,
        )
        canvas.drawPath(stone(box, index), paint)
    }

    private companion object {
        const val SEARCH_INK = 0xFF3C505E.toInt()

        /** The broken edges of the pieces of ice, in hundredths of their width and height. */
        val FLOES = listOf(
            floatArrayOf(7f, 12f, 58f, 0f, 97f, 9f, 90f, 92f, 40f, 86f, 0f, 95f),
            floatArrayOf(4f, 8f, 60f, 2f, 93f, 12f, 99f, 60f, 88f, 89f, 0f, 92f),
            floatArrayOf(1f, 13f, 40f, 3f, 99f, 8f, 92f, 50f, 97f, 95f, 50f, 87f, -1f, 90f, 7f, 58f),
            floatArrayOf(6f, 8f, 52f, 0f, 96f, 10f, 89f, 93f, 45f, 87f, 4f, 96f, -1f, 52f),
            floatArrayOf(3f, 10f, 45f, 4f, 92f, 14f, 100f, 90f, 50f, 88f, -4f, 93f),
        )
        val SEARCH_FLOE = floatArrayOf(0f, 10f, 22f, 4f, 47f, 11f, 71f, 3f, 99f, 9f, 97.5f, 80f, 80f, 96f, 52f, 89f, 28f, 98f, 2f, 88f)
    }
}

/** The outline of a stone that fills [box]. */
internal fun stone(box: RectF, index: Int): Path = Path().apply {
    // Each corner has a radius across and one down, clockwise from the upper left.
    val (across, down) = when {
        index % 2 == 1 -> listOf(.46f, .54f, .55f, .45f) to listOf(.56f, .64f, .36f, .44f)
        index % 5 == 2 -> listOf(.5f, .5f, .42f, .58f) to listOf(.66f, .54f, .46f, .34f)
        else -> listOf(.54f, .46f, .47f, .53f) to listOf(.62f, .58f, .42f, .38f)
    }
    addRoundRect(box, FloatArray(8) { if (it % 2 == 0) across[it / 2] * box.width() else down[it / 2] * box.height() }, Path.Direction.CW)
}
