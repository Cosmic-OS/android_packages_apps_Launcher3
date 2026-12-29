package app.cosmic.theme

import app.cosmic.ui.greeting
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.cosmic.core.Area
import app.cosmic.core.CosmicFonts
import app.cosmic.core.CosmicTheme
import app.cosmic.core.DockStyle
import app.cosmic.core.Globe
import app.cosmic.core.IconPlate
import app.cosmic.core.LocalSkin
import app.cosmic.core.PageFrame
import app.cosmic.core.Palette
import app.cosmic.core.PartPlace
import app.cosmic.core.Stage
import app.cosmic.core.ThemePart
import app.cosmic.core.rgb
import app.cosmic.data.WeatherReport
import app.cosmic.sky.Orbit
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.globe
import app.cosmic.sky.stars
import app.cosmic.sky.wash
import app.cosmic.ui.ForecastCard
import app.cosmic.ui.ForecastStyle
import app.cosmic.ui.Label
import app.cosmic.ui.OnScreen
import app.cosmic.ui.at
import app.cosmic.ui.glowAt
import app.cosmic.ui.rememberNow
import app.cosmic.ui.rememberTimeFormat
import app.cosmic.ui.shrinkToFit
import com.android.launcher3.R

/** A black hole with the dock's apps caught in its spiral. On other pages it sinks to the bottom, and they circle it there. */
object CygnusTheme : CosmicTheme {
    override val id = "cygnus"
    override val nameRes = R.string.cosmic_cygnus_name
    override val descriptionRes = R.string.cosmic_cygnus_note
    override val markRes = R.string.cosmic_mark_cygnus
    override val markNoteRes = R.string.cosmic_mark_cygnus_note
    override val globe = Globe(Globe.Kind.HOLE, rgb(0xFFF0D8), rgb(0xFF8A3C), Color.White, tilt = -0.16f, open = 0.2f)
    override val palettes = listOf(
        look("accretion", R.string.cosmic_palette_accretion, 0xFFA45C),
        look("blueshift", R.string.cosmic_palette_blueshift, 0x8FC0FF),
        look("pulsar", R.string.cosmic_palette_pulsar, 0xA5F0CF),
    )
    override val displayFont = CosmicFonts.MICHROMA
    override val bodyFont = CosmicFonts.JOST
    override val dock = DockStyle.SPIRAL
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(16f, 62f, 374f, 642f)
    override val taken: List<Area> = listOf(frame.area(0f, 62f, 390f, 642f))
    override val turns = true
    override val cardCorner = 24.dp
    override val cardLine = true

    private fun look(key: String, name: Int, accent: Long) = Palette(
        key, name, listOf(rgb(0x020203), rgb(0x080507)), ink = rgb(0xF7EFE6), accent = rgb(accent), sheet = rgb(0x191412),
        fill = Color(0x9917100C),
    )

    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override fun cardFill(palette: Palette) = Color(0x9917100C)

    override fun plate(palette: Palette) = IconPlate(rgb(0x0A0605), rgb(0x3A2214), line = palette.accent.copy(alpha = 0.55f))

    private val hole = Orbit(0.5f, 0.355f, 0.15f, then = Orbit(0.5f, 0.869f, 0.062f))

    override val sky = listOf(
        SkyLayer { motion, skin ->
            wash(skin.palette.background.first(), skin.palette.background.last())
            stars(0.6f, motion.zoom, motion.page)
        },
        SkyLayer(detail = 0.75f, centrepiece = true) { motion, skin ->
            motion.frame
            val accent = skin.palette.accent
            val lit = Globe(Globe.Kind.HOLE, lerp(Color.White, accent, 0.22f), accent, Color.White, tilt = globe.tilt, open = globe.open)
            globe(
                lit, hole.centre(this, motion), hole.size(this, motion) * (1 + motion.pull * 0.3f),
                spin = motion.time * 0.14f + motion.push + motion.dock.x * 0.5f,
            )
        },
    )
    override val stage = Stage(
        R.string.cosmic_cygnus_covers, listOf(R.string.cosmic_cygnus_goes_hole), R.string.cosmic_cygnus_stays, R.string.cosmic_cygnus_keep,
    )

    override fun plainWallpaper(palette: Palette): List<Brush> = listOf(palette.wash, glowAt(0.5f, 0.355f, 0.7f, palette.accent.copy(alpha = 0.16f)))

    @Composable
    override fun FirstPage() = OnScreen { HolePage() }

    @Composable
    override fun Clock() = Box(Modifier.fillMaxSize(), Alignment.Center) { Column(Modifier.shrinkToFit(), horizontalAlignment = Alignment.CenterHorizontally) { Time() } }

    @Composable
    override fun Forecast(report: WeatherReport) = ForecastCard(report, ForecastStyle(18.sp, CircleShape))

    @Composable
    override fun Heading(text: String, modifier: Modifier) = Label(text, 13.sp, LocalSkin.current.palette.muted, modifier)
}

@Composable
private fun BoxScope.HolePage() {
    // The apps on the spiral are the dock's.
    val now by rememberNow()
    val hello = greeting(now)
    Column(Modifier.at(0f, if (hello == null) 548f else 526f, 390f), horizontalAlignment = Alignment.CenterHorizontally) {
        hello?.let { Label(it, 15.sp, LocalSkin.current.palette.accent, Modifier.padding(bottom = 4.dp)) }
        Time()
        WeatherLine(14.sp)
    }
}

@Composable
private fun Time() {
    val skin = LocalSkin.current
    val now by rememberNow()
    Label(
        now.format(rememberTimeFormat(padHour = false)), 62.sp * skin.clockScale, skin.palette.ink, Modifier.widthIn(max = 360.dp).shrinkToFit(), skin.display.family,
        tracking = (-0.05).em, lineHeight = 1.1.em, snug = true,
    )
    Label(longDate(now.toLocalDate()), 16.sp, skin.palette.ink, Modifier.padding(top = 12.dp, bottom = 2.dp))
}
