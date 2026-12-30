package app.cosmic.theme

import app.cosmic.ui.nameOrNull
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import app.cosmic.ui.clockTime
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicEnv
import app.cosmic.core.CosmicFonts
import app.cosmic.core.CosmicSheet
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
import app.cosmic.motion.SkyMotion
import app.cosmic.motion.Spring
import app.cosmic.sky.Light
import app.cosmic.sky.Orbit
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.globe
import app.cosmic.sky.wash
import app.cosmic.ui.ForecastCard
import app.cosmic.ui.ForecastStyle
import app.cosmic.ui.Label
import app.cosmic.ui.OnScreen
import app.cosmic.ui.at
import app.cosmic.ui.click
import app.cosmic.ui.degrees
import app.cosmic.ui.glowAt
import app.cosmic.ui.pressable
import app.cosmic.ui.rememberNow
import app.cosmic.ui.rememberTimeFormat
import app.cosmic.ui.shrinkToFit
import app.cosmic.ui.skyName
import app.cosmic.sky.smooth
import com.android.launcher3.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as NameStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Dark enough to read on ice. */
private val Ink = rgb(0x1D2A34)

/** A bright moon of ice under Jupiter. What comes next shows through a hole in the ice, which opens wide when held. */
object EuropaTheme : CosmicTheme {
    override val id = "europa"
    override val nameRes = R.string.cosmic_europa_name
    override val descriptionRes = R.string.cosmic_europa_note
    override val markRes = R.string.cosmic_mark_europa
    override val markNoteRes = R.string.cosmic_mark_europa_note
    override val light = true
    override val globe = Globe(Globe.Kind.ICE, rgb(0xF1F6F9), rgb(0xB4CDDD), rgb(0x7D4A37), glow = rgb(0xDCEFFF), tilt = 0.2f, open = 0.2f)
    private val jupiter = Globe(Globe.Kind.BANDS, rgb(0xEADFCE), rgb(0xC9A689), rgb(0xFBF5EA), glow = Color.White, tilt = -0.25f, open = 0.12f)
    override val palettes = listOf(
        look("rust", R.string.cosmic_palette_rust, 0xA8512F),
        look("deep", R.string.cosmic_palette_deep, 0x1F5F8B),
        look("moss", R.string.cosmic_palette_moss, 0x4E6B3A),
    )
    override val displayFont = CosmicFonts.BODONI
    override val bodyFont = CosmicFonts.JOST
    override val dock = DockStyle.FLOES
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(16f, 62f, 374f, 642f)
    override val taken = listOf(
        frame.area(0f, 62f, 215f, 345f), frame.area(0f, 290f, 250f, 345f), frame.area(240f, 0f, 390f, 245f), frame.area(0f, 455f, 390f, 642f),
    )
    override val turns = true
    override val cardCorner = 30.dp
    override val cardLine = true

    private fun look(key: String, name: Int, accent: Long) = Palette(
        key, name, listOf(rgb(0xEEF4F8), rgb(0xC3D6E3)), ink = Ink, accent = rgb(accent), muted = rgb(0x435766), sheet = rgb(0xF3F6F8),
        fill = Color(0xA6FFFFFF), line = Color(0xD9FFFFFF),
    )

    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override fun cardFill(palette: Palette) = palette.fill

    override fun plate(palette: Palette) = IconPlate(Color.White, rgb(0xD6E5EE), corner = 0.38f, line = Color.White)
    override fun iconInk(palette: Palette) = Ink

    /** On a picture the letters turn white, and what was pale glass becomes smoked glass. */
    override fun onPicture(palette: Palette) = Palette(
        palette.key, palette.nameRes, listOf(rgb(0x1B2A35)),
        ink = if (palette.ink == Ink) rgb(0xF4F8FA) else palette.ink,
        accent = if (palette.accent == rgb(0xA8512F)) rgb(0xFFC9AE) else lerp(palette.accent, Color.White, 0.55f),
        muted = rgb(0xF4F8FA).copy(alpha = 0.88f), sheet = rgb(0x1D2A34), fill = Color(0x750A0D14), line = Color(0x30FFFFFF),
    )

    internal fun act(motion: SkyMotion) = motion.act(Ice::class.java, ::Ice)

    private val near = Orbit(0.97f, 0.135f, 0.35f, then = Orbit(0.8f, 0.615f, 0.2f))
    private val ground = Orbit(0.5f, 1.26f, 1.36f)

