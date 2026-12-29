package app.cosmic.theme

import androidx.compose.foundation.layout.widthIn
import app.cosmic.ui.nameOrNull
import androidx.compose.foundation.layout.offset
import app.cosmic.ui.at
import app.cosmic.ui.OnScreen
import app.cosmic.core.IconPlate
import app.cosmic.sky.wash
import app.cosmic.sky.stars
import app.cosmic.sky.minuteLight
import app.cosmic.sky.globe
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.Orbit
import app.cosmic.core.Stage
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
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
import app.cosmic.ui.LocalTextShadow
import app.cosmic.ui.degrees
import app.cosmic.ui.glowAt
import app.cosmic.ui.inside
import app.cosmic.ui.pressable
import app.cosmic.ui.rememberNow
import app.cosmic.ui.rememberTimeFormat
import app.cosmic.ui.shrinkToFit
import app.cosmic.ui.skyName
import com.android.launcher3.R
import java.time.format.TextStyle as NameStyle
import java.util.Locale
import kotlin.math.min

/** A total eclipse: the day in heavy letters on their side, and a rail of icons down one edge. */
object UmbraTheme : CosmicTheme {
    override val id = "umbra"
    override val nameRes = R.string.cosmic_umbra_name
    override val descriptionRes = R.string.cosmic_umbra_note
    override val markRes = R.string.cosmic_mark_umbra
    override val markNoteRes = R.string.cosmic_mark_umbra_note
    override val globe = Globe(Globe.Kind.ECLIPSE, rgb(0x0C0B10), rgb(0x000000), rgb(0xFFF0DC), glow = rgb(0xE9A184))
    override val palettes = listOf(
        look("corona", R.string.cosmic_palette_corona, 0xFF7D5C),
        look("penumbra", R.string.cosmic_palette_penumbra, 0xA9B9FF),
        look("blood_moon", R.string.cosmic_palette_blood_moon, 0xFF4D4F),
    )
    override val displayFont = CosmicFonts.ANTON
    override val bodyFont = CosmicFonts.JOST
    override val dock = DockStyle.RAIL
    override val dockNames = false
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(8f, 62f, 322f, 642f)
    private val day: Area = frame.area(0f, 62f, 136f, 536f)

    /** The eclipse has the middle of the page to itself. */
    override val taken = listOf(day, frame.area(112f, 182f, 334f, 400f))
    override val cardCorner = 6.dp
    override val cardLine = false

    private fun look(key: String, name: Int, accent: Long) = Palette(
        key, name, listOf(rgb(0x050406), rgb(0x0B080B), rgb(0x120C10)), ink = rgb(0xF1E7DA), accent = rgb(accent),
        sheet = rgb(0x1A171B), band = rgb(0x1F191E), onAccent = rgb(0x1A1210),
    )

    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override fun cardFill(palette: Palette) = palette.sheet.copy(alpha = 0.55f)

    override fun plate(palette: Palette) = IconPlate(palette.band.copy(alpha = 0.85f), corner = 0.08f, under = palette.accent)

    private val place = Orbit(0.57f, 0.335f, 0.285f, Orbit(0.42f, 0.85f, 0.115f))
    override val sky = listOf(
        SkyLayer { motion, skin ->
            wash(skin.palette.background.first(), skin.palette.background.last())
            stars(0.45f, motion.zoom, motion.page)
        },
        SkyLayer(detail = 0.6f, centrepiece = true) { motion, skin ->
            val moon = Globe(globe.kind, globe.main, globe.second, globe.bright, lerp(globe.glow, skin.palette.accent, 0.55f))
            // While it charges, the corona grows with the battery.
            globe(
                moon, place.centre(this, motion), place.size(this, motion), spin = motion.time * 0.5f, light = minuteLight(),
                flare = 1 + motion.charge * 0.8f,
            )
        },
    )
    override val stage = Stage(R.string.cosmic_umbra_covers, listOf(R.string.cosmic_umbra_goes), R.string.cosmic_umbra_stays, R.string.cosmic_umbra_keep)

