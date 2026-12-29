package app.cosmic.theme

import app.cosmic.ui.greeting
import app.cosmic.core.WallpaperKind
import androidx.compose.foundation.layout.RowScope
import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.cosmic.core.Area
import app.cosmic.core.CosmicFonts
import app.cosmic.core.CosmicRequests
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
import app.cosmic.sky.Light
import app.cosmic.sky.Orbit
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.daylight
import app.cosmic.sky.dunes
import app.cosmic.sky.globe
import app.cosmic.sky.stars
import app.cosmic.ui.ForecastCard
import app.cosmic.ui.ForecastStyle
import app.cosmic.ui.Label
import app.cosmic.ui.OnScreen
import app.cosmic.ui.at
import app.cosmic.ui.click
import app.cosmic.ui.clockTime
import app.cosmic.ui.degrees
import app.cosmic.ui.glowAt
import app.cosmic.ui.pressable
import app.cosmic.ui.rememberNow
import app.cosmic.ui.rememberTimeFormat
import app.cosmic.ui.shrinkToFit
import app.cosmic.ui.steps
import app.cosmic.ui.turns
import com.android.launcher3.R
import java.time.LocalDate
import java.time.format.TextStyle as NameStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlinx.coroutines.delay

/** A desert on Mars in which each ridge is a day. Pulling the nearest one down uncovers the next. */
object OlympusTheme : CosmicTheme {
    override val id = "olympus"
    override val nameRes = R.string.cosmic_olympus_name
    override val descriptionRes = R.string.cosmic_olympus_note
    override val markRes = R.string.cosmic_mark_olympus
    override val markNoteRes = R.string.cosmic_mark_olympus_note
    override val globe = Globe(Globe.Kind.ROCK, rgb(0xC0623F), rgb(0x7A3825), rgb(0xE2A883), glow = rgb(0xFFB596), tilt = 0.4f, open = 0.2f)
    override val palettes = listOf(
        look("rust", R.string.cosmic_palette_rust, 0xFFB38A),
        look("sunset", R.string.cosmic_palette_sunset, 0xA9D0EE),
        look("dust", R.string.cosmic_palette_dust, 0xF3D79B),
    )
    override val displayFont = CosmicFonts.BIG_SHOULDERS
    override val bodyFont = CosmicFonts.JOST
    override val nameWeight = FontWeight.ExtraBold
    override val dock = DockStyle.STONES
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(16f, 62f, 374f, 642f)
    override val taken: List<Area> = listOf(frame.area(0f, 62f, 390f, 226f), frame.area(0f, 404f, 390f, 642f))
    override val turns = true
    override val cardCorner = 10.dp
    override val cardLine = false

    private fun look(key: String, name: Int, accent: Long) = Palette(
        key, name, listOf(rgb(0x0D090F), rgb(0x442119)), ink = rgb(0xFBEADB), accent = rgb(accent), sheet = rgb(0x2A1613),
        fill = rgb(0xFBEADB).copy(alpha = 0.09f),
    )

    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override fun cardFill(palette: Palette) = Color(0xC42A1613)

    override fun plate(palette: Palette) = IconPlate(rgb(0x8A4B38), rgb(0x4A241C), stone = true)

    internal fun act(motion: SkyMotion) = motion.act(Dunes::class.java, ::Dunes)

    private val lamp = Light(-0.5f, 0.5f, 0.6f)
    private val phobos = Globe(Globe.Kind.ROCK, rgb(0xA08C80), rgb(0x6D5C54), rgb(0xC9B7AA), glow = Color.Black)
    private val deimos = Globe(Globe.Kind.ROCK, rgb(0xBFAE9F), rgb(0x8A7A6E), rgb(0xDCCFC2), glow = Color.Black)
    private val near = Orbit(0.85f, 0.135f, 0.045f, then = Orbit(0.84f, 0.665f, 0.042f))
    private val far = Orbit(0.6f, 0.315f, 0.015f, then = Orbit(0.66f, 0.64f, 0.014f))

