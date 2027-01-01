package app.cosmic.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.cosmic.lock.ARRIVED
import app.cosmic.lock.LockScene
import app.cosmic.motion.SkyMotion
import app.cosmic.sky.Dyes
import app.cosmic.sky.Scenery
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.globe
import app.cosmic.sky.place
import app.cosmic.sky.smooth
import app.cosmic.sky.unit
import app.cosmic.sky.wash
import app.cosmic.ui.ForecastCard
import app.cosmic.ui.ForecastStyle
import app.cosmic.ui.Label
import app.cosmic.ui.Numerals
import app.cosmic.ui.OnScreen
import app.cosmic.ui.SceneClock
import app.cosmic.ui.at
import app.cosmic.ui.glowAt
import app.cosmic.ui.greeting
import app.cosmic.ui.rememberNow
import app.cosmic.world.Tint
import app.cosmic.world.Worlds
import com.android.launcher3.R
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin

/** Close to the sun: the clock sinks behind its edge, a flare goes over it once an hour, and a rail of icons down one side. */
object UmbraTheme : CosmicTheme {
    override val id = "umbra"
    override val nameRes = R.string.cosmic_umbra_name
    override val descriptionRes = R.string.cosmic_umbra_note
    override val markRes = R.string.cosmic_mark_umbra
    override val markNoteRes = R.string.cosmic_mark_umbra_note
    override val globe = Globe(Globe.Kind.ECLIPSE, rgb(0x0C0B10), rgb(0x000000), rgb(0xFFF0DC), glow = rgb(0xE9A184))
    override val palettes = Worlds.byId("umbra").tints.map(::look)
    override val displayFont = CosmicFonts.JOST
    override val bodyFont = CosmicFonts.JOST
    override val dock = DockStyle.RAIL
    override val dockNames = false
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(8f, 62f, 322f, 642f)

    override val taken = listOf(frame.area(0f, 62f, 390f, 404f))
    override val cardCorner = 6.dp
    override val cardLine = false

    private fun look(tint: Tint) = Palette(
        tint.key, tint.name, listOf(rgb(0x050406), rgb(0x0B080B), rgb(0x120C10)), ink = rgb(0xF1E7DA), accent = tint.accent,
        sheet = rgb(0x1A171B), band = rgb(0x1F191E), onAccent = rgb(0x1A1210),
    )

    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override fun cardFill(palette: Palette) = palette.sheet.copy(alpha = 0.55f)

    override fun plate(palette: Palette) = IconPlate(palette.band.copy(alpha = 0.85f), corner = 0.08f, under = palette.accent)

    /** How far the sun has set on the way to the second page, where it leaves the room to what is there. */
    private fun low(motion: SkyMotion) = 0.37f * smooth(0f, 1f, motion.page)

    override val sky = listOf(
        SkyLayer { motion, skin ->
            wash(rgb(0x050204), rgb(0x050204))
            place(Scenery.of("sun/back", LockScene.Life.BURN), motion, down = low(motion), filter = Dyes.turn(palettes.first().accent, skin.palette.accent))
        },
        SkyLayer(centrepiece = true) { motion, skin ->
            place(Scenery.of("sun/front", LockScene.Life.BOIL), motion, down = low(motion), filter = Dyes.turn(palettes.first().accent, skin.palette.accent))
            flare(motion, skin.palette.accent)
        },
    )

    /** A flare that goes over the edge of the sun once an hour. While the phone charges, the corona grows with the battery. */
    private fun DrawScope.flare(motion: SkyMotion, accent: Color) {
        val sun = Scenery.of("sun/back", LockScene.Life.BURN)?.image ?: return
        // The picture fills the page and is cut where that has another shape, so the sun is as large as the picture is.
        val by = ARRIVED * motion.zoom * maxOf(size.width / sun.width, size.height / sun.height)
        val radius = 0.8f * sun.width * by
        val centre = Offset(size.width / 2 - motion.page * 0.045f * size.width, size.height / 2 + (0.485f - 0.5f) * sun.height * by + radius + low(motion) * size.height)
        if (motion.charge > 0f) {
            val far = 1.34f
            drawCircle(
                Brush.radialGradient(1 / far to accent.copy(alpha = 0.5f * motion.charge), 1.1f / far to accent.copy(alpha = 0.16f * motion.charge), 1f to Color.Transparent, center = centre, radius = radius * far),
                radius * far, centre, blendMode = BlendMode.Plus,
            )
        }
        val minute = LocalTime.now().run { minute + second / 60f }
        val a = Math.toRadians((-29.0 + minute / 60 * 58)).toFloat()
        val at = centre + Offset(sin(a), -cos(a)) * radius
        val glow = 34 * unit
        drawCircle(Brush.radialGradient(0f to accent.copy(alpha = 0.75f), 0.3f to accent.copy(alpha = 0.22f), 1f to Color.Transparent, center = at, radius = glow), glow, at, blendMode = BlendMode.Plus)
        rotate(Math.toDegrees(a.toDouble()).toFloat(), at) {
            scale(1f, 0.16f, at) { drawCircle(Brush.radialGradient(0f to Color(0xFFFFF6E6), 0.35f to Color(0x99FFD9A8), 1f to Color.Transparent, center = at, radius = glow), glow, at, blendMode = BlendMode.Plus) }
        }
    }

    override val stage = Stage(R.string.cosmic_umbra_covers, listOf(R.string.cosmic_umbra_goes), R.string.cosmic_umbra_stays, R.string.cosmic_umbra_keep)

    override fun plainWallpaper(palette: Palette): List<Brush> = listOf(
        palette.wash,
        glowAt(0.57f, 0.335f, 0.9f, palette.glow.copy(alpha = 0.22f)),
    )

    @Composable
    override fun FirstPage() {
        OnScreen {
            SceneClock()
            val dock = LocalSkin.current.dock
            Column(Modifier.at(if (dock.left) dock.railWidth else 0f, 368f, 390f - dock.railWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                greeting(rememberNow().value)?.let { Label(it, 14.5.sp, LocalSkin.current.palette.accent, Modifier.padding(bottom = 2.dp)) }
                WeatherLine(14.5.sp)
            }
        }
    }

    @Composable
    override fun Clock() = Box(Modifier.fillMaxSize(), Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Time() } }

    @Composable
    override fun Forecast(report: WeatherReport) =
        ForecastCard(report, ForecastStyle(26.sp, RoundedCornerShape(3.dp), weight = FontWeight.Light))

    @Composable
    override fun Heading(text: String, modifier: Modifier) = Label(text, 13.sp, LocalSkin.current.palette.accent, modifier)
}

@Composable
private fun ColumnScope.Time() {
    Numerals(200f, Modifier.weight(1f, fill = false))
    Label(longDate(rememberNow().value.toLocalDate()), 14.sp, LocalSkin.current.palette.ink, Modifier.padding(top = 8.dp))
}
