package app.cosmic.core

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import app.cosmic.data.WeatherReport
import app.cosmic.sky.Light
import app.cosmic.sky.SkyLayer
import app.cosmic.theme.CassiniTheme
import app.cosmic.theme.CygnusTheme
import app.cosmic.theme.EuropaTheme
import app.cosmic.theme.LaunchpadTheme
import app.cosmic.theme.LyraTheme
import app.cosmic.theme.OlympusTheme
import app.cosmic.theme.UmbraTheme
import app.cosmic.theme.VoyagerTheme

/**
 * How a home screen looks. A theme puts a few fixed parts on its first two pages and gives the dock its
 * shape. Every other cell, every other page and what is in the dock belong to the person using it.
 *
 * To add one: implement this and list it in [CosmicThemes.all].
 */
interface CosmicTheme {
    /** Saved with the person's choices, and part of the name of a database table, so it must never change. */
    val id: String

    @get:StringRes
    val nameRes: Int

    @get:StringRes
    val descriptionRes: Int

    /** Its own touch on the first page, and what that does. */
    @get:StringRes
    val markRes: Int

    @get:StringRes
    val markNoteRes: Int

    /** Leaves the pages, the dock and the wallpaper as stock has them. Only [LaunchpadTheme] does. */
    val plain: Boolean get() = false

    /** Whether it is a bright world with dark text. Menus follow. */
    val light: Boolean get() = false

    /** What it looks like from afar, on the ring of themes. */
    val globe: Globe

    /** The first one is the default. */
    val palettes: List<Palette>

    /** Keys from [CosmicFonts]. The display font is for the clock and big numbers. */
    val displayFont: String
    val bodyFont: String

    /** How heavy its name is set on the ring. */
    val nameWeight: FontWeight get() = FontWeight.Normal

    val dock: DockStyle

    /** Whether the dock says what its apps are called, unless the person has decided. */
    val dockNames: Boolean get() = true

    /** The parts it arrives with. */
    val parts: Set<ThemePart>

    /** Where a part stands, whether it is showing or not. */
    fun placeOf(part: ThemePart): PartPlace

    /** The page as this theme is drawn, see [PageFrame]. */
    val frame: PageFrame

    /** What [FirstPage] covers of the first page. */
    val taken: List<Area>

    /** Whether its first page has something to turn or pull, which has to be kept moving. */
    val turns: Boolean get() = false

    /** Whether it draws every app in its own way. Otherwise they keep their own icons. */
    val drawsIcons: Boolean get() = true

    val cardCorner: Dp

    /** Whether a card is no more than a line above its content. */
    val cardOpen: Boolean get() = false

    /** Whether cards and icon plates have a hairline around them. */
    val cardLine: Boolean

    fun cardFill(palette: Palette): Color

    /** What is behind icons on the pages, and the colour of what is drawn on it. */
    fun plate(palette: Palette): IconPlate = IconPlate(palette.fill, corner = 0.27f, line = if (cardLine) palette.line else Color.Transparent)
    fun iconInk(palette: Palette): Color = palette.ink

    /** Its colours for standing on a picture. */
    fun onPicture(palette: Palette): Palette = palette.overPicture()

    /** Its living wallpaper, painted in order. */
    val sky: List<SkyLayer>

    /** What is lost when something else covers [sky]. Null if nothing is. */
    val stage: Stage? get() = null

    /** The palette as a wallpaper, painted in order. */
    fun plainWallpaper(palette: Palette): List<Brush>

    /** The clock and whatever else is always on the first page, inside [taken]. */
    @Composable
    fun FirstPage()

    /** The date and time as a widget, filling whatever space it has been given. */
    @Composable
    fun Clock()

    /** The inside of the weather card. */
    @Composable
    fun Forecast(report: WeatherReport)

    @Composable
    fun Heading(text: String, modifier: Modifier)
}

object CosmicThemes {
    const val LAUNCHPAD = "launchpad"

    val all: List<CosmicTheme> by lazy { listOf(LaunchpadTheme, LyraTheme, UmbraTheme, CassiniTheme, EuropaTheme, VoyagerTheme, CygnusTheme, OlympusTheme) }

    /** Launchpad, which is always there, stands in for a theme this version doesn't have. */
    fun byId(id: String): CosmicTheme = all.firstOrNull { it.id == id } ?: LaunchpadTheme
}

/** Behind an icon on a page. [corner] is a share of its size, 0.5 being a circle, and [under] a thick line along its foot. */
class IconPlate(
    val top: Color,
    val bottom: Color = top,
    val corner: Float = 0.5f,
    val line: Color = Color.Transparent,
    val lineWidth: Float = 1f,
    val under: Color = Color.Transparent,
    /** Uneven, like something worn by the wind. */
    val stone: Boolean = false,
)

/** Says what goes and what stays when a picture covers a living wallpaper. */
class Stage(
    @StringRes val title: Int,
    val goes: List<Int>,
    @StringRes val stays: Int,
    /** The name of the switch that leaves the centrepiece in front, if the theme has one. */
    @StringRes val keep: Int? = null,
)

/** A world seen from afar. The colours are its main one, a second for its bands or land, and its brightest. */
class Globe(
    val kind: Kind,
    val main: Color,
    val second: Color,
    val bright: Color,
    val glow: Color = Color.Transparent,
    val ring: Ring? = null,
    /** How it leans to one side, in radians, and how far you look down on it: 0 is level, 1 from above. */
    val tilt: Float = 0f,
    val open: Float = 0.3f,
    /** Null is from the upper left. */
    val light: Light? = null,
) {
    enum class Kind { BANDS, ICE, ECLIPSE, NEBULA, EARTH, ROCK, HOLE }

    /** From [inner] to [outer] times the globe's radius. */
    class Ring(val inner: Float, val outer: Float, val color: Color)
}