    override val sky = listOf(
        SkyLayer(detail = 0.75f) { motion, skin ->
            motion.frame
            dunes(act(motion).ring.x, daylight(motion.hour), motion.page, motion.zoom, motion.time, skin.palette.accent)
        },
        SkyLayer { motion, _ ->
            stars(0.6f * (1 - daylight(motion.hour)), motion.zoom, motion.page, below = 0.45f)
            globe(phobos, near.centre(this, motion), near.size(this, motion), spin = motion.time * 0.14f + motion.push, light = lamp)
            globe(deimos, far.centre(this, motion), far.size(this, motion), spin = motion.time * 0.14f + motion.push, light = lamp)
        },
    )
    override val stage = Stage(
        R.string.cosmic_olympus_covers, listOf(R.string.cosmic_olympus_goes_dunes, R.string.cosmic_olympus_goes_pull), R.string.cosmic_olympus_stays,
    )

    override fun plainWallpaper(palette: Palette): List<Brush> = listOf(palette.wash, glowAt(0.5f, 1f, 0.9f, palette.accent.copy(alpha = 0.12f)))

    @Composable
    override fun FirstPage() = OnScreen { DunePage() }

    @Composable
    override fun Clock() = Box(Modifier.fillMaxSize(), Alignment.CenterStart) { Column(Modifier.shrinkToFit()) { Time(110f) } }

    @Composable
    override fun Forecast(report: WeatherReport) = ForecastCard(report, ForecastStyle(32.sp, RoundedCornerShape(6.dp), weight = FontWeight.Bold))

    @Composable
    override fun Heading(text: String, modifier: Modifier) =
        Label(text, 19.sp, LocalSkin.current.palette.accent, modifier, LocalSkin.current.display.family, FontWeight.Bold, tracking = 0.01.em)
}

/** The ridges. The front one is today, and there are as many as the calendar is read ahead. */
internal class Dunes : Act {
    val ring = Ring(DAYS, ends = true)
    override val springs = listOf(ring)
    var front by mutableIntStateOf(0)

    companion object {
        const val DAYS = 5
    }
}

@Composable
private fun Time(size: Float) {
    val skin = LocalSkin.current
    val now by rememberNow()
    Label(
        now.format(rememberTimeFormat(padHour = false)), size.sp * minOf(skin.clockScale, 1.08f), skin.palette.ink, Modifier.widthIn(max = 338.dp).shrinkToFit(),
        skin.display.family, FontWeight.ExtraBold, tracking = (-0.02).em, lineHeight = 0.86.em, snug = true,
    )
    Label(longDate(now.toLocalDate()), 18.sp, skin.palette.ink, Modifier.padding(top = 12.dp))
}

@Composable
private fun BoxScope.DunePage() {
    val env = LocalCosmic.current
    val view = LocalView.current
    val sky = env.sky
    val act = OlympusTheme.act(sky)
    val now by rememberNow()
    val today = now.toLocalDate()
    DisposableEffect(act) {
        act.ring.click = {
            act.front = it
            view.click()
        }
        onDispose { act.ring.click = null }
    }
    LaunchedEffect(act.front) {
        if (act.front == 0) return@LaunchedEffect
        delay(LINGER)
        act.ring.bring(0)
        sky.poke()
    }
    val events by env.calendar.days.collectAsState()
    val report = (env.weather.state.collectAsState().value as? WeatherState.Ready)?.report

    Column(Modifier.at(26f, 58f)) {
        Time(158f)
        greeting(now)?.let { Label(it, 15.sp, LocalSkin.current.palette.accent, Modifier.padding(top = 2.dp)) }
    }
    // Without the land there is nothing to pull down.
    if (LocalSkin.current.wallpaper != WallpaperKind.LIVING) return PlainDays(today, events, report)
    val name = dayOf(today, act.front)
    val spoken = events?.let { all -> all.on(today.plusDays(act.front.toLong())).joinToString(". ") { "${it.title} ${it.start.toLocalTime()}" } }.orEmpty()
    Box(
        Modifier.at(0f, 404f, 390f, 326f).steps(stringResource(R.string.cosmic_dunes), "$name. $spoken") {
            act.ring.go((act.ring.to + it).coerceIn(0f, Dunes.DAYS - 1f))
            sky.poke()
        }.turns(act.ring, upright = true) { from, to, size -> (to.y - from.y) / (size.width / 390) / 130 },
    )
    for (i in 0 until Dunes.DAYS) {
        val date = today.plusDays(i.toLong())
        val high = report?.daily?.firstOrNull { it.date == date.toString() }?.max
        Column(
            Modifier.at(26f, 0f, 338f).graphicsLayer {
                sky.frame
                val j = i - act.ring.x
                val unit = 1.dp.toPx()
                translationY = ((1.54f - 0.475f * (1 - exp(-0.47f * max(j, 0f))) + max(-j, 0f) * 0.8f) * 390 + lerp(17f, 9f, j.coerceIn(0f, 1f))) * unit
                alpha = if (j < -0.6f || j > 2.6f) 0f else (1 - max(0f, j) * 0.05f).coerceIn(0f, 1f)
            },
        ) {
            Row(
                Modifier.graphicsLayer {
                    sky.frame
                    scaleX = (21 + 13 * act.near(i)) / 34
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(0f, 0f)
                },
                Arrangement.spacedBy(10.dp),
            ) { DayName(dayOf(today, i), high, 34f) }
            Plans(
                events?.on(date),
                Modifier.padding(top = 6.dp).graphicsLayer {
                    sky.frame
                    alpha = act.near(i)
                },
                front = act.front == i,
            )
        }
    }
}

