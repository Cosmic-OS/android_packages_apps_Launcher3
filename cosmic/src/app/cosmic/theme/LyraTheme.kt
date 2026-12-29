package app.cosmic.theme

import app.cosmic.ui.greeting
import app.cosmic.core.IconPlate
import app.cosmic.sky.stars
import app.cosmic.sky.nebula
import app.cosmic.sky.SkyLayer
import app.cosmic.core.Stage
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.cosmic.core.Area
import app.cosmic.core.CosmicFonts
import app.cosmic.core.CosmicSheet
import app.cosmic.core.CosmicTheme
import app.cosmic.core.DockStyle
import app.cosmic.core.Globe
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.core.PageFrame
import app.cosmic.core.Palette
import app.cosmic.core.PartPlace
import app.cosmic.core.ThemePart
import app.cosmic.core.rgb
import app.cosmic.data.WeatherReport
import app.cosmic.data.WeatherState
import app.cosmic.ui.ForecastCard
import app.cosmic.ui.ForecastStyle
import app.cosmic.ui.Label
import app.cosmic.ui.WeatherGlyph
import app.cosmic.ui.degrees
import app.cosmic.ui.glowAt
import app.cosmic.ui.inside
import app.cosmic.ui.overlapTop
import app.cosmic.ui.pressable
import app.cosmic.ui.rememberNow
import app.cosmic.ui.rememberTimeFormat
import app.cosmic.ui.shrinkToFit
import app.cosmic.ui.skyName
import com.android.launcher3.R
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Inside the Ring Nebula: thin serif letters, the time held in the ring, and a dock of pills. */
object LyraTheme : CosmicTheme {
    override val id = "lyra"
    override val nameRes = R.string.cosmic_lyra_name
    override val descriptionRes = R.string.cosmic_lyra_note
    override val markRes = R.string.cosmic_mark_lyra
    override val markNoteRes = R.string.cosmic_mark_lyra_note
    override val globe = Globe(Globe.Kind.NEBULA, rgb(0x1B7F88), rgb(0x8A3F6B), rgb(0xF3937F))
    override val palettes = listOf(
        look("vega", R.string.cosmic_palette_vega, 0xF29C96, 0xD9705F, 0x1D7F86),
        look("sheliak", R.string.cosmic_palette_sheliak, 0x9FE0C4, 0x3F9C86, 0x28506E),
        look("sulafat", R.string.cosmic_palette_sulafat, 0xF3C27C, 0xB9743A, 0x5A3470),
    )
    override val displayFont = CosmicFonts.CORMORANT
    override val bodyFont = CosmicFonts.JOST
    override val dock = DockStyle.PILLS
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES, ThemePart.SEARCH)
    override val frame = PageFrame(16f, 62f, 374f, 642f)
    private val clock: Area = frame.area(0f, 392f, 390f, 590f)
    override val taken = listOf(clock)
    override val cardCorner = 28.dp
    override val cardLine = true

    private fun look(key: String, name: Int, accent: Long, shell: Long, heart: Long) = Palette(
        key, name, listOf(rgb(0x081319)), ink = rgb(0xEFE6D8), accent = rgb(accent), sheet = rgb(0x16252B),
        glow = rgb(shell), ember = rgb(heart),
    )

    override fun placeOf(part: ThemePart): PartPlace = when (part) {
        ThemePart.WEATHER -> frame.cells(0, 0, 0, 4, 2)
        ThemePart.SEARCH -> frame.cells(1, 0, 0, 4, 1)
        ThemePart.CALENDAR -> frame.cells(1, 0, 1, 2, 2)
        ThemePart.TODO -> frame.cells(1, 2, 1, 2, 2)
        ThemePart.MUSIC -> frame.cells(1, 0, 3, 2, 1)
        ThemePart.NOTES -> frame.cells(1, 2, 3, 2, 1)
    }

    override fun cardFill(palette: Palette) = palette.fill

    override fun plate(palette: Palette) =
        IconPlate(palette.ember.copy(alpha = 0.5f), palette.glow.copy(alpha = 0.35f), corner = 0.32f, line = palette.ink.copy(alpha = 0.25f))

    override val sky = listOf(
        SkyLayer(detail = 0.34f) { motion, skin ->
            nebula(
                skin.palette.base, skin.palette.ember, skin.palette.glow, rgb(0x4A2D63),
                Offset(size.width * (0.5f - motion.page * 0.1f), size.height * (0.5f + 0.085f * motion.zoom)),
                size.width * 0.4f * motion.zoom, motion.time,
            )
        },
        SkyLayer { motion, _ -> stars(0.75f, motion.zoom, motion.page) },
    )
    override val stage = Stage(
        R.string.cosmic_lyra_covers, listOf(R.string.cosmic_lyra_goes_ring, R.string.cosmic_lyra_goes_breath), R.string.cosmic_lyra_stays,
    )

    /** The ring's light, without the ring. */
    override fun plainWallpaper(palette: Palette): List<Brush> = listOf(
        palette.wash,
        glowAt(0.5f, 0.585f, 0.95f, palette.glow.copy(alpha = 0.16f)),
        glowAt(0.5f, 0.585f, 0.5f, palette.ember.copy(alpha = 0.42f)),
    )

    @Composable
    override fun FirstPage() = Box(Modifier.inside(clock)) { Clock() }

    @Composable
    override fun Clock() = LyraClock()

    @Composable
    override fun Forecast(report: WeatherReport) = ForecastCard(report, ForecastStyle(26.sp, CircleShape))

    @Composable
    override fun Heading(text: String, modifier: Modifier) = Label(
        text, 17.sp, LocalSkin.current.palette.muted, modifier, LocalSkin.current.display.family, FontWeight.Medium, tracking = 0.sp,
    )
}

