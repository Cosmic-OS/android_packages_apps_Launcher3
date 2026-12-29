package app.cosmic.core

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.android.launcher3.R

/** A theme's colours. Only the first few must be given; the rest follow from them. */
@Immutable
class Palette(
    val key: String,
    @StringRes val nameRes: Int,
    /** From the top of the screen to the bottom. */
    val background: List<Color>,
    val ink: Color,
    val accent: Color,
    val muted: Color = ink.copy(alpha = 0.74f),
    /** A second surface colour, for docks and strips. */
    val band: Color = lerp(middle(background), ink, 0.12f),
    val sheet: Color = sheetFor(middle(background), ink),
    val raised: Color = lerp(sheet, ink, 0.09f),
    val fill: Color = ink.copy(alpha = 0.09f),
    val line: Color = ink.copy(alpha = 0.16f),
    val onAccent: Color = if (accent.luminance() > 0.42f) Color(0xFF1C1B1A) else Color.White,
    /** The two lights of a living wallpaper: the outer one, and the one at its heart. */
    val glow: Color = accent,
    val ember: Color = Color.Transparent,
) {
    val base: Color get() = middle(background)

    /** [background] as one brush. A gradient needs two colours, and a flat background has only one. */
    val wash: Brush get() = if (background.size == 1) SolidColor(background[0]) else Brush.verticalGradient(background)

    val dark: Boolean get() = base.luminance() < 0.4f

    /** This palette with some colours replaced. A new background or text colour redoes the shades built on them. */
    fun with(background: Color?, ink: Color?, accent: Color?): Palette {
        if (background == null && ink == null && accent == null) return this
        val newBase = background ?: base
        return Palette(
            key = key,
            nameRes = nameRes,
            background = if (background == null) this.background else shades(newBase),
            ink = ink ?: this.ink,
            accent = accent ?: this.accent,
            muted = if (ink == null) muted else ink.copy(alpha = 0.74f),
            band = if (background == null) band else lerp(newBase, ink ?: this.ink, 0.12f),
            sheet = if (background == null) sheet else sheetFor(newBase, ink ?: this.ink),
            glow = accent ?: glow,
            ember = ember,
        )
    }

    /** The text colour to use on [colour]: this palette's own if it can be read there. */
    fun inkOn(colour: Color): Color? = when {
        (colour.luminance() < 0.4f) != (ink.luminance() < 0.4f) -> null
        colour.luminance() < 0.4f -> Color(0xFFF4F1EC)
        else -> Color(0xFF1C1B1A)
    }

    /** The same colours for standing on a picture: smoked glass, and no grey that could vanish in it. */
    fun overPicture() = Palette(
        key, nameRes, background, ink, accent,
        muted = ink.copy(alpha = 0.88f),
        band = band, sheet = sheet, raised = raised,
        fill = if (dark) Color(0x750A0D14) else fill,
        line = if (dark) Color(0x30FFFFFF) else line,
        onAccent = onAccent, glow = glow, ember = ember,
    )

    companion object {
        /** Follows the wallpaper, as Android's own apps do. */
        const val WALLPAPER = "wallpaper"

        private fun middle(background: List<Color>) = background[minOf(1, background.lastIndex)]

        private fun sheetFor(base: Color, ink: Color) =
            if (base.luminance() < 0.4f) lerp(base, Color.Black, 0.14f) else lerp(base, ink, 0.05f)

        private fun shades(base: Color): List<Color> {
            val far = if (base.luminance() < 0.4f) Color.White else Color.Black
            return listOf(lerp(base, Color.Black, 0.08f), base, lerp(base, far, 0.03f), lerp(base, far, 0.07f))
        }

        fun wallpaper(context: Context): Palette? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
            fun color(id: Int) = Color(context.getColor(id))
            val night = context.resources.configuration.isNightModeActive
            return Palette(
                key = WALLPAPER,
                nameRes = R.string.cosmic_palette_wallpaper,
                background = shades(color(if (night) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_50)),
                ink = color(if (night) android.R.color.system_neutral1_100 else android.R.color.system_neutral1_900),
                accent = color(if (night) android.R.color.system_accent1_200 else android.R.color.system_accent1_600),
            )
        }
    }
}

fun rgb(value: Long) = Color(0xFF000000 or value)
