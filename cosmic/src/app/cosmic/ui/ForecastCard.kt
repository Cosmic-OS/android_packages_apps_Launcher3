package app.cosmic.ui

import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicSheet
import app.cosmic.core.LocalCosmic
import app.cosmic.core.LocalSkin
import app.cosmic.data.WeatherReport
import com.android.launcher3.R
import kotlin.math.roundToInt

/** What themes change about the weather card. */
class ForecastStyle(
    val titleSize: TextUnit,
    val chip: Shape,
    val weight: FontWeight = FontWeight.Normal,
)

/**
 * The sky and temperature above a row of hours or days, as much of it as there is room for. Tapping the sky
 * chooses the place, tapping the row goes from hours to days and back.
 */
@Composable
fun ForecastCard(report: WeatherReport, style: ForecastStyle) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val env = LocalCosmic.current
    val skin = LocalSkin.current
    val palette = skin.palette
    val now by rememberNow()
    val narrow = maxWidth < 200.dp
    val chips = !narrow && maxHeight >= 118.dp
    val tall = chips && maxHeight >= 146.dp
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        Row(
            Modifier.fillMaxWidth().pressable(0.98f) { env.sheet = CosmicSheet.WeatherPlace },
            horizontalArrangement = Arrangement.spacedBy(if (narrow) 10.dp else 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeatherGlyph(report.code, report.isDay, palette.ink, Modifier.size(if (tall) 42.dp else if (narrow) 26.dp else 34.dp), weight = 1f)
            Column(Modifier.weight(1f)) {
                Row(Modifier.shrinkToFit(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val size = if (tall) style.titleSize else style.titleSize * 0.85f
                    val font = skin.display.family
                    if (!narrow) Label(stringResource(skyName(report.code)), size, palette.ink, font = font, weight = style.weight, tracking = 0.sp)
                    Label(degrees(report.temp), size, palette.accent, font = font, weight = style.weight, tracking = 0.sp, features = "lnum")
                }
                val range = report.range(now.toLocalDate())
                val line = if (narrow || range == null) {
                    report.place.name
                } else {
                    stringResource(R.string.cosmic_high_low, degrees(range.first), degrees(range.second))
                }
                Label(line, 12.5.sp, palette.muted)
            }
            if (!narrow) {
                Column(horizontalAlignment = Alignment.End) {
                    Fact(stringResource(R.string.cosmic_humidity), "${report.humidity}%")
                    Fact(stringResource(R.string.cosmic_wind), stringResource(if (report.fahrenheit) R.string.cosmic_wind_miles else R.string.cosmic_wind_value, report.wind.roundToInt()))
                }
            }
        }
        if (!chips) return@Column
        val (hourly, setHourly) = rememberHourly(startHourly = true)
        val nowLabel = stringResource(R.string.cosmic_now)
        val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
        Crossfade(hourly, Modifier.pressable(0.985f) { setHourly(!hourly) }, label = "hours or days") { hours ->
            val slots = if (hours) report.hourSlots(now, nowLabel, is24Hour) else report.daySlots(now.toLocalDate(), nowLabel, count = 6)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                slots.forEachIndexed { index, slot -> Chip(slot, index == 0, tall, style, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Fact(name: String, value: String) {
    val palette = LocalSkin.current.palette
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Label(name, 12.5.sp, palette.muted)
        Label(value, 12.5.sp, palette.ink)
    }
}

@Composable
private fun Chip(slot: ForecastSlot, now: Boolean, tall: Boolean, style: ForecastStyle, modifier: Modifier) {
    val palette = LocalSkin.current.palette
    val solid = now
    val ink = if (solid) palette.onAccent else palette.ink
    CompositionLocalProvider(LocalTextShadow provides LocalTextShadow.current.takeIf { !solid }) {
        Column(
            modifier.height(if (tall) 86.dp else 72.dp).clip(style.chip).background(if (solid) palette.accent else palette.ink.copy(alpha = 0.09f)).padding(horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (tall) 5.dp else 3.dp, Alignment.CenterVertically),
        ) {
            val name = if (solid) palette.onAccent else palette.muted
            Label(slot.label, 10.5.sp, name)
            WeatherGlyph(slot.code, slot.isDay, ink, Modifier.size(19.dp), weight = 1.5f)
            Label(degrees(slot.temp), 15.sp, ink)
        }
    }
}