/** Without this, Cormorant's figures hang below the line. */
private const val ON_THE_LINE = "lnum"

@Composable
private fun LyraClock() {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    val palette = skin.palette
    val display = skin.display.family
    val now by rememberNow()
    val weather by env.weather.state.collectAsState()
    val grow = skin.clockScale
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.shrinkToFit(), horizontalAlignment = Alignment.CenterHorizontally) {
            greeting(now)?.let { Label(it, 17.sp * grow, palette.muted, font = display, tracking = 0.03.em) }
            DateLine(now, grow)
            Row(Modifier.overlapTop(14.dp * grow)) {
                val (hour, minute) = now.format(rememberTimeFormat(padHour = false)).split(":")
                val size = 92.sp * grow
                Label(hour, size, palette.ink, font = display, tracking = 0.sp, features = ON_THE_LINE)
                Label(":", size, palette.ink.copy(alpha = 0.45f), font = display, tracking = 0.sp)
                Label(minute, size, palette.ink, font = display, tracking = 0.sp, features = ON_THE_LINE)
            }
            val report = (weather as? WeatherState.Ready)?.report
            Row(
                Modifier.pressable { env.sheet = CosmicSheet.WeatherPlace }.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (report != null) {
                    WeatherGlyph(report.code, report.isDay, palette.muted, Modifier.size(15.dp), weight = 1.6f)
                    val sky = stringResource(skyName(report.code))
                    Label(stringResource(R.string.cosmic_feels_line, sky, degrees(report.feels)), 12.5.sp, palette.muted)
                } else if (weather == WeatherState.NoPlace && ThemePart.WEATHER !in skin.parts) {
                    Label(stringResource(R.string.cosmic_place_set), 12.5.sp, palette.muted)
                }
            }
        }
    }
}

@Composable
private fun DateLine(now: LocalDateTime, grow: Float) {
    val skin = LocalSkin.current
    val palette = skin.palette
    val display = skin.display.family
    val locale = Locale.getDefault()
    val spoken = now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
        val side = 23.sp * grow
        Label(now.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), side, palette.ink, Modifier.alignByBaseline(), display, tracking = 0.09.em)
        Label(
            now.dayOfMonth.toString(), 52.sp * grow, palette.accent, Modifier.alignByBaseline().padding(horizontal = 11.dp),
            display, features = ON_THE_LINE,
        )
        Label(now.month.getDisplayName(TextStyle.FULL, locale), side, palette.ink, Modifier.alignByBaseline(), display, tracking = 0.09.em)
    }
}