@Composable
private fun RowScope.DayName(name: String, high: Double?, size: Float) {
    val skin = LocalSkin.current
    Label(name, size.sp, skin.palette.ink, Modifier.alignByBaseline(), skin.display.family, FontWeight.Bold, tracking = 0.sp, lineHeight = 1.em, snug = true)
    if (high != null) Label(degrees(high), (size * 0.8f).sp, skin.palette.accent, Modifier.alignByBaseline(), skin.display.family, FontWeight.Bold, tracking = 0.sp)
}

/** The same days over a picture, all at once and with only the first plan of each. */
@Composable
private fun BoxScope.PlainDays(today: LocalDate, events: List<Event>?, report: WeatherReport?) =
    Column(Modifier.at(26f, 416f, 338f, 310f), Arrangement.SpaceBetween) {
        for (i in 0 until Dunes.DAYS) {
            val date = today.plusDays(i.toLong())
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayName(dayOf(today, i), report?.daily?.firstOrNull { it.date == date.toString() }?.max, 25f)
                }
                if (events != null || i == 0) Plans(events?.on(date)?.take(1), Modifier.padding(top = 3.dp), front = true, short = true)
            }
        }
    }

private const val LINGER = 45_000L

/** 1 for the day in front, and 0 for all others. */
private fun Dunes.near(i: Int) = (1 - abs(i - ring.x) * 1.6f).coerceIn(0f, 1f)

private fun List<Event>.on(date: LocalDate) = filter { !it.start.toLocalDate().isAfter(date) && it.end.isAfter(date.atStartOfDay()) }

@Composable
private fun dayOf(today: LocalDate, ahead: Int): String = when (ahead) {
    0 -> stringResource(R.string.cosmic_today)
    1 -> stringResource(R.string.cosmic_tomorrow)
    else -> today.plusDays(ahead.toLong()).dayOfWeek.getDisplayName(NameStyle.FULL, Locale.getDefault())
}

/** What is planned for a day, in two columns. */
@Composable
private fun Plans(events: List<Event>?, modifier: Modifier, front: Boolean, short: Boolean = false) {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    if (events.isNullOrEmpty()) {
        val ask = events == null
        val allow = { CosmicRequests.permission(env.launcher, Manifest.permission.READ_CALENDAR) { env.calendar.refresh() } }
        Label(
            stringResource(if (ask) R.string.cosmic_calendar_allow else R.string.cosmic_moon_free), 15.sp, palette.ink,
            if (ask && front) modifier.pressable(onClick = allow) else modifier,
        )
        return
    }
    if (short) {
        val event = events.first()
        val hour = if (event.allDay) stringResource(R.string.cosmic_all_day) else clockTime(event.start)
        Row(modifier.pressable(0.98f) { env.openCalendarEvent(event.id) }, Arrangement.spacedBy(8.dp)) {
            Label(hour, 15.sp, palette.accent)
            Label(event.title.ifBlank { stringResource(R.string.cosmic_untitled) }, 15.sp, palette.ink)
        }
        return
    }
    Column(modifier, Arrangement.spacedBy(7.dp)) {
        events.take(4).chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                pair.forEach { event ->
                    Column(Modifier.weight(1f).then(if (front) Modifier.pressable(0.98f) { env.openCalendarEvent(event.id) } else Modifier)) {
                        Label(if (event.allDay) stringResource(R.string.cosmic_all_day) else clockTime(event.start), 13.sp, palette.accent)
                        Label(event.title.ifBlank { stringResource(R.string.cosmic_untitled) }, 15.sp, palette.ink)
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}
