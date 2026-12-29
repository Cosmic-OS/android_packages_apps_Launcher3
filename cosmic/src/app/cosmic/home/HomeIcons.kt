package app.cosmic.home

import app.cosmic.icons.PackStyle
import app.cosmic.icons.PackIcons
import app.cosmic.icons.PackDelegate
import app.cosmic.core.DockStyle
import com.android.launcher3.icons.IconShape
import com.android.launcher3.icons.FastBitmapDrawableDelegate.SimpleDelegateFactory
import com.android.launcher3.icons.FastBitmapDrawableDelegate
import app.cosmic.home.LateIcon.Companion.redrawn
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.view.View
import androidx.core.graphics.ColorUtils
import app.cosmic.core.AppLook
import app.cosmic.core.CosmicFiles
import app.cosmic.core.CosmicStore
import app.cosmic.core.CosmicThemes
import app.cosmic.core.IconChoice
import app.cosmic.ui.Drawings
import app.cosmic.ui.IconSheet
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.IconPacks
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.R
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.icons.LauncherIcons
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.popup.SystemShortcut
import java.time.LocalDate
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Icons and names on pages, in folders and in the dock: the style chosen for all of them, and what
 * was changed about a single app. The launcher's icon cache, which the drawer shares, knows nothing
 * of either.
 */
object HomeIcons {

    class Pack(val name: String, val packageName: String)

