package app.cosmic.core

import app.cosmic.theme.usual
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

@Serializable
enum class Step { SMALL, MEDIUM, LARGE }

@Serializable
enum class WallpaperKind {
    /** The moving one the phone draws for the theme. */
    LIVING,

    /** A picture of the person's own. */
    PICTURE,

    /** Whatever the phone itself is set to, shown by drawing nothing over it. */
    PHONE,

    /** One of the photos that come with Cosmic. */
    PHOTO,

    /** One colour, or the palette's own. */
    PLAIN,
}

/** Whatever is behind the pages. */
@Serializable
data class Wallpaper(
    val kind: WallpaperKind = WallpaperKind.LIVING,
    /** Name of a [ThemePhoto]. Null is the theme's first. */
    val photo: String? = null,
    /** The person's own picture in [CosmicFiles], kept while something else is showing. */
    val picture: String? = null,
    /** The plain colour. Null is the palette's own background. */
    val colour: Int? = null,
    /** How strongly a picture is covered so that text can be read, from 0 to 1. Null leaves it to [Skin.tint]. */
    val darken: Float? = null,
    /** From 0 to 1. */
    val blur: Float = 0f,
    /** Whether the lock screen follows, as a still. */
    val lockToo: Boolean = true,
    /** Whether the theme's centrepiece stays in front of a picture. */
    val keepCentrepiece: Boolean = false,
)

/** Something a theme puts in one fixed place, to show or hide. */
@Serializable
enum class ThemePart { WEATHER, SEARCH, TODO, CALENDAR, MUSIC, NOTES }

/** How icons are drawn, as saved: one of these, the id of a theme whose style to use, or [PACK] and a package. */
object IconChoice {
    /** The style of whichever theme is showing. */
    const val THEME = "theme"

    /** The phone's own icons. */
    const val SYSTEM = "system"
    const val PACK = "pack:"
}

/** What someone changed about one app's icon or name. Null leaves it to the theme. */
@Serializable
data class AppLook(
    val name: String? = null,
    /** See [IconChoice]. */
    val style: String? = null,
    /** One of Cosmic's own drawings instead of the app's. */
    val drawing: String? = null,
    /** The person's own picture in [CosmicFiles]. */
    val picture: String? = null,
) {
    val isBlank: Boolean get() = this == AppLook()
}

/** The choices a person has made for one theme. Null and zero mean "as the theme has it". */
@Serializable
data class Look(
    val palette: String? = null,
    val background: Int? = null,
    val ink: Int? = null,
    val accent: Int? = null,
    /** Whether the accent follows the phone's wallpaper. The rest of the palette stays. */
    val wallpaperAccent: Boolean = false,
    val displayFont: String? = null,
    val bodyFont: String? = null,
    val clockSize: Step = Step.MEDIUM,
    val wallpaper: Wallpaper = Wallpaper(),
    /** Null shows the parts the theme arrives with. */
    val parts: Set<ThemePart>? = null,
    /** Multiplies how solid cards are. */
    val cardStrength: Float = 1f,
    /** For pages, folders and the dock, see [IconChoice]. */
    val homeIcons: String = IconChoice.THEME,
    /** Apps changed one by one in this theme, by [app.cosmic.home.HomeIcons.keyOf]. The drawer never shows these. */
    val apps: Map<String, AppLook> = emptyMap(),
    /** The page Home goes to. */
    val mainPage: Int = 0,
    val dockSize: Step = Step.MEDIUM,
    /** Null leaves it to the theme. */
    val dockNames: Boolean? = null,
    /** Null leaves it to the theme. */
    val dockSearch: Boolean? = null,
    val dockLeft: Boolean = false,
    /** Whether the theme's own touch is on the first page, rather than a plain clock. */
    val mark: Boolean = true,
    /** Whether the dock is the plain bar in place of the theme's own. */
    val plainDock: Boolean = false,
) {
    val themedIcons: Boolean get() = homeIcons == IconChoice.THEME

    /** How thick the glass is, from clear to milky. */
    val glass: Float get() = (cardStrength * 0.5f).coerceIn(0f, 1f)
}

/** [slots] is how many apps it holds. All of ours hold the same, for one dock goes along to every theme. */
enum class DockStyle(val slots: Int = 5) {
    /** Labelled pills in two rows along the bottom, each as wide as its name. */
    PILLS,

    /** A strip of bare icons down one side. */
    RAIL,

    /** Round icons that roll along a planet's ring. */
    ARC,

    /** A sheet of ice broken into pieces, with search on the one below. */
    FLOES,

    /** Only the names, where a thumb rests. */
    WORDS,