    override val sky = listOf(
        SkyLayer { _, skin -> wash(skin.palette.background.first(), skin.palette.background.last()) },
        SkyLayer(detail = 0.75f, centrepiece = true) { motion, _ ->
            globe(jupiter, near.centre(this, motion), near.size(this, motion), spin = motion.time * 0.1f + motion.push, light = Light(-0.75f, 0.1f, 0.7f))
        },
        SkyLayer(detail = 0.75f, centrepiece = true) { motion, _ ->
            globe(globe, ground.centre(this, motion), ground.size(this, motion), spin = motion.time * 0.012f, light = Light(-0.25f, -0.62f, 0.75f))
        },
    )
    override val stage = Stage(
        R.string.cosmic_europa_covers, listOf(R.string.cosmic_europa_goes_ice, R.string.cosmic_europa_goes_sky), R.string.cosmic_europa_stays,
        R.string.cosmic_europa_keep,
    )

    override fun plainWallpaper(palette: Palette): List<Brush> = listOf(palette.wash, glowAt(0.9f, 0.1f, 0.8f, Color.White.copy(alpha = 0.55f)))

    @Composable
    override fun FirstPage() = OnScreen { IcePage() }

    @Composable
    override fun Clock() {
        val skin = LocalSkin.current
        val now by rememberNow()
        Column(Modifier.fillMaxSize(), Arrangement.Center) {
            val time = now.format(rememberTimeFormat(padHour = false))
            Label(time, 84.sp * skin.clockScale, skin.palette.ink, Modifier.weight(1f, fill = false).shrinkToFit(), skin.display.family, tracking = (-0.04).em, lineHeight = 0.9.em, snug = true)
            Label(longDate(now.toLocalDate()), 16.sp, skin.palette.ink, font = skin.display.family, weight = FontWeight.Medium)
        }
    }

    @Composable
    override fun Forecast(report: WeatherReport) = ForecastCard(report, ForecastStyle(25.sp, CircleShape, weight = FontWeight.Medium))

    @Composable
    override fun Heading(text: String, modifier: Modifier) =
        Label(text, 17.sp, LocalSkin.current.palette.muted, modifier, LocalSkin.current.display.family, FontWeight.Medium, tracking = 0.sp)
}

/** "Monday, 28 December", in whatever order the language has it. */
internal fun longDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))

/** The hole in the ice: where it is, in dp on a screen of 390 by 844, and how far it is open. */
internal class Ice : Act {
    val x = Spring(272f, 200f, 0.9f)
    val y = Spring(578f, 200f, 0.9f)
    val open = Spring(0f, 200f, 0.62f)

    /** How often it was melted. */
    var turn by mutableIntStateOf(0)
    override val springs = listOf(x, y, open)

    val radius get() = (56 + open.x * 66).coerceAtLeast(0f)
    val wide get() = smooth(70f, 112f, radius)

    fun follow(x: Float, y: Float) {
        // Above the finger, or it would be in the way.
        this.x.set(x.coerceIn(30f, 360f))
        this.y.set((y - 20).coerceIn(440f, 660f))
        open.go(1f)
    }

    /** Freezes over again, next to the dock and not under it. */
    fun close() {
        open.go(0f)
        x.go(x.x.coerceIn(74f, 316f))
        y.go(y.x.coerceAtMost(578f))
    }
}

@Composable
private fun BoxScope.IcePage() {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    val palette = skin.palette
    val display = skin.display.family
    val now by rememberNow()
    Column(Modifier.at(26f, 62f)) {
        val (hour, minute) = now.format(rememberTimeFormat(padHour = false)).split(":")
        // Any larger and it would grow into the row of icons below.
        val size = 136.sp * minOf(skin.clockScale, 1.06f)
        Label("$hour\n$minute", size, palette.ink, font = display, tracking = (-0.04).em, maxLines = 2, lineHeight = 0.84.em, snug = true)
        Label(longDate(now.toLocalDate()), 20.sp, palette.ink, Modifier.padding(top = 16.dp, bottom = 2.dp), display, FontWeight.Medium, tracking = 0.sp)
        WeatherLine(14.sp)
    }
    Melt(EuropaTheme.act(env.sky), env)
}

/** "26° and clear", or a way to choose the place. */
@Composable
internal fun WeatherLine(size: TextUnit, modifier: Modifier = Modifier) {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val weather by env.weather.state.collectAsState()
    val report = (weather as? WeatherState.Ready)?.report
    val text = when {
        report != null -> stringResource(R.string.cosmic_degrees_and_sky, degrees(report.temp), stringResource(skyName(report.code)).lowercase())
        weather == WeatherState.NoPlace -> stringResource(R.string.cosmic_place_set)
        else -> return
    }
    Label(text, size, palette.ink, modifier.pressable { env.sheet = CosmicSheet.WeatherPlace })
}