    private class Made(val bitmap: Bitmap? = null, val info: BitmapInfo? = null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val made = LruCache<String, Made>(300)

    /** Null for anything but an app: shortcuts and widgets can't be changed. */
    fun keyOf(info: ItemInfo): String? {
        if (info.itemType != Favorites.ITEM_TYPE_APPLICATION) return null
        return info.targetComponent?.let { "${it.flattenToString()}#${info.user.hashCode()}" }
    }

    @JvmStatic
    fun isOnHome(info: ItemInfo) = info.container >= 0 ||
        info.container == Favorites.CONTAINER_DESKTOP || info.container == Favorites.CONTAINER_HOTSEAT

    /** What was changed about one app. This theme's choice wins over the one for every theme. */
    fun changesTo(context: Context, key: String): AppLook? {
        val store = CosmicStore.get(context)
        return store.skin.value.look.apps[key] ?: store.state.value.apps[key]
    }

    /** Whether what was changed about an app counts in every theme. */
    fun isEverywhere(context: Context, key: String): Boolean {
        val store = CosmicStore.get(context)
        return key in store.state.value.apps && key !in store.skin.value.look.apps
    }

    /** Changes one app here, or everywhere if that was asked for before. */
    fun change(context: Context, key: String, block: (AppLook) -> AppLook) {
        val next = block(changesTo(context, key) ?: AppLook())
        if (isEverywhere(context, key)) {
            CosmicStore.get(context).update { it.copy(apps = it.apps.with(key, next)) }
        } else {
            val store = CosmicStore.get(context)
            store.updateLook(store.skin.value.theme.id) { it.copy(apps = it.apps.with(key, next)) }
        }
    }

    /** Moves what was changed about an app between this theme and all of them. */
    fun setEverywhere(context: Context, key: String, everywhere: Boolean) {
        val now = changesTo(context, key) ?: return
        CosmicStore.get(context).update { state ->
            if (everywhere) {
                state.copy(
                    apps = state.apps + (key to now),
                    looks = state.looks.mapValues { (_, look) -> look.copy(apps = look.apps - key) },
                )
            } else {
                val look = state.looks[state.themeId] ?: app.cosmic.core.Look()
                state.copy(
                    apps = state.apps - key,
                    looks = state.looks + (state.themeId to look.copy(apps = look.apps + (key to now))),
                )
            }
        }
    }

    /** Takes an app back to how it was. Returns what puts the changes back again. */
    fun reset(context: Context, key: String): () -> Unit {
        val store = CosmicStore.get(context)
        val theme = store.skin.value.theme.id
        val here = store.skin.value.look.apps[key]
        val everywhere = store.state.value.apps[key]
        fun set(here: AppLook?, everywhere: AppLook?) = store.update { state ->
            val look = state.looks[theme] ?: app.cosmic.core.Look()
            state.copy(
                apps = state.apps.with(key, everywhere),
                looks = state.looks + (theme to look.copy(apps = look.apps.with(key, here))),
            )
        }
        set(null, null)
        return { set(here, everywhere) }
    }

    /** Takes every app back to how it was, in every theme. Returns what puts the changes back again. */
    fun resetAll(context: Context): () -> Unit {
        val store = CosmicStore.get(context)
        val before = store.state.value
        store.update { state -> state.copy(apps = emptyMap(), looks = state.looks.mapValues { it.value.copy(apps = emptyMap()) }) }
        return {
            store.update { state ->
                state.copy(apps = before.apps, looks = state.looks.mapValues { (id, look) -> look.copy(apps = before.looks[id]?.apps.orEmpty()) })
            }
        }
    }

    private fun Map<String, AppLook>.with(key: String, look: AppLook?) =
        if (look == null || look.isBlank) this - key else this + (key to look)

    /**
     * How [info] is drawn on the home screen. [style] is the theme's treatment; null leaves out its
     * plate, or is Launchpad's.
     */
    fun dress(context: Context, info: ItemInfoWithIcon, original: FastBitmapDrawable, style: IconStyle?): FastBitmapDrawable {
        val key = keyOf(info)
        val own = key?.let { changesTo(context, it) }
        val choice = own?.style ?: CosmicStore.get(context).skin.value.look.homeIcons
        return draw(context, info, original, choice, own?.drawing, own?.picture, style)
    }

    /** As [dress], for one style and drawing, whatever has been chosen. */
    fun draw(
        context: Context,
        info: ItemInfoWithIcon,
        original: FastBitmapDrawable,
        choice: String,
        drawing: String?,
        picture: String?,
        style: IconStyle?,
    ): FastBitmapDrawable {
        val store = CosmicStore.get(context)
        val skin = store.skin.value
        val sketch = drawing?.takeIf(Drawings::has)
        if (picture != null) return build(context, info, original, "picture:$picture") { pictureIcon(context, picture) }
        val theme = if (choice == IconChoice.THEME) skin.theme else CosmicThemes.all.firstOrNull { it.id == choice }
        val component = info.targetComponent
        return when {
            theme != null && theme.drawsIcons -> {
                val tint = if (theme === skin.theme) {
                    IconTint(skin.theme.iconInk(skin.palette).argb, style?.plate)
                } else {
                    CosmicHome.tintOf(context, store.skinOf(theme))
                }
                if (sketch != null || component == null || info.itemType != Favorites.ITEM_TYPE_APPLICATION) {
                    tinted(context, info, original, tint, sketch)
                } else {
                    val accent = store.skinOf(theme).palette.accent.argb
                    val look = if (tint.plate != null) {
                        PackStyle.Whole(theme.id, accent)
                    } else {
                        // What lies behind Cygnus' own is dark or its accent, so there the drawing keeps to one colour.
                        PackStyle.Bare(tint.ink, if (skin.dock.style == DockStyle.SPIRAL) tint.ink else accent)
                    }
                    packed(context, info, component, original, tint, look)
                }
            }

            choice.startsWith(IconChoice.PACK) && component != null && sketch == null -> {
                val pack = choice.removePrefix(IconChoice.PACK)
                build(context, info, original, "$pack:${component.flattenToString()}:${LocalDate.now().dayOfMonth}") {
                    IconPacks.icon(context, pack, component)
                }
            }

            sketch != null -> build(context, info, original, "$sketch:${info.bitmap.color}") {
                sketchIcon(sketch, info.bitmap.color)
            }

            else -> original
        }
    }

    private val androidx.compose.ui.graphics.Color.argb: Int
        get() = (value shr 32).toInt()

    /** An app in one of Cosmic's packs. One without a mark of its own is shown in shades of the theme's ink in docks. */
    private fun packed(
        context: Context,
        info: ItemInfoWithIcon,
        component: ComponentName,
        original: FastBitmapDrawable,
        tint: IconTint,
        look: PackStyle,
    ): FastBitmapDrawable {
        val late = LateIcon<Bitmap>()
        val none = LateIcon<Bitmap>().apply { show(null) }
        val drawable = original.redrawn(late) { usual, host ->
            PackDelegate(late, GlyphDelegate(none, usual, host, tint.ink, null), host, bare = look is PackStyle.Bare)
        }
        PackIcons.load(context, component, info.user, info.bitmap, look, late)
        return drawable
    }

    private fun tinted(
        context: Context,
        info: ItemInfoWithIcon,
        original: FastBitmapDrawable,
        tint: IconTint,
        sketch: String?,
    ): FastBitmapDrawable {
        val late = LateIcon<Bitmap>()
        val drawable = original.redrawn(late) { usual, host -> GlyphDelegate(late, usual, host, tint.ink, tint.plate) }
        val component = info.targetComponent
        val ownIcon = true
        when {
            sketch != null -> late.show(sketchShape(sketch))

            component != null && ownIcon && info.itemType == Favorites.ITEM_TYPE_APPLICATION ->
                IconGlyphs.load(context, component, info.user, late::show)

            else -> late.show(null)
        }
        return drawable
    }

    /** An icon that has to be made first, which is done once and away from the screen's thread. */
    private fun build(
        context: Context,
        info: ItemInfoWithIcon,
        original: FastBitmapDrawable,
        name: String,
        make: () -> Drawable?,
    ): FastBitmapDrawable {
        val app = context.applicationContext
        val late = LateIcon<BitmapInfo>()
        val drawable = original.redrawn(late) { usual, host -> OwnIconDelegate(late, usual, host) }
        val key = "$name|${CosmicPrefs.getInstance(app).iconShape}"
        made[key]?.let {
            late.show(it.info)
            return drawable
        }
        scope.launch {
            val icon = runCatching {
                make()?.let { icon -> LauncherIcons.obtain(app).use { it.createBadgedIconBitmap(icon) } }
            }.getOrNull()
            made.put(key, Made(info = icon))
            withContext(Dispatchers.Main) { late.show(icon) }
        }
        return drawable
    }

    private fun pictureIcon(context: Context, name: String): Drawable? {
        val path = CosmicFiles.of(context, name).path
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
        val sample = max(1, minOf(size.outWidth, size.outHeight) / 400)
        val picture = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(sample) })
        return picture?.let { AdaptiveIconDrawable(ColorDrawable(Color.BLACK), CroppedPicture(it)) }
    }

    private fun sketchIcon(name: String, color: Int): Drawable {
        val ground = ColorUtils.setAlphaComponent(if (color == 0) 0xFF4A4F58.toInt() else color, 255)
        val ink = if (ColorUtils.calculateLuminance(ground) > 0.5) 0xFF1B1F24.toInt() else Color.WHITE
        return AdaptiveIconDrawable(ColorDrawable(ground), Sketch(name, ink))
    }

    private fun sketchShape(name: String): Bitmap {
        made["shape:$name"]?.bitmap?.let { return it }
        val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        Drawings.draw(Canvas(bitmap), name, 192f, Color.BLACK)
        made.put("shape:$name", Made(bitmap))
        return bitmap
    }

    /** The icon packs on this phone. Slow: call it away from the screen's thread. */
    fun packs(context: Context): List<Pack> {
        val packages = context.packageManager
        return IconPacks.intents
            .flatMap { packages.queryIntentActivities(it, PackageManager.GET_META_DATA) }
            .distinctBy { it.activityInfo.packageName }
            .map { Pack(it.loadLabel(packages).toString(), it.activityInfo.packageName) }
            .sortedBy { it.name.lowercase() }
    }

    class ChangeIcon(launcher: QuickstepLauncher, info: ItemInfo, view: View) :
        SystemShortcut<QuickstepLauncher>(R.drawable.gm_edit_24, R.string.cosmic_change_icon, launcher, info, view) {
        override fun onClick(view: View) {
            AbstractFloatingView.closeAllOpenViews(mTarget)
            IconSheet.show(mTarget, mItemInfo)
        }
    }
}

