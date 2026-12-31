package app.cosmic.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicFonts
import app.cosmic.core.CosmicTheme
import app.cosmic.core.CosmicThemes
import app.cosmic.core.DockStyle
import app.cosmic.core.Globe
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.core.PageFrame
import app.cosmic.core.Palette
import app.cosmic.core.PartPlace
import app.cosmic.core.Stage
import app.cosmic.core.ThemePart
import app.cosmic.core.WallpaperKind
import app.cosmic.core.rgb
import app.cosmic.sky.Dyes
import app.cosmic.sky.Light
import app.cosmic.sky.Scenery
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.place
import app.cosmic.sky.sprite
import app.cosmic.sky.unit
import app.cosmic.sky.wash
import app.cosmic.ui.Label
import app.cosmic.ui.Numerals
import app.cosmic.ui.OnScreen
import app.cosmic.ui.SceneClock
import app.cosmic.ui.at
import app.cosmic.ui.greeting
import app.cosmic.ui.rememberNow
import app.cosmic.world.Tint
import app.cosmic.world.Worlds
import com.android.launcher3.R
import kotlin.math.sin

/** Where everyone starts: your apps with their own icons, a bar of glass for the dock, and the comet Halley overhead. */
object LaunchpadTheme : CosmicTheme by LyraTheme {
    override val id = CosmicThemes.LAUNCHPAD
    override val nameRes = R.string.cosmic_launchpad_name
    override val descriptionRes = R.string.cosmic_launchpad_note
    override val markRes = R.string.cosmic_mark_launchpad
    override val markNoteRes = R.string.cosmic_mark_launchpad_note
    override val globe = Globe(
        Globe.Kind.BANDS, rgb(0x33207A), rgb(0x160B3D), rgb(0x6A3FC0), glow = rgb(0xD58BFF), tilt = 0.3f, open = 0.25f, light = Light(-0.35f, -0.8f, 0.45f),
    )
    override val palettes = Worlds.byId("launchpad").tints.map(::look)

    private fun look(tint: Tint) =
        Palette(tint.key, tint.name, listOf(rgb(0x05030D), rgb(0x0C0424)), ink = Color.White, accent = tint.accent, sheet = rgb(0x1A1533))

    override val displayFont = CosmicFonts.JOST
    override val drawsIcons = false
    override val dock = DockStyle.BAR
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(16f, 62f, 374f, 642f)
    override val taken = listOf(frame.area(0f, 62f, 390f, 470f))
    override val cardCorner = 24.dp
    override val stage: Stage? = null
    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override val sky = listOf(
        SkyLayer { motion, skin ->
            wash(skin.palette.background.first(), skin.palette.background.last())
            // The planet of the lock screen. Its picture is blue, and turned to violet there as well.
            place(Scenery.of("astronaut/planet"), motion, dusk = 0.2f, filter = Dyes.turn(palettes.first().accent, skin.palette.accent, always = 40f))
        },
    )

    @Composable
    override fun FirstPage() = OnScreen { Orbiting() }
}

/** The clock of the lock screen with whoever floated before it, who is further out now, and the weather and what comes next. */
@Composable
private fun BoxScope.Orbiting() {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    val palette = skin.palette
    val now by rememberNow()
    val events by env.calendar.events.collectAsState()
    SceneClock(up = 0.068f, size = 0.72f)
    if (skin.wallpaper == WallpaperKind.LIVING) Canvas(Modifier.fillMaxSize()) {
        val time = env.sky.time
        // Weightless: it never quite comes back to where it was.
        val at = Offset((286 + sin(time * 0.31f) * 4) * unit, size.height * 0.455f + sin(time * 0.43f + 1) * 6 * unit)
        sprite(Scenery.of("astronaut/float"), at, 150 * unit, turn = sin(time * 0.23f + 2) * 2.2f)
    }
    Column(Modifier.at(26f, 384f, 180f)) {
        greeting(now)?.let { Label(it, 14.5.sp, palette.ink, Modifier.padding(bottom = 3.dp)) }
        WeatherLine(14.5.sp)
        events?.next()?.let { next ->
            Label("${next.title.ifBlank { stringResource(R.string.cosmic_untitled) }}, ${hourOf(next)}", 14.5.sp, palette.muted, Modifier.padding(top = 3.dp))
        }
    }
}

/** The first page of a theme without its own touch: the time, the day and the weather, in its letters. */
@Composable
fun PlainFirstPage() = OnScreen {
    val skin = LocalSkin.current
    val now by rememberNow()
    val rail = skin.dock.railWidth
    val left = if (skin.dock.left) rail else 0f
    Column(Modifier.at(left + 16f, if (skin.dock.tall) 536f else 120f, 358f - rail), horizontalAlignment = Alignment.CenterHorizontally) {
        Numerals((if (skin.dock.tall) 170f else 230f) * minOf(skin.clockScale, 1.1f))
        Label(longDate(now.toLocalDate()), 18.sp, skin.palette.ink, Modifier.padding(top = 10.dp, bottom = 4.dp))
        WeatherLine(14.5.sp)
    }
}
