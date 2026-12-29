package app.cosmic.theme

import app.cosmic.ui.greeting
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import app.cosmic.ui.shrinkToFit
import app.cosmic.ui.rememberTimeFormat
import androidx.compose.ui.unit.em
import android.os.Looper
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import app.cosmic.core.rgb
import app.cosmic.motion.SkyMotion
import app.cosmic.sky.Light
import app.cosmic.sky.SkyLayer
import app.cosmic.sky.canvas
import app.cosmic.sky.stars
import app.cosmic.sky.unit
import app.cosmic.sky.wash
import app.cosmic.ui.Label
import app.cosmic.ui.OnScreen
import app.cosmic.ui.at
import app.cosmic.ui.rememberNow
import com.android.launcher3.R
import kotlin.concurrent.thread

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
    override val palettes = listOf(
        look("comet", R.string.cosmic_palette_comet, 0xFFCF8A),
        look("dust", R.string.cosmic_palette_dust, 0xFF9DB4),
        look("ion", R.string.cosmic_palette_ion, 0x9FC4FF),
    )

    private fun look(key: String, name: Int, accent: Long) =
        Palette(key, name, listOf(rgb(0x05030D), rgb(0x0C0424)), ink = Color.White, accent = rgb(accent), sheet = rgb(0x1A1533))

    override val displayFont = CosmicFonts.JOST
    override val drawsIcons = false
    override val dock = DockStyle.BAR
    override val parts = setOf(ThemePart.WEATHER, ThemePart.CALENDAR, ThemePart.TODO, ThemePart.MUSIC, ThemePart.NOTES)
    override val frame = PageFrame(16f, 62f, 374f, 642f)
    override val taken = listOf(frame.area(0f, 62f, 390f, 150f))
    override val cardCorner = 24.dp
    override val stage: Stage? = null
    override fun placeOf(part: ThemePart): PartPlace = frame.usual(part)

    override val sky = listOf(
        SkyLayer { motion, skin ->
            wash(skin.palette.background.first(), skin.palette.background.last())
            val picture = Halley.picture
            if (picture == null) stars(0.5f, motion.zoom, motion.page) else halley(picture, motion, skin.palette.background)
        },
    )

    /** Its middle stays in the middle of the screen, and it drifts by a tenth of its width from page to page. */
    private fun DrawScope.halley(picture: ImageBitmap, motion: SkyMotion, sky: List<Color>) {
        val all = canvas
        val side = maxOf(895 * unit, all.width * 1.4f, size.height * 1.06f) * motion.zoom
        val drift = 0.505f + motion.page.coerceIn(-0.3f, 2.3f) * minOf(0.1f, 0.08f * side / all.width)
        withTransform({
            translate(all.center.x - drift * side, size.height / 2 - side / 2)
            scale(side / picture.width, side / picture.height, Offset.Zero)
        }) { drawImage(picture, filterQuality = FilterQuality.Medium) }
        // Seen from further away the picture ends within the screen, and there it fades into the sky.
        val top = size.height / 2 - side / 2
        val bottom = top + side
        val fade = side * 0.12f
        if (top > all.top) {
            drawRect(sky.first(), Offset(all.left, all.top), Size(all.width, top - all.top + 1))
            drawRect(Brush.verticalGradient(listOf(sky.first(), sky.first().copy(alpha = 0f)), top, top + fade), Offset(all.left, top), Size(all.width, fade))
        }
        if (bottom < all.bottom) {
            drawRect(Brush.verticalGradient(listOf(sky.last().copy(alpha = 0f), sky.last()), bottom - fade, bottom), Offset(all.left, bottom - fade), Size(all.width, fade))
            drawRect(sky.last(), Offset(all.left, bottom - 1), Size(all.width, size.height))
        }
    }

    @Composable
    override fun FirstPage() = OnScreen { Glance() }
}

/** The wallpaper Cosmic-OS comes with. Read once, away from the screen's thread. */
private object Halley {
    private var asked = false
    private var read by mutableStateOf<ImageBitmap?>(null)
    val picture: ImageBitmap?
        get() {
            // A still for the lock screen is drawn on a thread of its own, once and for all.
            if (read == null && !Looper.getMainLooper().isCurrentThread) read = load()
            if (!asked && read == null) {
                asked = true
                thread(name = "Halley") { read = load() }
            }
            return read
        }

    private fun load(): ImageBitmap? = runCatching {
        val system = Resources.getSystem()
        val id = system.getIdentifier("default_wallpaper", "drawable", "android")
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.HARDWARE
        }
        system.openRawResource(id).use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
    }.getOrNull()
}

/** The day, the weather and what comes next. */
@Composable
private fun BoxScope.Glance() {
    val env = LocalCosmic.current
    val palette = LocalSkin.current.palette
    val now by rememberNow()
    val events by env.calendar.events.collectAsState()
    val hello = greeting(now)
    Column(Modifier.at(26f, if (hello == null) 84f else 66f, 344f)) {
        hello?.let { Label(it, 15.5.sp, palette.ink, Modifier.padding(bottom = 2.dp)) }
        Label(longDate(now.toLocalDate()), 26.sp, palette.ink, weight = FontWeight.Normal)
        Row(Modifier.padding(top = 6.dp, end = 24.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
            WeatherLine(15.5.sp)
            events?.next()?.let { next ->
                Box(Modifier.size(4.dp).clip(CircleShape).background(palette.ink))
                Label("${next.title.ifBlank { stringResource(R.string.cosmic_untitled) }}, ${hourOf(next)}", 15.5.sp, palette.ink)
            }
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
        val size = if (skin.dock.tall) 62.sp else 92.sp
        Label(now.format(rememberTimeFormat(padHour = false)), size * skin.clockScale, skin.palette.ink, Modifier.shrinkToFit(), skin.display.family, tracking = 0.sp, lineHeight = 1.em, snug = true)
        Label(longDate(now.toLocalDate()), 18.sp, skin.palette.ink, Modifier.padding(top = 10.dp, bottom = 4.dp))
        WeatherLine(14.5.sp)
    }
}
