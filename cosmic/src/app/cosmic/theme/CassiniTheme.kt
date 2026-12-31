package app.cosmic.theme

import android.app.AlarmManager
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as Outline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.cosmic.core.Area
import app.cosmic.core.CosmicEnv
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
import app.cosmic.data.WeatherReport
import app.cosmic.data.WeatherState
import app.cosmic.motion.Act
import app.cosmic.motion.Ring
import app.cosmic.motion.SkyMotion
import app.cosmic.motion.Spring
import app.cosmic.sky.Light
import app.cosmic.sky.Scenery
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.globe
import app.cosmic.sky.haze
import app.cosmic.sky.place
import app.cosmic.sky.smooth
import app.cosmic.sky.sprite
import app.cosmic.sky.stride
import app.cosmic.sky.wash
import app.cosmic.ui.CosmicOverlay
import app.cosmic.ui.Drawn
import app.cosmic.ui.ForecastCard
import app.cosmic.ui.ForecastStyle
import app.cosmic.ui.Label
import app.cosmic.ui.LocalScreen
import app.cosmic.ui.Numerals
import app.cosmic.ui.OnScreen
import app.cosmic.ui.SceneClock
import app.cosmic.ui.ScreenPlace
import app.cosmic.ui.at
import app.cosmic.ui.click
import app.cosmic.ui.clockTime
import app.cosmic.ui.degrees
import app.cosmic.ui.dial
import app.cosmic.ui.glowAt
import app.cosmic.ui.nameOrNull
import app.cosmic.ui.pressable
import app.cosmic.ui.rememberNow
import app.cosmic.ui.skyName
import app.cosmic.ui.turns
import app.cosmic.world.Tint
import app.cosmic.world.Worlds
import com.android.launcher3.R
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle as NameStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A planet with rings and five moons, each of which has something to tell and can be flown to. */
object CassiniTheme : CosmicTheme {
    override val id = "cassini"
    override val nameRes = R.string.cosmic_cassini_name
    override val descriptionRes = R.string.cosmic_cassini_note
    override val markRes = R.string.cosmic_mark_cassini
    override val markNoteRes = R.string.cosmic_mark_cassini_note
    override val globe = Globe(
        Globe.Kind.BANDS, rgb(0xD9B98A), rgb(0xA97F55), rgb(0xF2DFBA), glow = rgb(0xF0C98C),
        ring = Globe.Ring(1.26f, 2.24f, rgb(0xD9C6A4)), tilt = -LEAN, open = 0.36f,
    )
    override val palettes = Worlds.byId("cassini").tints.map(::look)
    override val displayFont = CosmicFonts.JOST
    override val bodyFont = CosmicFonts.JOST
    override val nameWeight = FontWeight.ExtraLight
    override val dock = DockStyle.ARC
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(16f, 62f, 374f, 642f)
    override val taken: List<Area> = listOf(frame.area(0f, 62f, 390f, 642f))
    override val turns = true
    override val cardCorner = 24.dp
    override val cardLine = true

    private fun look(tint: Tint) = Palette(
        tint.key, tint.name, listOf(rgb(0x070607), rgb(0x17110D)), ink = rgb(0xF4EAD6), accent = tint.accent, sheet = rgb(0x241B14),
        fill = Color(0x8C1A140F),
    )

    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override fun cardFill(palette: Palette) = Color(0x8C1A140F)

    override fun plate(palette: Palette) = IconPlate(palette.sheet.copy(alpha = 0.85f), line = palette.accent.copy(alpha = 0.75f), lineWidth = 1.5f)

    internal fun act(motion: SkyMotion) = motion.act(Moons::class.java, ::Moons)

