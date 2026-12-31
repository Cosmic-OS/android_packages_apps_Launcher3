package app.cosmic.theme

import android.graphics.Paint
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.cosmic.core.Area
import app.cosmic.core.CosmicFonts
import app.cosmic.core.CosmicTheme
import app.cosmic.core.DockStyle
import app.cosmic.core.Globe
import app.cosmic.core.IconPlate
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.core.PageFrame
import app.cosmic.core.Palette
import app.cosmic.core.PartPlace
import app.cosmic.core.Stage
import app.cosmic.core.ThemePart
import app.cosmic.core.rgb
import app.cosmic.data.Event
import app.cosmic.data.WeatherReport
import app.cosmic.data.WeatherState
import app.cosmic.motion.Act
import app.cosmic.motion.Ring
import app.cosmic.motion.SkyMotion
import app.cosmic.motion.floorMod
import app.cosmic.sky.Scenery
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.daylight
import app.cosmic.sky.place
import app.cosmic.sky.sprite
import app.cosmic.sky.twilight
import app.cosmic.sky.unit
import app.cosmic.sky.wash
import app.cosmic.ui.ForecastCard
import app.cosmic.ui.ForecastStyle
import app.cosmic.ui.Label
import app.cosmic.ui.Numerals
import app.cosmic.ui.OnScreen
import app.cosmic.ui.at
import app.cosmic.ui.click
import app.cosmic.ui.clockTime
import app.cosmic.ui.degrees
import app.cosmic.ui.dial
import app.cosmic.ui.glowAt
import app.cosmic.ui.nameOrNull
import app.cosmic.ui.rememberNow
import app.cosmic.ui.shrinkToFit
import app.cosmic.ui.skyName
import app.cosmic.ui.steps
import app.cosmic.ui.turns
import app.cosmic.world.Tint
import app.cosmic.world.Worlds
import com.android.launcher3.R
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as NameStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Far from home with a golden record, which turns the sky and everything on the page to another hour of today. */
object VoyagerTheme : CosmicTheme {
    override val id = "voyager"
    override val nameRes = R.string.cosmic_voyager_name
    override val descriptionRes = R.string.cosmic_voyager_note
    override val markRes = R.string.cosmic_mark_voyager
    override val markNoteRes = R.string.cosmic_mark_voyager_note
    override val globe = Globe(Globe.Kind.BANDS, rgb(0x2C50CF), rgb(0x4A78EE), rgb(0xE2EBFF), glow = rgb(0x8FB0FF), tilt = 0.35f, open = 0.3f)
    override val palettes = Worlds.byId("voyager").tints.map(::look)
    override val displayFont = CosmicFonts.SPACE_MONO
    override val bodyFont = CosmicFonts.SPACE_MONO
    override val dock = DockStyle.WORDS
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(16f, 62f, 374f, 642f)
    override val taken: List<Area> = listOf(frame.area(0f, 62f, 390f, 490f), frame.area(196f, 490f, 390f, 642f))
    override val turns = true
    override val cardCorner = 3.dp
    override val cardLine = true

    private fun look(tint: Tint) = Palette(
        tint.key, tint.name, listOf(rgb(0x1B2F3A), rgb(0x5B6886)), ink = rgb(0xE9EEF6), accent = tint.accent, sheet = rgb(0x1D2733),
    )

    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override fun cardFill(palette: Palette) = Color.Transparent

    override fun plate(palette: Palette) = IconPlate(palette.sheet.copy(alpha = 0.4f), corner = 0f, line = palette.ink.copy(alpha = 0.65f))

    internal fun act(motion: SkyMotion) = motion.act(Record::class.java) { Record(LocalTime.now().hour) }

    override val sky = listOf(
        SkyLayer { motion, _ ->
            motion.frame
            wash(rgb(0x070A12), rgb(0x070A12))
            place(Scenery.of("voyager/back"), motion, dusk = 0.3f, filter = light(floorMod(act(motion).ring.x, 24f)))
            paleDot(motion)
        },
    )
    /** The same sky by the light of another hour: clear and blue by day, warm at dusk, and as it is at night. */
    private fun light(hour: Float): ColorFilter {
        val day = daylight(hour) * 0.34f
        val dusk = twilight(hour) * 0.30f
        return ColorFilter.lighting(
            Color(1 - 0.25f * day, 1f, 1f),
            Color(0.16f * day + 0.42f * dusk, 0.34f * day + 0.17f * dusk, 0.50f * day + 0.16f * dusk),
        )
    }

    override val stage = Stage(
        R.string.cosmic_voyager_covers, listOf(R.string.cosmic_voyager_goes_beams, R.string.cosmic_voyager_goes_hours), R.string.cosmic_voyager_stays,
    )

    override fun plainWallpaper(palette: Palette): List<Brush> = listOf(palette.wash, glowAt(0.62f, 0.25f, 0.9f, Color.White.copy(alpha = 0.06f)))

