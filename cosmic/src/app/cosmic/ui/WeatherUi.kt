package app.cosmic.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import app.cosmic.data.WeatherReport
import com.android.launcher3.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, THUNDER }

fun skyOf(code: Int): Sky = when (code) {
    0, 1 -> Sky.CLEAR
    2 -> Sky.PARTLY
    3 -> Sky.CLOUDY
    45, 48 -> Sky.FOG
    in 71..77, 85, 86 -> Sky.SNOW
    in 95..99 -> Sky.THUNDER
    else -> Sky.RAIN
}

/** Names for the WMO weather codes the forecast uses. */
@StringRes
fun skyName(code: Int): Int = when (code) {
    0 -> R.string.cosmic_sky_clear
    1 -> R.string.cosmic_sky_mostly_clear
    2 -> R.string.cosmic_sky_partly_cloudy
    3 -> R.string.cosmic_sky_overcast
    45, 48 -> R.string.cosmic_sky_fog
    in 51..57 -> R.string.cosmic_sky_drizzle
    in 61..67 -> R.string.cosmic_sky_rain
    in 71..77 -> R.string.cosmic_sky_snow
    in 80..82 -> R.string.cosmic_sky_showers
    85, 86 -> R.string.cosmic_sky_snow_showers
    in 95..99 -> R.string.cosmic_sky_thunderstorm
    else -> R.string.cosmic_sky_overcast
}

fun degrees(value: Double) = "${value.roundToInt()}°"

data class ForecastSlot(val label: String, val temp: Double, val code: Int, val isDay: Boolean)

/** Now, then the next even hours. */
fun WeatherReport.hourSlots(now: LocalDateTime, nowLabel: String, is24Hour: Boolean, count: Int = 6): List<ForecastSlot> {
    val format = DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h a", Locale.getDefault())
    val next = hourly.asSequence()
        .map { LocalDateTime.parse(it.time) to it }
        .filter { (time, _) -> time.isAfter(now) && time.hour % 2 == 0 }
        .take(count - 1)
        .map { (time, slot) -> ForecastSlot(time.format(format).lowercase(), slot.temp, slot.code, slot.isDay) }
    return listOf(ForecastSlot(nowLabel, temp, code, isDay)) + next
}

/** Today's highest and lowest temperatures, if the forecast still covers today. */
fun WeatherReport.range(today: LocalDate): Pair<Double, Double>? =
    daily.firstOrNull { it.date == today.toString() }?.let { it.max to it.min }

fun WeatherReport.daySlots(today: LocalDate, todayLabel: String, count: Int = 7): List<ForecastSlot> {
    val format = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
    return daily.map { LocalDate.parse(it.date) to it }.filter { (date, _) -> !date.isBefore(today) }.take(count)
        .map { (date, slot) ->
            ForecastSlot(if (date == today) todayLabel else date.format(format), slot.max, slot.code, isDay = true)
        }
}

private class SkyShapes {
    val cloud: Path = union(
        circle(8.6f, 13.6f, 3.9f),
        circle(13.2f, 11f, 5f),
        circle(17.4f, 14.2f, 3.3f),
        Path().apply { addRect(Rect(8.6f, 12.5f, 17.4f, 17.5f)) },
    )
    val moon: Path = Path().apply { op(circle(11.6f, 12.4f, 8.2f), circle(16.4f, 8f, 7.6f), PathOperation.Difference) }
    val bolt = Path().apply {
        moveTo(12.6f, 13.6f)
        lineTo(10.4f, 17.4f)
        lineTo(13.2f, 17.4f)
        lineTo(11.2f, 21.2f)
    }

    private fun circle(x: Float, y: Float, r: Float) = Path().apply { addOval(Rect(Offset(x, y), r)) }

    private fun union(first: Path, vararg rest: Path) = rest.fold(first) { all, next ->
        Path().apply { op(all, next, PathOperation.Union) }
    }
}

/** Line-art weather symbols, drawn on a 24 unit grid. */
@Composable
fun WeatherGlyph(code: Int, isDay: Boolean, color: Color, modifier: Modifier = Modifier, weight: Float = 1.4f) {
    val shapes = remember { SkyShapes() }
    val sky = skyOf(code)
    Canvas(modifier) {
        val line = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            when (sky) {
                Sky.CLEAR -> if (isDay) sun(color, line, Offset(12f, 12f), 1f) else drawPath(shapes.moon, color, style = line)

                Sky.PARTLY -> {
                    if (isDay) sun(color, line, Offset(7.4f, 7.6f), 0.62f, hideBehindCloud = true)
                    drawPath(shapes.cloud, color, style = line)
                }

                Sky.CLOUDY -> drawPath(shapes.cloud, color, style = line)

                Sky.FOG -> {
                    raisedCloud(shapes, color, line)
                    drawLine(color, Offset(6f, 18.2f), Offset(18f, 18.2f), weight, StrokeCap.Round)
                    drawLine(color, Offset(8.5f, 21f), Offset(15.5f, 21f), weight, StrokeCap.Round)
                }

                Sky.RAIN -> {
                    raisedCloud(shapes, color, line)
                    for (x in listOf(8.8f, 12.8f, 16.8f)) {
                        drawLine(color, Offset(x, 17.8f), Offset(x - 1.2f, 21f), weight, StrokeCap.Round)
                    }
                }

                Sky.SNOW -> {
                    raisedCloud(shapes, color, line)
                    for ((x, y) in listOf(8.4f to 18.4f, 12.4f to 20.6f, 16.4f to 18.4f)) {
                        drawCircle(color, weight * 0.75f, Offset(x, y))
                    }
                }

                Sky.THUNDER -> {
                    raisedCloud(shapes, color, line)
                    drawPath(shapes.bolt, color, style = line)
                }
            }
        }
    }
}

private fun DrawScope.raisedCloud(shapes: SkyShapes, color: Color, line: Stroke) {
    drawContext.canvas.save()
    drawContext.canvas.translate(0f, -2.8f)
    drawPath(shapes.cloud, color, style = line)
    drawContext.canvas.restore()
}

private fun DrawScope.sun(color: Color, line: Stroke, center: Offset, size: Float, hideBehindCloud: Boolean = false) {
    if (hideBehindCloud) {
        drawArc(color, 120f, 215f, false, center - Offset(4.4f, 4.4f) * size, Size(8.8f, 8.8f) * size, style = line)
    } else {
        drawCircle(color, 4.2f * size, center, style = line)
    }
    repeat(8) { index ->
        // Rays that would cross the cloud are left out.
        if (hideBehindCloud && index in 0..2) return@repeat
        val angle = index * PI.toFloat() / 4
        val direction = Offset(cos(angle), sin(angle))
        drawLine(color, center + direction * (7.3f * size), center + direction * (9.6f * size), line.width, StrokeCap.Round)
    }
}