    override val sky = listOf(
        SkyLayer { motion, skin ->
            wash(skin.palette.background.first(), skin.palette.background.last())
            place(Scenery.of("saturn/back"), motion)
        },
        SkyLayer(centrepiece = true) { motion, _ ->
            val act = act(motion)
            motion.frame
            val v = act.dive.x
            val t = smooth(0f, 1f, motion.page)
            val radius = lerp(0.285f, 0.62f, t) * size.width * motion.zoom * (1 + v * 1.5f)
            sprite(
                Scenery.of("saturn/home"), saturn(motion),
                radius * SATURN, alpha = 1 - v * 0.5f,
            )
        },
        SkyLayer(centrepiece = true) { motion, _ ->
            // Those at the back are hidden by the planet, not by its rings: they are further out.
            val planet = Outline().apply { addOval(Rect(saturn(motion), size.width * lerp(0.285f, 0.62f, smooth(0f, 1f, motion.page)) * motion.zoom * 0.95f)) }
            clipPath(planet, ClipOp.Difference) { moons(motion, front = false) }
            moons(motion, front = true)
        },
    )

    /** Where the planet is. It gives way to a moon that is flown to, and sinks on the way to the second page. */
    private fun DrawScope.saturn(motion: SkyMotion): Offset {
        val v = act(motion).dive.x
        val x = 0.5f - v * 250 / 390
        val y = lerp(MIDDLE, 1.24f, smooth(0f, 1f, motion.page)) - v * 60 / 844
        return Offset((0.5f + (x - 0.5f) * motion.zoom) * size.width, (0.5f + (y - 0.5f) * motion.zoom) * size.height)
    }

    private fun DrawScope.moons(motion: SkyMotion, front: Boolean) {
        val act = act(motion)
        motion.frame
        MOONS.forEachIndexed { i, moon ->
            val spot = act.spot(i, size)
            if ((spot.near >= 0.5f) != front) return@forEachIndexed
            val centre = Offset(size.width / 2, size.height / 2)
            val radius = spot.radius * motion.zoom
            // A whole picture is only needed once it is near.
            sprite(
                Scenery.of("saturn/${moon.picture}", small = if (act.dive.x > 0.02f) 1 else 4), centre + (spot.at - centre - Offset(motion.page * stride, 0f)) * motion.zoom,
                radius * 2 / 0.94f, alpha = if (abs(act.ring.away(i)) > 1.4f) 1 - act.dive.x else 1f,
                // From afar it is darker, so that what stands on it can be read.
                filter = haze(Color.Black, 0.34f * (1 - act.dive.x)),
            )
        }
    }

    override val stage = Stage(
        R.string.cosmic_cassini_covers, listOf(R.string.cosmic_cassini_goes_saturn, R.string.cosmic_cassini_goes_dive), R.string.cosmic_cassini_stays,
        R.string.cosmic_cassini_keep,
    )

    override fun plainWallpaper(palette: Palette): List<Brush> = listOf(palette.wash, glowAt(0.5f, 0.3f, 0.9f, palette.accent.copy(alpha = 0.12f)))

    @Composable
    override fun FirstPage() = OnScreen { SaturnPage() }

    @Composable
    override fun Clock() = Box(Modifier.fillMaxSize(), Alignment.Center) { Numerals(200f) }

    @Composable
    override fun Forecast(report: WeatherReport) = ForecastCard(report, ForecastStyle(26.sp, CircleShape, weight = FontWeight.Light))

    @Composable
    override fun Heading(text: String, modifier: Modifier) = Label(text, 13.sp, LocalSkin.current.palette.muted, modifier)
}

/** How far the rings lean, in radians. */
private const val LEAN = 0.35f

/** How far down the screen Saturn stands, and how much wider its picture is than the planet's radius. */
private const val MIDDLE = 0.521f
private const val SATURN = 2400f / 520f

/** Where most themes put their parts on the second page. */
internal fun PageFrame.usual(part: ThemePart): PartPlace = when (part) {
    ThemePart.WEATHER -> cells(1, 0, 0, 4, 2)
    ThemePart.CALENDAR -> cells(1, 0, 2, 2, 2)
    ThemePart.TODO -> cells(1, 2, 2, 2, 2)
    ThemePart.MUSIC -> cells(1, 0, 4, 2, 1)
    ThemePart.NOTES -> cells(1, 2, 4, 2, 1)
    ThemePart.SEARCH -> cells(1, 0, 5, 4, 1)
}

