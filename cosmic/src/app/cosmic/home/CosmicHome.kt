package app.cosmic.home

import app.cosmic.glass.GlassKind
import app.cosmic.glass.GlassDrawable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import android.graphics.Rect
import com.android.launcher3.Workspace
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import app.cosmic.core.CosmicSheet
import app.cosmic.core.CosmicStore
import app.cosmic.core.DockSpec
import app.cosmic.core.DockStyle
import app.cosmic.core.Skin
import app.cosmic.core.ThemePages
import app.cosmic.core.WallpaperKind
import app.cosmic.ui.IconMenu
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.launcher
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.BubbleTextView
import com.android.launcher3.CellLayout
import com.android.launcher3.DeviceProfile
import com.android.launcher3.R
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.util.Themes
import com.android.launcher3.views.ActivityContext
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What the launcher's own views ask of the active theme. Null answers mean "look as stock does". */
object CosmicHome {

    @JvmStatic
    fun skin(context: Context): Skin? = CosmicStore.get(context).skin.value.takeUnless { it.theme.plain }

    @JvmStatic
    fun dock(context: Context): DockSpec? = skin(context)?.dock

    /** Whether the launcher's own strip of date and weather is on the first page. Themes have their own. */
    @JvmStatic
    fun hasGlance(context: Context): Boolean =
        false

    /** The cells of page [screen] that the theme has for itself, by column and row. */
    @JvmStatic
    fun coveredCells(context: Context, screen: Int, columns: Int, rows: Int): Array<BooleanArray>? =
        skin(context)?.let { ThemePages.covered(it, screen, columns, rows) }

    /** As above, for code that has no context. */
    @JvmStatic
    fun coveredCells(screen: Int, columns: Int, rows: Int): Array<BooleanArray>? =
        CosmicStore.current?.skin?.value?.takeUnless { it.theme.plain }?.let { ThemePages.covered(it, screen, columns, rows) }

    /** Puts the theme's own things on a new page, if it is one of the theme's. */
    @JvmStatic
    fun onPageCreated(context: Context, page: CellLayout, screen: Int) {
        val launcher: QuickstepLauncher? = runCatching { context.launcher }.getOrNull()
        if (launcher == null || skin(context) == null || screen !in 0 until ThemePages.COUNT) return
        page.setThemePage(ThemePageView(context, screen))
        page.setThemeCells(coveredCells(context, screen, page.countX, page.countY))
    }

