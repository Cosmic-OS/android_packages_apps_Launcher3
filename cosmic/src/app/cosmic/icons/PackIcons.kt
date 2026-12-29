package app.cosmic.icons

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.InsetDrawable
import android.os.UserHandle
import android.util.LruCache
import app.cosmic.home.LateIcon
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.icons.FastBitmapDrawableDelegate
import com.android.launcher3.icons.GraphicsUtils.resizeToContentSize
import com.android.launcher3.icons.IconShape
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How a pack draws an app: [pack] is the id of the theme it belongs to. */
sealed interface PackStyle {
    /** Cut from the theme's material. */
    data class Whole(val pack: String, val accent: Int) : PackStyle

    /** The drawing alone, for something that is its plate already. */
    data class Bare(val one: Int, val two: Int) : PackStyle
}

/** Makes the icons of Cosmic's packs, once each and away from the screen's thread. */
object PackIcons {
    private class Made(val bitmap: Bitmap?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val motifs = LruCache<String, Motif>(200)
    private val made = LruCache<String, Made>(400)

    /** Shows the icon of [app] in [late], straight away if it was made before. [usual] is what the app itself brings. */
    fun load(context: Context, app: ComponentName, user: UserHandle, usual: BitmapInfo, style: PackStyle, late: LateIcon<Bitmap>) {
        val name = "${app.flattenToString()}#${user.hashCode()}|${LocalDate.now().dayOfMonth}"
        val key = "$name|$style"
        made[key]?.let { return late.show(it.bitmap) }
        val here = context.applicationContext
        scope.launch {
            val icon = runCatching {
                val motif = motifs[name] ?: motifOf(here, app, user, usual).also { motifs.put(name, it) }
                val size = InvariantDeviceProfile.INSTANCE.get(here).iconBitmapSize
                when (style) {
                    is PackStyle.Whole -> Materials.render(style.pack, style.accent, motif, (motif as? Motif.Drawn)?.index ?: app.packageName.hashCode(), size)
                    is PackStyle.Bare -> Materials.renderBare(motif, style.one, style.two, size)
                }
            }.getOrNull()
            made.put(key, Made(icon))
            withContext(Dispatchers.Main) { late.show(icon) }
        }
    }

    private fun motifOf(context: Context, app: ComponentName, user: UserHandle, usual: BitmapInfo): Motif {
        val drawing = AppDrawings.get(context).drawingOf(app)
        if (drawing >= 0) return Motif.Drawn(drawing)
        val icon = context.getSystemService(LauncherApps::class.java)!!.resolveActivity(Intent().setComponent(app), user)?.getIcon(0)
        val mark = (icon as? AdaptiveIconDrawable)?.monochrome
        if (mark != null) {
            val mask = Bitmap.createBitmap(MASK, MASK, Bitmap.Config.ALPHA_8)
            InsetDrawable(mark, -AdaptiveIconDrawable.getExtraInsetFraction()).apply {
                setBounds(0, 0, MASK, MASK)
                draw(Canvas(mask))
            }
            return Motif.Mark(mask)
        }
        // Icons may live in the graphics memory, where a normal canvas can't read them.
        val own = usual.icon
        return Motif.Own(if (own.config == Bitmap.Config.HARDWARE) own.copy(Bitmap.Config.ARGB_8888, false) else own)
    }

    private const val MASK = 192
}

/** Draws an icon of a pack in its own colours, or what [without] draws for an app that has none. Nothing until [late] says which. */
class PackDelegate(
    private val late: LateIcon<Bitmap>,
    private val without: FastBitmapDrawableDelegate,
    private val host: FastBitmapDrawable,
    private val bare: Boolean,
) : FastBitmapDrawableDelegate {
    private val pen = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    override fun onBoundsChange(bounds: Rect) = without.onBoundsChange(bounds)

    override fun drawContent(info: BitmapInfo, iconShape: IconShape, canvas: Canvas, bounds: Rect, paint: Paint) {
        if (!late.ready) return
        val picture = late.value ?: return without.drawContent(info, iconShape, canvas, bounds, paint)
        pen.alpha = if (host.isDisabled) host.alpha / 3 else host.alpha
        canvas.resizeToContentSize(bounds, picture.width.toFloat(), picture.height.toFloat()) {
            // The packs leave a margin of 3 in 96, the launcher's own icons go to the edge.
            if (!bare) scale(FILL, FILL, picture.width / 2f, picture.height / 2f)
            drawBitmap(picture, 0f, 0f, pen)
        }
    }

    override fun isThemed() = true

    private companion object {
        const val FILL = 96f / 91f
    }
}