internal class Moon(val name: Int, val job: Int, val icon: String, val picture: String)

private val MOONS = listOf(
    Moon(R.string.cosmic_moon_rhea, R.string.cosmic_moon_alarm, "clock", "rhea"),
    Moon(R.string.cosmic_moon_titan, R.string.cosmic_kind_weather, "cloud", "titan"),
    Moon(R.string.cosmic_moon_enceladus, R.string.cosmic_kind_calendar, "cal", "enceladus"),
    Moon(R.string.cosmic_moon_mimas, R.string.cosmic_kind_todo, "list", "mimas"),
    Moon(R.string.cosmic_moon_iapetus, R.string.cosmic_moon_music, "note", "iapetus"),
)

/** The moons on their orbit, or side by side once you have dived in. */
internal class Moons : Act {
    val ring = Ring(5)
    val dive = Spring(0f, 200f, 0.8f)
    override val springs = listOf(ring, dive)
    var front by mutableIntStateOf(0)

    class Spot(val at: Offset, val radius: Float, val near: Float)

    /** Of moon [i], on a screen of the given [size]. */
    fun spot(i: Int, size: Size): Spot {
        val unit = size.width / 390
        val away = ring.away(i)
        val a = away / 5 * 2 * PI.toFloat()
        val near = (cos(a) + 1) / 2
        val x = sin(a) * 182
        val y = cos(a) * 84
        val orbit = Offset(
            (195 + x * cos(LEAN) + y * sin(LEAN)) * unit,
            MIDDLE * size.height + (y * cos(LEAN) - x * sin(LEAN)) * unit,
        )
        val close = Offset((195 + away * 400) * unit, 222 / 844f * size.height)
        val v = dive.x
        return Spot(orbit + (close - orbit) * v, lerp(lerp(11f, 26f, near), 136f, v) * unit, near)
    }
}

@Composable
private fun BoxScope.SaturnPage() {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    val palette = skin.palette
    val view = LocalView.current
    val sky = env.sky
    val act = CassiniTheme.act(sky)
    DisposableEffect(act) {
        act.ring.click = {
            act.front = it
            view.click()
        }
        onDispose { act.ring.click = null }
    }
    // Once a picture covers the planet, its moons are ordinary buttons on a line.
    val buttons = skin.overPicture && !skin.keepsCentrepiece || skin.wallpaper == app.cosmic.core.WallpaperKind.PLAIN && !skin.keepsCentrepiece
    val gone = Modifier.graphicsLayer {
        sky.frame
        alpha = (1 - act.dive.x * 2.4f).coerceIn(0f, 1f)
    }
    AlongTheRing(gone)
    Box(Modifier.at(0f, 275f, 390f, 330f).turns(act.ring, stops = dial(0.5f, 0.5f, 5f)))
    if (buttons) {
        Canvas(Modifier.fillMaxSize().then(gone)) {
            val centre = Offset(size.width / 2, MIDDLE * size.height)
            val unit = size.width / 390
            rotate(-LEAN * 180 / PI.toFloat(), centre) {
                drawOval(palette.accent, centre - Offset(182f, 84f) * unit, Size(364f, 168f) * unit, alpha = 0.5f, style = Stroke(1.5f * unit))
            }
        }
    }
    MOONS.forEachIndexed { i, moon ->
        val name = stringResource(R.string.cosmic_moon_job, stringResource(moon.name), stringResource(moon.job))
        val front = act.front == i
        Box(
            Modifier.at(0f, 0f, 48f, 48f).graphicsLayer {
                sky.frame
                val screen = Size(390.dp.toPx(), size.height)
                val spot = act.spot(i, Size(screen.width, sky.height(env)))
                translationX = spot.at.x - size.width / 2
                translationY = spot.at.y - size.height / 2
                scaleX = lerp(0.5f, 1.15f, spot.near)
                scaleY = scaleX
                val behind = spot.near < 0.32f && !buttons && (spot.at - Offset(screen.width / 2, MIDDLE * sky.height(env))).getDistance() < 112.dp.toPx()
                alpha = (1 - act.dive.x * 3).coerceIn(0f, 1f) * if (behind) 0f else lerp(0.5f, 1f, spot.near)
            }
                .then(if (buttons) Modifier.clip(CircleShape).background(if (front) palette.accent else palette.sheet).border(1.dp, palette.line, CircleShape) else Modifier)
                .then(if (front && !buttons) Modifier.border(2.dp, palette.accent, CircleShape) else Modifier)
                .pressable {
                    if (act.ring.front == i) diveIn(env) else act.ring.bring(i)
                    sky.poke()
                }
                .semantics { contentDescription = name },
            Alignment.Center,
        ) { Drawn(moon.icon, 21.dp, if (front && buttons) palette.onAccent else Color.White) }
    }
    Box(Modifier.fillMaxSize().then(gone)) { SceneClock(up = 0.06f) }
    Column(Modifier.at(0f, 622f, 390f).then(gone), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.pressable { diveIn(env) }.heightIn(min = 44.dp).widthIn(max = 340.dp).clip(CircleShape)
                .background(palette.sheet.copy(alpha = 0.69f)).border(1.dp, palette.line, CircleShape).padding(horizontal = 20.dp),
            Arrangement.spacedBy(9.dp),
            Alignment.CenterVertically,
        ) {
            Label(stringResource(MOONS[act.front].job), 15.5.sp, palette.accent)
            Label(glance(act.front), 15.5.sp, palette.ink)
        }
    }
}