/** The colour of single-colour icons, and what is behind them. */
class IconTint(val ink: Int, val plate: IconStyle.Plate?)

/** An icon made for the home screen only. Draws nothing until [late] says what. */
private class OwnIconDelegate(
    private val late: LateIcon<BitmapInfo>,
    private val usual: FastBitmapDrawableDelegate,
    private val host: FastBitmapDrawable,
) : FastBitmapDrawableDelegate {
    private var own: FastBitmapDrawableDelegate? = null

    override fun onBoundsChange(bounds: Rect) = usual.onBoundsChange(bounds)

    override fun drawContent(info: BitmapInfo, iconShape: IconShape, canvas: Canvas, bounds: Rect, paint: Paint) {
        if (!late.ready) return
        val icon = late.value ?: return usual.drawContent(info, iconShape, canvas, bounds, paint)
        val drawn = own ?: SimpleDelegateFactory.newDelegate(icon, iconShape, paint, host).also { own = it }
        drawn.drawContent(icon, iconShape, canvas, bounds, paint)
    }
}

/** A layer of an adaptive icon, of which the phone's icon shape shows the middle two thirds. */
private abstract class IconLayer : Drawable() {
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private class CroppedPicture(private val picture: Bitmap) : IconLayer() {
    override fun draw(canvas: Canvas) {
        val side = minOf(picture.width, picture.height)
        val left = (picture.width - side) / 2
        val top = (picture.height - side) / 2
        val target = RectF(bounds).apply { inset(width() * 0.15f, height() * 0.15f) }
        canvas.drawBitmap(picture, Rect(left, top, left + side, top + side), target, Paint(Paint.FILTER_BITMAP_FLAG))
    }
}

private class Sketch(private val name: String, private val ink: Int) : IconLayer() {
    override fun draw(canvas: Canvas) {
        val size = bounds.width() * 0.38f
        canvas.save()
        canvas.translate(bounds.exactCenterX() - size / 2, bounds.exactCenterY() - size / 2)
        Drawings.draw(canvas, name, size, ink)
        canvas.restore()
    }
}