    /** The pages of a home, of which a theme always has its own two in front. */
    @JvmStatic
    fun pageOrder(screens: IntArray): IntArray {
        val kept = CosmicPrefs.current?.screenOrder.orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it >= 0 }
        val themed = CosmicStore.current?.skin?.value?.theme?.plain == false
        return ((if (themed) (0 until ThemePages.COUNT).toList() else emptyList()) + kept + screens.toList()).distinct().toIntArray()
    }

    /** What dims the sky behind the app drawer. */
    @JvmStatic
    fun veil(context: Context): Int =
        (if (skin(context)?.palette?.dark == false) 0x8CE8F1F7 else 0x8C04050A).toInt()

    /** Whether [widget] is one of Cosmic's own on a themed home, and so offers a way to Customise. */
    @JvmStatic
    fun hasMenu(context: Context, widget: AppWidgetProviderInfo): Boolean =
        skin(context) != null && PieceKind.of(widget.provider) != null

    @JvmStatic
    fun openMenu(context: Context) {
        context.launcher.cosmicHome.env.sheet = CosmicSheet.Customise()
    }

    /** Dresses an app, shortcut or folder that sits on a page or in the dock. */
    @JvmStatic
    fun style(child: View, inDock: Boolean) {
        val skin = skin(child.context)
        if (skin == null) {
            // Launchpad's look is stock's. Only the text follows what is really behind it.
            val name = (child as? FolderIcon)?.folderName ?: child as? BubbleTextView
            name?.setTextColor(ink(child.context))
            return
        }
        when (child) {
            is BubbleTextView -> child.setCosmicStyle(styleFor(child.context, skin, inDock))

            is FolderIcon -> {
                child.folderName.setCosmicStyle(styleFor(child.context, skin, inDock = false))
                if (inDock) child.setTextVisible(false)
                val profile = profileOf(child.context)
                val room = (skin.dock.iconSize + 12f) * child.resources.displayMetrics.density
                val scale = if (inDock) minOf(1f, room / profile.folderProfile.folderIconSizePx) else 1f
                child.setCosmicScale(scale)
                child.background = if (inDock) dockStyle(child.context, skin).newBackground(child, scale) else null
                child.folderBackground.setBgColor(folderColor(child.context, 0))
                child.invalidate()
            }
        }
    }

    /** Draws [original] as chosen for the home screen. [style] is null on Launchpad. */
    @JvmStatic
    fun icon(context: Context, style: IconStyle?, info: ItemInfoWithIcon, original: FastBitmapDrawable): FastBitmapDrawable =
        HomeIcons.dress(context, info, original, style)

    /** The same for the little icons shown on a closed folder. */
    @JvmStatic
    fun folderItemIcon(context: Context, info: ItemInfoWithIcon, original: FastBitmapDrawable): FastBitmapDrawable =
        HomeIcons.dress(context, info, original, style = null)

    /** The name someone gave an app on the home screen. */
    @JvmStatic
    fun label(context: Context, info: ItemInfo): CharSequence? =
        HomeIcons.keyOf(info)?.let { HomeIcons.changesTo(context, it)?.name }

    /** The colour of text that stands on the pages. On the phone's wallpaper, Launchpad leaves it to Android. */
    @JvmStatic
    fun ink(context: Context): Int {
        val skin = CosmicStore.get(context).skin.value
        val phone = skin.theme.plain && skin.wallpaper == WallpaperKind.PHONE
        return if (phone) Themes.getAttrColor(context, R.attr.workspaceTextColor) else skin.palette.ink.toArgb()
    }

    /** Whether a theme with a bright sky is showing it, so what stands on it has to be dark. */
    @JvmStatic
    fun isBright(context: Context): Boolean = skin(context)?.palette?.dark == false

    /** Whether the launcher uses Android's dark colours. Null leaves it to the phone, as Launchpad does. */
    @JvmStatic
    fun wantsNight(context: Context): Boolean? = skin(context)?.palette?.dark

    /** Worlds are drawn for a phone held upright, so on phones they don't turn. Tablets have room for them either way. */
    @JvmStatic
    fun staysUpright(context: Context): Boolean = skin(context)?.theme?.plain == false

    /** The pages have moved to [offset], from 0 to 1. */
    @JvmStatic
    fun onWallpaperOffset(context: Context, offset: Float) {
        context.launcher.cosmicHome.env.pageOffset = offset
    }

    /** The pages have been scrolled, perhaps only part of the way. */
    @JvmStatic
    fun onPageScroll(workspace: Workspace<*>) {
        val launcher: QuickstepLauncher = runCatching { workspace.context.launcher }.getOrNull() ?: return
        if (workspace.pageCount < 1) return
        val start = workspace.getScrollForPage(0)
        val twoPages = launcher.deviceProfile.deviceProperties.isTwoPanels
        val next = if (twoPages) 2 else 1
        val step = if (workspace.pageCount > next) workspace.getScrollForPage(next) - start else 0
        launcher.cosmicHome.env.sky.run {
            this.twoPages = twoPages
            page = if (step == 0) 0f else ((workspace.scrollX - start) / step.toFloat()).coerceIn(-0.3f, workspace.pageCount - 0.7f)
            poke()
        }
        followPages(launcher)
    }

    /** Moves a dock that changes from page to page. */
    private fun followPages(launcher: QuickstepLauncher) = launcher.hotseat.dock?.onPageMoved()

    @JvmStatic
    fun onTouch(context: Context) {
        runCatching { context.launcher }.getOrNull()?.cosmicHome?.env?.sky?.poke()
    }

    @JvmStatic
    fun accent(context: Context): Int = CosmicStore.get(context).skin.value.palette.accent.toArgb()

    /** How the active theme draws icons on its pages. */
    fun iconStyle(context: Context): IconStyle? = skin(context)?.let { styleFor(context, it, inDock = false) }

    /** How [skin] colours icons when it isn't the one showing. The plate brings its theme's background along. */
    fun tintOf(context: Context, skin: Skin): IconTint {
        val plate = styleFor(context, skin, inDock = false).plate
        val ground = skin.palette.base.copy(alpha = 1f).toArgb()
        val solid = plate?.run { copy(fill = ColorUtils.compositeColors(fill, ground), foot = ColorUtils.compositeColors(foot, ground)) }
        return IconTint(skin.theme.iconInk(skin.palette).toArgb(), solid)
    }

    /** A pill of the theme's glass that turns red, or a white one where there is no theme. */
    @JvmStatic
    fun styleDropTarget(button: TextView) {
        val corner = 99 * button.resources.displayMetrics.density
        fun pill(color: Int) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = corner
        }
        val red = 0xFFC0271F.toInt()
        val chosen = intArrayOf(android.R.attr.state_selected)
        button.background = StateListDrawable().apply {
            addState(chosen, IconMenu.pill(button, Color(red)) ?: pill(red))
            addState(intArrayOf(), IconMenu.pill(button) ?: pill(0xFFFFFFFF.toInt()))
        }
        val ink = IconMenu.ink(button.context) ?: 0xFF14181D.toInt()
        button.setTextColor(ColorStateList(arrayOf(chosen, intArrayOf()), intArrayOf(0xFFFFFFFF.toInt(), ink)))
        button.compoundDrawableTintList = button.textColors
    }

    private val Context.edits: HomeEdits get() = launcher.cosmicHome.edits

    @JvmStatic
    fun removedMessage(context: Context, info: ItemInfo): CharSequence =
        context.getString(R.string.cosmic_removed, context.edits.nameOf(info))

    @JvmStatic
    fun nameFolder(context: Context, icon: FolderIcon, first: ItemInfo, second: ItemInfo) =
        context.edits.nameFolder(icon, first, second)

    @JvmStatic
    fun showNoRoom(context: Context, show: Boolean) = context.edits.showNoRoom(show)

    @JvmStatic
    fun isLocked(context: Context) = CosmicPrefs.getInstance(context).lockHomeScreen.firstCached()

    @JvmStatic
    fun sayLocked(context: Context) = context.edits.say(R.string.cosmic_locked)

    @JvmStatic
    fun onPagesChanged(context: Context) = context.edits.onPagesChanged()

    /** Centres an app or folder in its slot of the dock. */
    @JvmStatic
    fun padDockItem(child: View, height: Int, pageIconSize: Int) {
        val style = (child as? BubbleTextView)?.cosmicStyle
        if (style != null) style.pad(child, height) else child.setPadding(0, (height - pageIconSize) / 2, 0, 0)
    }

    @JvmStatic
    fun dockBackground(context: Context): Drawable? = skin(context)?.takeIf { it.dock.rail }?.let { skin ->
        // It ends outside the screen on three sides, so only the edge towards the pages bends what is behind it.
        val far = (72 * context.resources.displayMetrics.density).roundToInt()
        val beyond = if (skin.look.dockLeft) Rect(far, far, 0, far) else Rect(0, far, far, far)
        runCatching { context.launcher.hotseat }.getOrNull()?.let { skin.glass(it, 0.dp, GlassKind.CHIP, beyond) }
    }

    @JvmStatic
    fun folderColor(context: Context, fallback: Int): Int = skin(context)?.palette?.fill?.toArgb() ?: fallback

    internal fun dockStyle(context: Context, skin: Skin) = styleFor(context, skin, inDock = true)

    private fun styleFor(context: Context, skin: Skin, inDock: Boolean): IconStyle {
        val palette = skin.palette
        val metrics = context.resources.displayMetrics
        fun px(dp: Float) = (dp * metrics.density).roundToInt()
        val outline = if (skin.theme.cardLine) palette.line.toArgb() else 0
        if (!inDock) {
            val plate = skin.theme.plate(palette)
            val profile = profileOf(context)
            return IconStyle(
                dock = false,
                horizontal = false,
                iconSize = profile.workspaceProfile.iconSizePx,
                textSize = profile.workspaceProfile.iconTextSizePx.toFloat(),
                gap = profile.workspaceProfile.iconDrawablePaddingPx,
                label = profile.workspaceProfile.iconTextSizePx > 0,
                ink = palette.ink.toArgb(),
                accent = palette.accent.toArgb(),
                typeface = skin.body.typeface,
                plate = IconStyle.Plate(
                    plate.top.toArgb(), if (plate.line.alpha > 0f) plate.line.toArgb() else 0, plate.corner, px(plate.lineWidth).coerceAtLeast(1),
                    plate.bottom.toArgb(), if (plate.under.alpha > 0f) plate.under.toArgb() else 0, plate.stone,
                ),
                shadow = skin.overPicture && palette.dark,
            )
        }
        val spec = skin.dock
        val pill = spec.style == DockStyle.PILLS
        val beside = spec.names && (pill || spec.style == DockStyle.WORDS)
        return IconStyle(
            dock = true,
            horizontal = beside,
            iconSize = px(spec.iconSize),
            textSize = spec.textSize * metrics.scaledDensity,
            gap = px(if (beside) DockLayout.NAME_GAP else 3f),
            label = spec.names,
            ink = palette.ink.toArgb(),
            accent = palette.accent.toArgb(),
            typeface = skin.body.typeface,
            plate = if (spec.style == DockStyle.BAR) styleFor(context, skin, inDock = false).plate else null,
            shadow = false,
            side = px(if (pill) DockLayout.SIDE else 0f),
            background = if (!pill) {
                null
            } else {
                IconStyle.Background(skin)
            },
        )
    }

    private tailrec fun profileOf(context: Context): DeviceProfile =
        if (context is ActivityContext) context.deviceProfile else profileOf((context as ContextWrapper).baseContext)

}