private fun SkyMotion.height(env: CosmicEnv) = env.launcher.dragLayer.height.toFloat()

/** How much of the line along the rings is on the screen. */
private const val IN_SIGHT = 0.53f

/** The date, written along the front of the rings. */
@Composable
private fun AlongTheRing(modifier: Modifier) {
    val skin = LocalSkin.current
    val now by rememberNow()
    val locale = Locale.getDefault()
    val date = "${now.dayOfWeek.getDisplayName(NameStyle.FULL, locale)}  ${now.dayOfMonth}  ${now.month.getDisplayName(NameStyle.FULL, locale)}"
    val name = nameOrNull()
    val pen = remember(skin.body, skin.palette.accent) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = skin.body.typeface
            color = skin.palette.accent.toArgb()
            letterSpacing = 0.2f
            textAlign = Paint.Align.CENTER
        }
    }
    Canvas(modifier.fillMaxSize().semantics { contentDescription = date }) {
        val unit = size.width / 390
        val path = Path()
        for (i in 0..40) {
            val a = PI.toFloat() * (0.86f - i / 40f * 0.72f)
            val x = cos(a) * 285
            val y = sin(a) * 146
            val px = (195 + x * cos(LEAN) + y * sin(LEAN)) * unit
            val py = MIDDLE * size.height + (y * cos(LEAN) - x * sin(LEAN)) * unit
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        pen.textSize = 15.sp.toPx()
        // A long name makes the line smaller. If that isn't enough the date is alone, rather than with half a name.
        val room = PathMeasure(path, false).length * IN_SIGHT / pen.measureText("$date  \u00b7  $name")
        val fits = room > 0.78f
        if (name != null && fits && room < 1) pen.textSize *= room
        drawIntoCanvas { it.nativeCanvas.drawTextOnPath(if (name != null && fits) "$date  \u00b7  $name" else date, path, 0f, 0f, pen) }
    }
}