    @Composable
    override fun FirstPage() = OnScreen { RecordPage() }

    @Composable
    override fun Clock() = Box(Modifier.fillMaxSize(), Alignment.Center) {
        Column(Modifier.shrinkToFit()) {
            Numerals(190f)
            Date(TextAlign.Start, Modifier.padding(top = 8.dp))
        }
    }

    @Composable
    override fun Forecast(report: WeatherReport) = ForecastCard(report, ForecastStyle(21.sp, RectangleShape))

    @Composable
    override fun Heading(text: String, modifier: Modifier) = Label(text, 13.sp, LocalSkin.current.palette.muted, modifier, tracking = (-0.02).em)
}

/** Earth, from four billion miles away. */
private fun DrawScope.paleDot(motion: SkyMotion) {
    val at = Offset((0.5f + (0.11f - motion.page * 0.06f) * motion.zoom) * size.width, 0.246f * size.height)
    val blue = Color(0xFFBFE0FF)
    drawCircle(Brush.radialGradient(0f to blue.copy(alpha = 0.34f), 0.4f to blue.copy(alpha = 0.16f), 1f to Color.Transparent, center = at, radius = 15 * unit), 15 * unit, at)
    drawCircle(blue, 1.6f * unit, at)
}

/** The record, with one stop for each hour of the day. */
internal class Record(hour: Int) : Act {
    val ring = Ring(24, hour.toFloat())
    override val springs = listOf(ring)
    var front by mutableIntStateOf(hour)

    /** The hour it is, for the probe to lean away from. */
    var home = hour.toFloat()
}

@Composable
private fun BoxScope.RecordPage() {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val view = LocalView.current
    val sky = env.sky
    val act = VoyagerTheme.act(sky)
    val now by rememberNow()
    DisposableEffect(act) {
        act.ring.click = {
            act.front = it
            view.click()
        }
        onDispose { act.ring.click = null }
    }
    // Turned to another hour it stays there for a while, and then comes back by itself.
    LaunchedEffect(act.front, now.hour) {
        act.home = now.hour.toFloat()
        if (act.front == now.hour) return@LaunchedEffect
        delay(LINGER)
        act.ring.bring(now.hour)
        sky.poke()
    }
    val days by env.calendar.days.collectAsState()
    val events = days?.filter { !it.allDay && it.start.toLocalDate() == now.toLocalDate() }.orEmpty()

    Row(Modifier.at(26f, 66f, 338f), Arrangement.SpaceBetween, Alignment.Bottom) {
        Numerals(176f * minOf(LocalSkin.current.clockScale, 1.08f))
        Date(TextAlign.End, Modifier)
    }
    Probe(act, sky)
    Canvas(Modifier.fillMaxSize()) {
        val unit = size.width / 390
        val centre = Offset(392 * unit, 217 / 844f * size.height + 249 * unit)
        drawCircle(
            Brush.radialGradient(0.84f to Color(0x590B1522), 1f to Color.Transparent, center = centre, radius = 268 * unit), 268 * unit, centre,
        )
    }
    val hour = hourName(act.front)
    val reading = reading(act.front, now, events)
    Box(
        Modifier.at(157f, 217f, 470f, 470f).clip(CircleShape)
            .steps(stringResource(R.string.cosmic_record), listOfNotNull(hour, reading.first, reading.second).joinToString(". ")) {
                act.ring.go(act.ring.to + it)
                sky.poke()
            }
            .turns(act.ring, stops = dial(0.5f, 0.5f, 24f)),
    ) { Disc(act, sky, events) }
    Box(Modifier.at(122f, 450f, 48f, 3f).clip(CircleShape).background(Color.White))
    Column(Modifier.at(26f, 392f, 118f)) {
        Label(hour, 27.sp, palette.accent, Modifier.shrinkToFit(), tracking = (-0.08).em, lineHeight = 1.35.em)
        Label(reading.first.orEmpty(), 13.5.sp, palette.ink, Modifier.heightIn(min = 26.dp), tracking = (-0.04).em, maxLines = 2)
        Label(reading.second, 13.5.sp, palette.ink, tracking = (-0.04).em, maxLines = 3)
    }
}

private const val LINGER = 45_000L

@Composable
private fun hourName(hour: Int): String {
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:00" else "h a"
    return LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())).lowercase()
}

/** The weather and what is planned at that hour of today. */
@Composable
private fun reading(hour: Int, now: LocalDateTime, events: List<Event>): Pair<String?, String> {
    val env = LocalCosmic.current
    val report = (env.weather.state.collectAsState().value as? WeatherState.Ready)?.report
    val slot = report?.hourly?.firstOrNull { LocalDateTime.parse(it.time).let { time -> time.toLocalDate() == now.toLocalDate() && time.hour == hour } }
    val sky = slot?.let { "${degrees(it.temp)}, ${stringResource(skyName(it.code)).lowercase()}" }
    val during = events.firstOrNull { it.start.hour <= hour && it.end.isAfter(now.toLocalDate().atTime(hour, 0)) }
    val next = events.firstOrNull { it.start.hour > hour }
    val plan = when {
        during != null -> during.title
        next != null -> stringResource(R.string.cosmic_record_next, next.title, clockTime(next.start))
        else -> stringResource(R.string.cosmic_record_free)
    }
    return sky to plan
}

