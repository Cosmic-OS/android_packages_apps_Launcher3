package app.cosmic.home

import java.util.WeakHashMap
import java.util.Collections
import com.android.launcher3.icons.IconShape
import com.android.launcher3.icons.FastBitmapDrawableDelegate
import android.graphics.Shader
import android.graphics.LinearGradient
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.UserHandle
import android.util.LruCache
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.FastBitmapDrawable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The single-colour shapes that apps supply for themed icons, cropped so that they all fill their box alike. */
object IconGlyphs {

    private class Glyph(val bitmap: Bitmap?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cache = LruCache<String, Glyph>(200)

    /** Calls back on the main thread, straight away when the shape is known. Null means the app has none. */
    fun load(context: Context, component: ComponentName, user: UserHandle, onLoaded: (Bitmap?) -> Unit) {
        val key = "${component.flattenToString()}#${user.hashCode()}"
        cache[key]?.let {
            onLoaded(it.bitmap)
            return
        }
        val launcherApps = context.applicationContext.getSystemService(LauncherApps::class.java)
        scope.launch {
            val shape = runCatching {
                launcherApps.resolveActivity(Intent().setComponent(component), user)?.getIcon(0)?.let(::shapeOf)
            }.getOrNull()
            cache.put(key, Glyph(shape))
            withContext(Dispatchers.Main) { onLoaded(shape) }
        }
    }

    private fun shapeOf(icon: Drawable): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || icon !is AdaptiveIconDrawable) return null
        val layer = icon.monochrome?.mutate() ?: return null
        val bitmap = Bitmap.createBitmap(LAYER_PX, LAYER_PX, Bitmap.Config.ARGB_8888)
        layer.setBounds(0, 0, LAYER_PX, LAYER_PX)
        layer.draw(Canvas(bitmap))
        return crop(bitmap)
    }

    private fun crop(bitmap: Bitmap): Bitmap? {
        val size = bitmap.width
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        val box = Rect(size, size, -1, -1)
        for (y in 0 until size) {
            for (x in 0 until size) {
                if ((pixels[y * size + x] ushr 24) > 24) {
                    box.set(minOf(box.left, x), minOf(box.top, y), maxOf(box.right, x), maxOf(box.bottom, y))
                }
            }
        }
        if (box.right < box.left) return null
        // A layer that fills its canvas is a full-bleed picture, not a shape.
        if (box.width() > size * 0.95f && box.height() > size * 0.95f) return null
        val side = maxOf(box.width(), box.height()) + 1
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(
            bitmap,
            (side - box.width()) / 2f - box.left,
            (side - box.height()) / 2f - box.top,
            null,
        )
        return out
    }

    private const val LAYER_PX = 288
}

/**
 * What an icon shows once that is known, which can be later. Every copy of its drawable shares it. Null is the
 * app's usual icon.
 */
class LateIcon<T : Any> {
    private val shownIn = Collections.newSetFromMap(WeakHashMap<Drawable, Boolean>())

    @Volatile var ready = false
        private set
    var value: T? = null
        private set

    fun show(value: T?) {
        this.value = value
        ready = true
        // Icons are made on other threads as well, and any of them may be gone by the time it is reached.
        val all = synchronized(shownIn) { ArrayList<Drawable>(shownIn.size).also { for (drawable in shownIn) it.add(drawable) } }
        all.forEach(Drawable::invalidateSelf)
    }

    fun shownIn(drawable: Drawable) {
        synchronized(shownIn) { shownIn += drawable }
    }

    companion object {
        /** A copy of this icon, badge and all, that is drawn by what [make] returns. It gets the usual way to draw it. */
        fun FastBitmapDrawable.redrawn(
            late: LateIcon<*>,
            make: (usual: FastBitmapDrawableDelegate, host: FastBitmapDrawable) -> FastBitmapDrawableDelegate,
        ): FastBitmapDrawable {
            val state = constantState
            return state.copy(
                delegateFactory = { info, shape, paint, host ->
                    late.shownIn(host)
                    make(state.delegateFactory.newDelegate(info, shape, paint, host), host)
                },
            ).newDrawable()
        }
    }
}

