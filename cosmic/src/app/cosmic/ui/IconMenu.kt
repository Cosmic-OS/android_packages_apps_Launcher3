package app.cosmic.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import app.cosmic.base.launcher
import app.cosmic.core.CosmicSurface
import app.cosmic.core.Jost
import app.cosmic.core.LocalSkin
import app.cosmic.core.WallpaperKind
import app.cosmic.glass.GlassDrawable
import app.cosmic.glass.GlassKind
import app.cosmic.glass.glass
import com.android.launcher3.R
import com.android.launcher3.popup.ui.PopupMenuItemDimens

/**
 * How the menu of an app, a widget or a folder looks, on the pages as in the drawer. What is in it and what it does is the
 * launcher's own.
 */
object IconMenu {
    /** Null where there is no theme, as in the taskbar. The launcher's own colours are kept there. */
    private val LocalLook = compositionLocalOf<SheetColors?> { null }

    @JvmStatic
    fun isThemed(context: Context): Boolean = runCatching { context.launcher.cosmicHome }.getOrNull() != null

    /** Shows [menu] in [view], with the theme of the home screen it is opened on. */
    fun fill(view: ComposeView, menu: @Composable () -> Unit) {
        val env = runCatching { view.context.launcher.cosmicHome.env }.getOrNull() ?: return view.setContent(menu)
        view.setContent {
            CosmicSurface(env) {
                CompositionLocalProvider(LocalLook provides SheetColors.onGlass(LocalSkin.current.palette), content = menu)
            }
        }
    }

    private fun env(context: Context) = runCatching { context.launcher.cosmicHome.env }.getOrNull()

    /** The same pane for a menu made of views, with corners of [corner] pixels. */
    fun pane(view: View, corner: Float): Drawable? {
        val env = env(view.context) ?: return null
        val skin = env.store.skin.value
        val backdrop = env.backdrop.takeIf { skin.wallpaper != WallpaperKind.PHONE }
        return GlassDrawable(view, { backdrop }, SheetColors.onGlass(skin.palette).sheet, (corner / view.resources.displayMetrics.density).dp, GlassKind.SHEET, thickness = skin.look.glass)
    }

    /** What is written on it. */
    fun ink(context: Context): Int? = env(context)?.let { SheetColors.onGlass(it.store.skin.value.palette).ink.toArgb() }

    /** A pill of the same glass, or one full of [colour]. */
    fun pill(view: View, colour: Color? = null): Drawable? {
        val env = env(view.context) ?: return null
        val skin = env.store.skin.value
        val backdrop = env.backdrop.takeIf { skin.wallpaper != WallpaperKind.PHONE }
        val kind = if (colour != null) GlassKind.CHOSEN else GlassKind.SHEET
        return GlassDrawable(view, { backdrop }, colour ?: SheetColors.onGlass(skin.palette).sheet, 99.dp, kind, thickness = skin.look.glass)
    }

    /** A button of the launcher's own that stands on the sky, as the ones of recents. It is left alone where there is no theme. */
    @JvmStatic
    fun styleButton(button: TextView) {
        val env = env(button.context) ?: return
        val skin = env.store.skin.value
        if (button.tag === skin) return
        button.tag = skin
        val colors = SheetColors.onGlass(skin.palette)
        val backdrop = env.backdrop.takeIf { skin.wallpaper != WallpaperKind.PHONE }
        button.background = GlassDrawable(button, { backdrop }, colors.sheet, 99.dp, GlassKind.CARD, thickness = skin.look.glass)
        val ink = colors.ink.toArgb()
        val shades = ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()), intArrayOf(ColorUtils.setAlphaComponent(ink, 0x61), ink))
        button.setTextColor(shades)
        button.compoundDrawableTintList = shades
        button.typeface = Typeface.create(ResourcesCompat.getFont(button.context, R.font.cosmic_jost), 550, false)
    }

    /** The launcher's message at the bottom of the screen. False where there is no theme. */
    @JvmStatic
    fun styleMessage(bar: View, label: TextView, action: TextView): Boolean {
        val env = env(bar.context) ?: return false
        val colors = SheetColors.onGlass(env.store.skin.value.palette)
        bar.background = pill(bar)
        bar.elevation = 0f
        val letters = ResourcesCompat.getFont(bar.context, R.font.cosmic_jost)
        label.typeface = letters
        label.setTextColor(colors.ink.toArgb())
        action.typeface = Typeface.create(letters, 600, false)
        action.setTextColor((if (contrast(colors.accent, colors.sheet) < 3f) colors.ink else colors.accent).toArgb())
        return true
    }

    private fun contrast(one: Color, other: Color): Float {
        val (dark, light) = listOf(one.luminance(), other.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    /** One pane of glass for each group of entries, or null where there is no theme. */
    @Composable
    fun pane(): Modifier? {
        val colors = LocalLook.current ?: return null
        return Modifier.glass(PANE, colors.sheet, GlassKind.SHEET, LocalSkin.current.look.glass)
    }

    /** What the theme has in place of the launcher's colour [id]. */
    @Composable
    fun color(@ColorRes id: Int): Color {
        val colors = LocalLook.current ?: return colorResource(id)
        return when (id) {
            // The panes are there already.
            R.color.materialColorSurfaceContainer -> Color.Transparent
            R.color.materialColorSurfaceVariant -> colors.raised
            R.color.materialColorOutlineVariant -> colors.ring
            R.color.materialColorSecondary, R.color.materialColorTertiary -> colors.accent
            R.color.materialColorOnTertiary -> colors.onAccent
            else -> colors.ink
        }
    }

    /** The drawings of the entries have the accent where it can be seen on the pane. Their names don't. */
    @Composable
    fun drawing(@ColorRes id: Int): Color {
        val colors = LocalLook.current ?: return colorResource(id)
        return if (contrast(colors.accent, colors.sheet) < 3f) colors.ink else colors.accent
    }

    /** The font of our other menus. */
    @Composable
    fun text(own: TextStyle): TextStyle =
        if (LocalLook.current == null) own else own.copy(fontFamily = Jost, fontSize = 14.5.sp, lineHeight = 18.sp)

    /** The hair between an entry and the one below it. */
    @Composable
    fun Hair() {
        val colors = LocalLook.current ?: return
        Box(Modifier.width(PopupMenuItemDimens.popupMenuItemWidth).height(0.dp).padding(horizontal = 16.dp).drawBehind { drawLine(colors.ring, center.copy(x = 0f), center.copy(x = size.width), 1f) })
    }

    private val PANE = 24.dp
}