/** What a moon has to say in one line. */
@Composable
private fun glance(moon: Int): String {
    val env = LocalCosmic.current
    val now by rememberNow()
    return when (moon) {
        0 -> nextAlarm(env, now)?.let { stringResource(R.string.cosmic_moon_alarm_at, clockTime(it), dayName(it)) }
            ?: stringResource(R.string.cosmic_moon_no_alarm)

        1 -> {
            val report = (env.weather.state.collectAsState().value as? WeatherState.Ready)?.report
            if (report == null) stringResource(R.string.cosmic_place_set) else "${degrees(report.temp)}, ${stringResource(skyName(report.code))}"
        }

        2 -> {
            val events by env.calendar.events.collectAsState()
            val next = events?.next()
            when {
                events == null -> stringResource(R.string.cosmic_calendar_allow)
                next == null -> stringResource(R.string.cosmic_moon_free)
                else -> next.title
            }
        }

        3 -> {
            val state by env.store.state.collectAsState()
            val left = state.todos.count { !it.done }
            if (left == 0) stringResource(R.string.cosmic_moon_done) else androidx.compose.ui.res.pluralStringResource(R.plurals.cosmic_moon_left, left, left)
        }

        else -> env.media.track.collectAsState().value?.title ?: stringResource(R.string.cosmic_media_empty)
    }
}

private fun nextAlarm(env: CosmicEnv, now: LocalDateTime): LocalDateTime? =
    env.launcher.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime
        ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }?.takeIf { it.isAfter(now) }

@Composable
private fun dayName(time: LocalDateTime): String = DateUtils.getRelativeTimeSpanString(
    time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS,
).toString().replaceFirstChar { it.lowercase() }

/** Falls towards the moon in front until it fills the sky. Back, Home and "Zoom out" rise again. */
private fun diveIn(env: CosmicEnv) {
    val sky = env.sky
    val act = CassiniTheme.act(sky)
    act.dive.go(1f)
    sky.turned(1.5f)
    sky.poke(2f)
    CosmicOverlay.show(env.launcher, "moon", onClosed = {
        act.dive.go(0f)
        sky.poke(1.4f)
    }) { overlay, _ ->
        val layer = env.launcher.dragLayer
        androidx.compose.runtime.CompositionLocalProvider(LocalScreen provides ScreenPlace(layer.width, layer.height, androidx.compose.ui.unit.IntOffset.Zero)) {
            OnScreen { MoonPage(act, sky) { overlay.close(true) } }
        }
    }
}

@Composable
private fun BoxScope.MoonPage(act: Moons, sky: SkyMotion, rise: () -> Unit) {
    val palette = LocalSkin.current.palette
    val shown = Modifier.graphicsLayer {
        sky.frame
        alpha = smooth(0.55f, 1f, act.dive.x)
    }
    Box(Modifier.fillMaxSize().then(shown).drawBehind { drawRect(Brush.verticalGradient(0.42f to Color.Transparent, 0.62f to palette.background.first().copy(alpha = 0.86f))) })
    Box(Modifier.fillMaxSize().turns(act.ring) { from, to, size -> (from.x - to.x) / (size.width * 300 / 390) })
    Row(Modifier.at(28f, 372f, 334f).then(shown), Arrangement.SpaceBetween, Alignment.Bottom) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            Label(stringResource(MOONS[act.front].name), 38.sp, palette.ink, weight = FontWeight.ExtraLight, tracking = 0.sp)
            Label(stringResource(MOONS[act.front].job), 16.sp, palette.accent, Modifier.padding(bottom = 6.dp))
        }
        Box(
            Modifier.pressable(onClick = rise).heightIn(min = 44.dp).clip(CircleShape).background(palette.sheet.copy(alpha = 0.69f))
                .border(1.dp, palette.line, CircleShape).padding(horizontal = 17.dp),
            Alignment.Center,
        ) { Label(stringResource(R.string.cosmic_moon_rise), 14.sp, palette.ink) }
    }
    Column(
        Modifier.at(28f, 446f, 334f, 380f).graphicsLayer {
            sky.frame
            val v = act.dive.x
            translationY = (1 - v) * 90.dp.toPx()
            scaleX = lerp(0.8f, 1f, v)
            scaleY = scaleX
            alpha = smooth(0.55f, 1f, v) * (1 - abs(act.ring.away(act.front)) * 2.4f).coerceIn(0f, 1f)
        },
    ) { MoonContent(act.front) }
}