/** The cracks round the hole, each a list of distances from its edge with the angle there. */
private val cracks = List(11) { i ->
    var a = i / 11f * 2 * PI.toFloat() + sin(i * 7f) * 0.2f
    listOf(0f to a) + (1 until 7).map { k ->
        a += sin(i * 13f + k * 5) * 0.11f
        k * (13 + 7 * abs(sin(i * 3f))) to a
    }
}

private fun around(centre: Offset, a: Float, distance: Float) = Offset(centre.x + cos(a) * distance, centre.y + sin(a) * distance)

private fun Path.through(points: List<Offset>) = points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }

/** Uneven, as melting makes it. */
private fun hole(centre: Offset, radius: Float, time: Float) = Path().apply {
    through(
        List(48) { i ->
            val a = i / 48f * 2 * PI.toFloat()
            around(centre, a, radius * (1 + 0.045f * sin(3 * a + time * 0.5f) + 0.035f * sin(5 * a - 1 + time * 0.3f) + 0.02f * sin(9 * a + 2)))
        },
    )
    close()
}

@Composable
private fun BoxScope.Melt(ice: Ice, env: CosmicEnv) {
    val palette = LocalSkin.current.palette
    val display = LocalSkin.current.display.family
    val sky = env.sky
    val view = LocalView.current
    val found = secret(env, ice.turn)
    val spoken = listOfNotNull(found.title, found.text.takeIf { found.isReady } ?: found.short.takeIf { found.lines.isEmpty() })
        .plus(found.lines.map { "${it.second} ${it.first}" }).joinToString(". ")

    val tap = rememberUpdatedState(found.tap)
    Canvas(Modifier.fillMaxSize()) {
        sky.frame
        val unit = size.width / 390
        val centre = Offset(ice.x.x * unit, ice.y.x / 844 * size.height)
        val radius = ice.radius * unit
        val shape = hole(centre, radius, sky.time)
        drawPath(
            shape,
            Brush.radialGradient(
                0f to Color(0xFF2A7F9C), 0.82f to Color(0xFF0A3A54), 1f to Color(0xFF05202F),
                center = centre - Offset(0f, 20 * unit), radius = (radius * 1.1f).coerceAtLeast(1f),
            ),
        )
        drawPath(shape, Color(0x59FFFFFF), style = Stroke(12 * unit, join = StrokeJoin.Round))
        drawPath(shape, Color.White, style = Stroke(3 * unit, join = StrokeJoin.Round))
        val shown = ((ice.radius - 56) / 30).coerceIn(0f, 1f)
        found.photo?.let { photo ->
            // It thaws into view. Words over it, if there are any, need it darker.
            val half = 126 * unit
            clipPath(shape) {
                drawImage(
                    photo, dstOffset = IntOffset((centre.x - half).roundToInt(), (centre.y - half).roundToInt()),
                    dstSize = IntSize((half * 2).roundToInt(), (half * 2).roundToInt()), alpha = ice.wide * if (found.text == null) 1f else 0.4f,
                )
            }
        }
        if (shown > 0.01f) {
            cracks.forEach { crack ->
                val path = Path().apply { through(crack.map { (k, a) -> around(centre, a, (ice.radius + k * ice.wide) * unit) }) }
                drawPath(path, Color.White, alpha = shown, style = Stroke(2 * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
    // The next thing, while the hole is small.
    val pale = rgb(0xEEF7FB)
    Column(Modifier.inHole(ice, sky) { show(1 - ice.wide, 1 + ice.wide * 0.3f) }.width(94.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        found.hint?.let { Label(it, 13.sp, rgb(0xB9DEEC)) }
        Label(
            found.short, if (found.hint == null) 15.sp else 17.sp, pale, Modifier.padding(top = 2.dp, bottom = 3.dp), display, FontWeight.Medium,
            tracking = 0.sp, maxLines = if (found.hint == null) 3 else 2, align = TextAlign.Center, lineHeight = 1.14.em,
        )
        found.detail?.let { Label(it, 13.sp, rgb(0xB9DEEC), align = TextAlign.Center) }
    }
    // Everything, once it is wide open.
    Column(Modifier.inHole(ice, sky) { show(ice.wide, 0.8f + ice.wide * 0.2f) }.width(178.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Who said it comes after what was said.
        val words = found.text
        if (words == null || !found.isReady || found.lines.isNotEmpty()) found.title?.let { Heading(it, pale) }
        if (words != null) {
            val size = if (words.length > 90) 15.sp else 18.sp
            Label(words, size, pale, font = display, weight = FontWeight.Medium, tracking = 0.sp, maxLines = 9, align = TextAlign.Center, lineHeight = 1.2.em)
            if (found.isReady && found.lines.isEmpty()) found.title?.let { Label(it, 13.5.sp, rgb(0xB9DEEC), Modifier.padding(top = 9.dp), align = TextAlign.Center) }
        } else if (!found.isReady) {
            Label(found.short, 16.sp, pale, maxLines = 3, align = TextAlign.Center)
        }
        found.lines.forEach { (hour, name) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(10.dp)) {
                Label(hour, 14.5.sp, rgb(0xA9D3E4))
                Label(name, 14.5.sp, pale)
            }
        }
    }
    Box(
        Modifier.at(26f, 580f).graphicsLayer {
            sky.frame
            // It makes way for the hole, wherever that is.
            val away = Offset(ice.x.x - 90, ice.y.x - 597).getDistance()
            alpha = (1 - ice.open.x * 4).coerceIn(0f, 1f) * smooth(100f, 140f, away)
        }.clip(CircleShape).background(Color(0xD9FFFFFF)).padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Label(nameOrNull()?.let { stringResource(R.string.cosmic_ice_hold_name, it) } ?: stringResource(R.string.cosmic_ice_hold), 14.5.sp, rgb(0x1D2A34)) }
    Box(
        Modifier.at(0f, 430f, 390f, 270f).semantics {
            contentDescription = spoken
            onClick {
                found.tap?.invoke()
                found.tap != null
            }
        }.melts(ice, sky, view) { tap.value?.invoke() },
    )
}

@Composable
private fun Heading(text: String, pale: Color) =
    Label(text, 20.sp, pale, Modifier.padding(bottom = 8.dp), LocalSkin.current.display.family, FontWeight.Medium, tracking = 0.sp)

private fun GraphicsLayerScope.show(alpha: Float, scale: Float) {
    this.alpha = alpha.coerceIn(0f, 1f)
    scaleX = scale
    scaleY = scale
}

/** Keeps something in the middle of the hole. */
private fun Modifier.inHole(ice: Ice, sky: SkyMotion, look: GraphicsLayerScope.() -> Unit) = layout { measurable, screen ->
    val placed = measurable.measure(screen.copy(minWidth = 0, minHeight = 0))
    layout(screen.maxWidth, screen.maxHeight) {
        placed.placeWithLayer(0, 0) {
            sky.frame
            translationX = ice.x.x * screen.maxWidth / 390f - placed.width / 2f
            translationY = ice.y.x / 844f * screen.maxHeight - placed.height / 2f
            look()
        }
    }
}

/** Holding the ice melts it open, and the hole follows the finger. A quick swipe still belongs to the launcher. */
private fun Modifier.melts(ice: Ice, sky: SkyMotion, view: View, tap: () -> Unit) = pointerInput(ice) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        val unit = size.width / 390f
        val screen = size.height / 270f * 844f
        fun follow(at: Offset) {
            ice.follow(at.x / unit, 430 + at.y / screen * 844f)
            sky.poke(2f)
        }
        var mine = false
        var last = down.position
        var ended = down.uptimeMillis
        while (true) {
            val event = if (mine) awaitPointerEvent() else withTimeoutOrNull(HOLD) { awaitPointerEvent() }
            val change = event?.changes?.firstOrNull { it.id == down.id }
            if (change != null) {
                ended = change.uptimeMillis
                last = change.position
                if (!change.pressed) {
                    if (!mine && !change.isConsumed && (last - down.position).getDistance() < viewConfiguration.touchSlop) tap()
                    change.consume()
                    break
                }
                change.consume()
            } else if (event != null) {
                break
            }
            if (!mine && (event == null || ended - down.uptimeMillis >= HOLD)) {
                mine = true
                ice.turn++
                view.parent?.requestDisallowInterceptTouchEvent(true)
                view.click()
            }
            if (mine) follow(last)
        }
        ice.close()
        sky.poke()
    }
}

private const val HOLD = 140L

@Composable
internal fun hourOf(event: Event): String {
    val day = event.start.toLocalDate().takeIf { it.isAfter(LocalDate.now()) }?.dayOfWeek?.getDisplayName(NameStyle.SHORT, Locale.getDefault())
    val hour = if (event.allDay) stringResource(R.string.cosmic_all_day) else clockTime(event.start)
    return listOfNotNull(day, hour).joinToString(" ")
}