    /** Round icons falling into a black hole. On other pages they circle it at the bottom. */
    SPIRAL,

    /** Stones lying in the sand. */
    STONES,

    /** A bar of glass with search below it. */
    BAR,
}

/**
 * The dock's shape, in dp. Two equal specs lay out the same, so a change that leaves the spec equal
 * (a colour, say) needs no relayout of the home screen. [app.cosmic.home.DockLayout] places the apps.
 */
data class DockSpec(
    @JvmField val style: DockStyle,
    @JvmField val left: Boolean,
    /** One app's height, and how far apart they are. */
    @JvmField val itemHeight: Float,
    @JvmField val gap: Float,
    /** Height of everything in a dock along the bottom; 0 for a rail. */
    @JvmField val height: Float,
    @JvmField val iconSize: Float,
    @JvmField val textSize: Float,
    /** Whether app names show. */
    @JvmField val names: Boolean,
    /** Width of a rail; 0 for a dock along the bottom. */
    @JvmField val railWidth: Float,
    /** Height kept above the dock for its search bar; 0 for none. */
    @JvmField val searchHeight: Float,
    /** Whether the search bar that is part of the dock's own shape is there. */
    @JvmField val ownSearch: Boolean = false,
    /** Whether icons other than the theme's own are shown, which are pictures and need more room. */
    val pictures: Boolean = false,
) {
    @JvmField val rail: Boolean = style == DockStyle.RAIL

    /** How many apps it holds. */
    @JvmField val slots: Int = style.slots

    /** Whether it reaches up over the first page, where its apps are caught by something in the sky. */
    @JvmField val tall: Boolean = style == DockStyle.SPIRAL

    /** Whether the apps can be turned like a wheel. */
    val rolls: Boolean get() = style == DockStyle.ARC || style == DockStyle.SPIRAL

    /** Whether it can do without the names, and whether a search bar can be added. */
    val nameable: Boolean get() = style == DockStyle.PILLS || rail
    val searchable: Boolean get() = !rail && !rolls && style != DockStyle.WORDS

    companion object {
        /** Slots every layout database keeps, so no dock shape or theme switch can lose an app. */
        const val MAX_SLOTS = 16

        fun of(theme: CosmicTheme, look: Look): DockSpec {
            val size = look.dockSize
            val style = if (look.plainDock) DockStyle.BAR else theme.dock
            val names = look.dockNames ?: theme.dockNames
            val search = look.dockSearch ?: (style == DockStyle.FLOES || style == DockStyle.BAR)
            val pictures = !look.themedIcons
            fun shape(height: Float, item: Float, icon: Float, picture: Float, text: Float = 14f, gap: Float = 0f, names: Boolean = false) = DockSpec(
                style, left = false, itemHeight = item, gap = gap, height = height,
                iconSize = (if (pictures) picture else icon) * size.pick(0.86f, 1f, 1.14f), textSize = text, names = names, railWidth = 0f,
                searchHeight = if (search && style != DockStyle.FLOES && style != DockStyle.BAR) 60f else 0f, ownSearch = search, pictures = pictures,
            )
            return when (style) {
                DockStyle.PILLS -> {
                    val pill = size.pick(40f, 44f, 48f)
                    val gap = size.pick(8f, 9f, 10f)
                    shape(pill * 2 + gap, pill, 20f, 20f, size.pick(12.5f, 14f, 15.5f), gap, names)
                        .copy(iconSize = size.pick(17f, 20f, 24f))
                }

                DockStyle.RAIL -> DockSpec(
                    DockStyle.RAIL,
                    left = look.dockLeft,
                    itemHeight = size.pick(42f, 48f, 56f) + if (names) 8f else 0f,
                    gap = if (names) 6f else 10f,
                    height = 0f,
                    iconSize = size.pick(21f, 25f, 31f),
                    textSize = 10f,
                    names = names,
                    railWidth = size.pick(52f, 60f, 72f),
                    searchHeight = 0f,
                )

                DockStyle.ARC -> shape(108f, 52f, 23f, 38f)
                DockStyle.FLOES -> shape(if (search) 115f else 74f, 70f, 24f, 42f)
                DockStyle.WORDS -> shape(122f, 42f, 28f, 28f, size.pick(13f, 14.5f, 16f), gap = 9f, names = true)
                DockStyle.SPIRAL -> shape(148f, 54f, 25f, 38f)
                DockStyle.STONES -> shape(64f, 56f, 23f, 38f)
                DockStyle.BAR -> shape(if (search) 140f else 80f, 80f, 56f, 56f)
            }
        }

        private fun Step.pick(small: Float, medium: Float, large: Float) = when (this) {
            Step.SMALL -> small
            Step.MEDIUM -> medium
            Step.LARGE -> large
        }
    }
}