    override fun plainWallpaper(palette: Palette): List<Brush> = listOf(
        palette.wash,
        glowAt(0.57f, 0.335f, 0.9f, palette.glow.copy(alpha = 0.22f)),
    )

    @Composable
    override fun FirstPage() {
        Box(Modifier.inside(day).offset(14.dp)) { Weekday() }
        OnScreen {
            val left = LocalSkin.current.dock.run { if (left) railWidth else 0f }
            Box(Modifier.at(left + 24f, 640f, 290f, 142f), Alignment.BottomStart) { Time() }
        }
    }

    @Composable
    override fun Clock() = Box(Modifier.fillMaxSize().padding(start = 6.dp), contentAlignment = Alignment.CenterStart) { Time() }

    @Composable
    override fun Forecast(report: WeatherReport) =
        ForecastCard(report, ForecastStyle(30.sp, RoundedCornerShape(3.dp)))

    @Composable
    override fun Heading(text: String, modifier: Modifier) = Label(text, 13.sp, LocalSkin.current.palette.accent, modifier)
}

@Composable
private fun Time() {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    val palette = skin.palette
    val now by rememberNow()
    val weather by env.weather.state.collectAsState()
    Column(Modifier.shrinkToFit()) {
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Label(now.dayOfMonth.toString(), 16.sp, palette.ink)
            Box(Modifier.size(26.dp, 1.dp).background(palette.muted))
            Label(now.month.getDisplayName(NameStyle.FULL, Locale.getDefault()), 16.sp, palette.ink)
            nameOrNull()?.let { name ->
                Box(Modifier.size(26.dp, 1.dp).background(palette.muted))
                Label(name, 16.sp, palette.accent, Modifier.widthIn(max = 110.dp))
            }
        }
        Label(
            now.format(rememberTimeFormat(padHour = false)), 96.sp * skin.clockScale, palette.ink,
            font = skin.display.family, tracking = 0.sp, lineHeight = 1.06.em,
        )
        val report = (weather as? WeatherState.Ready)?.report
        val line = when {
            report != null -> stringResource(R.string.cosmic_feels_line, stringResource(skyName(report.code)), degrees(report.feels))
            weather == WeatherState.NoPlace -> stringResource(R.string.cosmic_place_set)
            else -> return@Column
        }
        Label(line, 14.sp, palette.muted, Modifier.pressable { env.sheet = CosmicSheet.WeatherPlace })
    }
}

/** The day's name turned to read down the page, its last three letters ("day", in English) in the accent. */
@Composable
private fun Weekday() {
    val skin = LocalSkin.current
    val palette = skin.palette
    val now by rememberNow()
    val name = now.dayOfWeek.getDisplayName(NameStyle.FULL, Locale.getDefault())
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = TextStyle(
        color = palette.ink,
        fontFamily = skin.display.family,
        fontSize = 116.sp * skin.clockScale,
        letterSpacing = (-0.005).em,
        shadow = LocalTextShadow.current,
    )
    val text = remember(measurer, name, style, palette.accent, density) {
        val split = (name.length - 3).coerceAtLeast(0)
        measurer.measure(
            buildAnnotatedString {
                append(name.take(split))
                withStyle(SpanStyle(color = palette.accent)) { append(name.drop(split)) }
            },
            style,
            softWrap = false,
            maxLines = 1,
        )
    }
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = name }) {
        // Anton leaves a lot of air above and below its letters, which may stick out of the place it has.
        val air = text.size.height * 0.2f
        val fit = min(1f, min(size.height / text.size.width, size.width / (text.size.height - 2 * air)))
        withTransform({
            translate(left = (text.size.height - air) * fit)
            rotate(90f, Offset.Zero)
            scale(fit, fit, Offset.Zero)
        }) { drawText(text) }
    }
}