/**
 * An app icon in the theme's text colour: the app's own single-colour shape if it has one, otherwise
 * its usual icon in shades of that colour. Draws nothing until [late] says which.
 */
class GlyphDelegate(
    private val late: LateIcon<Bitmap>,
    private val usual: FastBitmapDrawableDelegate,
    private val host: FastBitmapDrawable,
    private val ink: Int,
    private val plate: IconStyle.Plate?,
) : FastBitmapDrawableDelegate {

    private val alpha get() = host.alpha
    private val shades = shadesOf(ink)
    private val glyphPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_IN)
    }
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    override fun onBoundsChange(bounds: Rect) = usual.onBoundsChange(bounds)

    override fun drawContent(info: BitmapInfo, iconShape: IconShape, canvas: Canvas, bounds: Rect, paint: Paint) {
        if (!late.ready) return
        val shape = late.value
        if (shape == null) {
            val filter = paint.colorFilter
            if (!host.isDisabled) paint.colorFilter = shades
            usual.drawContent(info, iconShape, canvas, bounds, paint)
            paint.colorFilter = filter
            return
        }
        box.set(bounds)
        if (plate == null) {
            // Bare shapes read larger than framed icons of the same size.
            box.inset(bounds.width() * 0.07f, bounds.height() * 0.07f)
        } else {
            drawPlate(canvas, plate)
            box.inset(box.width() * 0.25f, box.height() * 0.25f)
        }
        glyphPaint.alpha = if (host.isDisabled) alpha / 3 else alpha
        canvas.drawBitmap(shape, null, box, glyphPaint)
    }

    private fun drawPlate(canvas: Canvas, plate: IconStyle.Plate) {
        // Launcher icons leave this much room around their shape.
        box.inset(box.width() * 0.04f, box.height() * 0.04f)
        val corner = box.width() * plate.corner
        platePaint.style = Paint.Style.FILL
        platePaint.color = plate.fill
        if (plate.foot != plate.fill) {
            platePaint.shader = LinearGradient(box.centerX(), box.top, box.right, box.bottom, plate.fill, plate.foot, Shader.TileMode.CLAMP)
            platePaint.alpha = alpha
        } else {
            platePaint.alpha = Color.alpha(plate.fill) * alpha / 255
        }
        if (plate.stone) canvas.drawPath(stone(box, 0), platePaint) else canvas.drawRoundRect(box, corner, corner, platePaint)
        platePaint.shader = null
        if (plate.under != 0) {
            canvas.save()
            canvas.clipRect(box.left, box.bottom - box.height() * 0.055f, box.right, box.bottom)
            platePaint.color = plate.under
            platePaint.alpha = Color.alpha(plate.under) * alpha / 255
            canvas.drawRoundRect(box, corner, corner, platePaint)
            canvas.restore()
        }
        if (plate.outline == 0) return
        platePaint.style = Paint.Style.STROKE
        platePaint.strokeWidth = plate.outlineWidth.toFloat()
        platePaint.color = plate.outline
        platePaint.alpha = Color.alpha(plate.outline) * alpha / 255
        canvas.drawRoundRect(box, corner, corner, platePaint)
    }

    override fun isThemed() = true

    override fun getIconColor(info: BitmapInfo) = ink

    private companion object {
        fun shadesOf(ink: Int): ColorFilter {
            fun row(channel: Int): List<Float> {
                val part = channel / 255f
                return listOf(0.21f * part, 0.50f * part, 0.09f * part, 0f, 255f * 0.2f * part)
            }
            val rows = row(Color.red(ink)) + row(Color.green(ink)) + row(Color.blue(ink)) + listOf(0f, 0f, 0f, 0.85f, 0f)
            return ColorMatrixColorFilter(rows.toFloatArray())
        }
    }
}