/** A theme with one person's choices applied: everything needed to draw the home screen. */
@Immutable
class Skin(
    val theme: CosmicTheme,
    val look: Look,
    val palette: Palette,
    val display: CosmicFont,
    val body: CosmicFont,
    /** The theme's photo to stand on, when that is what is chosen and this build has it. */
    val photo: ThemePhoto?,
) {
    val dock = DockSpec.of(theme, look)

    /** The parts that are showing. */
    val parts: Set<ThemePart> = if (theme.plain) emptySet() else look.parts ?: theme.parts

    /** What the theme has for itself on the first page. Without its own touch that is only a clock. */
    val taken: List<Area> = if (look.mark) theme.taken else listOf(plainClock)
    val plainClock: Area get() = if (dock.tall) theme.frame.area(0f, 520f, 390f, 642f) else theme.frame.area(0f, 62f, 390f, 330f)

    /** Where [part] stands. Only a theme's own touch may move it to the first page. */
    fun placeOf(part: ThemePart): PartPlace = if (look.mark) theme.placeOf(part) else theme.frame.usual(part)

    /** What is really behind the pages: the gradient stands in for a picture that is missing. */
    val wallpaper: WallpaperKind = when (look.wallpaper.kind) {
        WallpaperKind.PHOTO -> if (photo == null) WallpaperKind.PLAIN else WallpaperKind.PHOTO
        WallpaperKind.PICTURE -> if (look.wallpaper.picture == null) WallpaperKind.PLAIN else WallpaperKind.PICTURE
        else -> look.wallpaper.kind
    }

    /** How big the clock is, next to the size its theme draws it. */
    val clockScale: Float get() = when (look.clockSize) {
        Step.SMALL -> 0.82f
        Step.MEDIUM -> 1f
        Step.LARGE -> 1.18f
    }

    /** Whether light text needs a shadow, because a picture is behind it. */
    val overPicture: Boolean get() = wallpaper != WallpaperKind.PLAIN && wallpaper != WallpaperKind.LIVING

    /** Whether the theme's centrepiece stands in front of another wallpaper. */
    val keepsCentrepiece: Boolean get() = wallpaper != WallpaperKind.LIVING && look.wallpaper.keepCentrepiece && theme.stage?.keep != null

    /** What covers a picture, and how strongly unless the person has decided. Dark text needs a light cover. */
    val cover: Color get() = if (palette.dark) Color.Black else palette.base
    val tint: Float get() = look.wallpaper.darken ?: when (wallpaper) {
        WallpaperKind.PICTURE -> 0.3f
        WallpaperKind.PHONE -> if (theme.plain) 0f else 0.22f
        else -> 0f
    }

    companion object {
        fun of(context: Context, theme: CosmicTheme, look: Look): Skin {
            val kind = look.wallpaper.kind
            val own = paletteOf(context, theme, look.palette)
            val colour = look.wallpaper.colour?.takeIf { kind == WallpaperKind.PLAIN }?.let(::Color)
            val palette = own.with(
                colour ?: look.background?.let(::Color),
                look.ink?.let(::Color) ?: colour?.let(own::inkOn),
                look.accent?.let(::Color) ?: if (look.wallpaperAccent) Palette.wallpaper(context)?.accent else null,
            )
            fun font(chosen: String?, own: String) = chosen?.let { CosmicFonts.byKey(context, it) }
                ?: CosmicFonts.byKey(context, own)
                ?: CosmicFonts.all(context).first()
            val photo = when (kind) {
                WallpaperKind.PHOTO -> photoOf(context, theme, look.wallpaper.photo)
                else -> null
            }
            val onPicture = !theme.plain && (photo != null || kind == WallpaperKind.PHONE || kind == WallpaperKind.PICTURE)
            return Skin(
                theme,
                look,
                if (onPicture) theme.onPicture(palette) else palette,
                font(look.displayFont, theme.displayFont),
                font(look.bodyFont, theme.bodyFont),
                photo,
            )
        }

        private fun photoOf(context: Context, theme: CosmicTheme, name: String?): ThemePhoto? {
            val photos = ThemePhotos.all(context, theme)
            return photos.firstOrNull { it.name == name } ?: photos.firstOrNull()
        }

        fun paletteOf(context: Context, theme: CosmicTheme, key: String?): Palette = when (key) {
            null -> null
            Palette.WALLPAPER -> Palette.wallpaper(context)
            else -> theme.palettes.firstOrNull { it.key == key }
        } ?: theme.palettes.first()
    }
}

val LocalSkin = compositionLocalOf<Skin> { error("Only available inside CosmicSurface") }