@Composable
private fun Date(align: TextAlign, modifier: Modifier) {
    val now by rememberNow()
    val locale = Locale.getDefault()
    val text = "${now.dayOfWeek.getDisplayName(NameStyle.FULL, locale)}\n${now.toLocalDate().format(DateTimeFormatter.ofPattern("d MMMM", locale))}"
    Label(text, 13.5.sp, LocalSkin.current.palette.ink, modifier, tracking = (-0.02).em, maxLines = 2, align = align)
}

private val way by lazy { PathParser().parsePathString("M238 60C190 30 120 60 96 132").toPath() }

/** The probe, with the way it came from Earth. It leans as the record turns. */
@Composable
private fun Probe(act: Record, sky: SkyMotion) {
    val palette = LocalSkin.current.palette
    val earth = stringResource(R.string.cosmic_earth)
    val font = LocalSkin.current.body
    val pen = remember(palette, font) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted.toArgb()
            typeface = font.typeface
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        sky.frame
        val unit = size.width / 390
        val top = 112 / 844f * size.height
        withTransform({
            translate(0f, top)
            scale(unit, unit, Offset.Zero)
        }) {
            drawPath(way, palette.ink, alpha = 0.6f, style = Stroke(1.3f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 7f))))
            withTransform({
                translate(96 + sin(sky.time * 0.4f) * 3, 132 + cos(sky.time * 0.33f) * 3)
                rotate(-4 + (act.ring.x - act.home) * 2 + sin(sky.time * 0.2f) * 3, Offset.Zero)
            }) { sprite(Scenery.of("voyager/probe"), Offset.Zero, 178f, anchor = Offset(0.26f, 0.46f)) }
        }
        pen.textSize = 12.sp.toPx()
        drawIntoCanvas { it.nativeCanvas.drawText(earth, 250 * unit, top + 64 * unit, pen) }
    }
}

/** The golden record. Its shine stays where the light is, and what is cut into it turns. */
@Composable
private fun Disc(act: Record, sky: SkyMotion, events: List<Event>) {
    val skin = LocalSkin.current
    val pen = remember(skin.body) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF4A3110.toInt()
            typeface = skin.body.typeface
            textAlign = Paint.Align.CENTER
        }
    }
    val engraved = nameOrNull()?.let { stringResource(R.string.cosmic_record_for, it) }
    Canvas(Modifier.fillMaxSize()) {
        sprite(Scenery.of("voyager/record"), center, size.width)
    }
    Canvas(
        Modifier.fillMaxSize().graphicsLayer {
            sky.frame
            rotationZ = -act.ring.x * 15
        },
    ) {
        // The record is drawn 300 wide.
        val u = size.width / 300
        val cut = Color(0xFF5C3F14)
        val line = 1.1f * u
        pen.textSize = 9.5f * u
        for (hour in 0 until 24) {
            rotate(hour * 15f) {
                if (hour % 2 == 0) drawIntoCanvas { it.nativeCanvas.drawText("%02d".format(hour), 14 * u, 153.5f * u, pen) }
                else drawLine(cut, Offset(9 * u, 150 * u), Offset(19 * u, 150 * u), line)
            }
        }
        events.forEach {
            val a = (it.start.hour + it.start.minute / 60f) / 24 * 2 * PI.toFloat()
            drawCircle(Color(0xFF7A1F12), 3.6f * u, Offset((150 - cos(a) * 110) * u, (150 - sin(a) * 110) * u))
        }
        if (engraved != null) {
            // As the real one has it, by hand round the middle. Often enough that one is always in sight.
            val round = android.graphics.Path().apply { addCircle(center.x, center.y, 52 * u, android.graphics.Path.Direction.CW) }
            val length = 2 * PI.toFloat() * 52 * u
            val hand = Paint(pen).apply {
                textAlign = Paint.Align.LEFT
                textSize = 8.5f * u
            }
            val times = (length / (hand.measureText(engraved) + 22 * u)).toInt().coerceAtLeast(1)
            repeat(times) { i -> drawIntoCanvas { it.nativeCanvas.drawTextOnPath(engraved, round, length * i / times, 0f, hand) } }
        }
        val bright = Color(0xFFF0CF86)
        // The map of pulsars that says where the Sun is.
        for ((x, y) in listOf(-20f to -14f, 24f to 5f, -4f to 28f, 15f to -24f)) drawLine(bright, center, center + Offset(x, y) * u, line)
        drawCircle(bright, 4 * u, alpha = 0.42f, style = Stroke(line))
    }
}