/** This skin's glass, for the background of [view]. */
fun Skin.glass(view: View, corner: Dp, kind: GlassKind = GlassKind.CARD, beyond: Rect = Rect()): Drawable =
    GlassDrawable(view, { runCatching { view.context.launcher }.getOrNull()?.cosmicHome?.env?.backdrop }, palette.sheet, corner, kind, beyond, look.glass)

/** How the active theme draws one kind of home screen icon. Sizes are in pixels. */
class IconStyle(
    @JvmField val dock: Boolean,
    /** Icon beside the name rather than above it. */
    @JvmField val horizontal: Boolean,
    @JvmField val iconSize: Int,
    @JvmField val textSize: Float,
    @JvmField val gap: Int,
    @JvmField val label: Boolean,
    @JvmField val ink: Int,
    @JvmField val accent: Int,
    @JvmField val typeface: Typeface,
    @JvmField val plate: Plate?,
    @JvmField val shadow: Boolean,
    private val side: Int = 0,
    private val background: Background? = null,
) {
    /** Drawn behind a single-colour icon. [corner] is a fraction of the icon's size. */
    data class Plate(
        val fill: Int,
        val outline: Int,
        val corner: Float,
        val outlineWidth: Int,
        val foot: Int = fill,
        val under: Int = 0,
        val stone: Boolean = false,
    )

    /** A pill of this skin's glass. */
    class Background(val skin: Skin)

    /** For something drawn [scale] times its size. */
    @JvmOverloads
    fun newBackground(view: View, scale: Float = 1f): Drawable? = background?.skin?.glass(view, (99 / scale).dp, GlassKind.CHIP)

    /** Places the icon and name inside a dock slot of the given size. */
    fun pad(view: BubbleTextView, height: Int) {
        if (horizontal) {
            view.setPaddingRelative(side, 0, side, 0)
            return
        }
        val font = view.paint.fontMetrics
        val text = if (label) gap + ceil(font.bottom - font.top).toInt() else 0
        view.setPadding(0, ((height - iconSize - text) / 2).coerceAtLeast(0), 0, 0)
    }
}
