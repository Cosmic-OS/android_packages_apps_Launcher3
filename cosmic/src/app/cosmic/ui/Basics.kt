package app.cosmic.ui

import java.util.Date
import java.time.ZoneId
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.cosmic.core.Jost
import app.cosmic.base.rememberDrawablePainter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The font of ordinary text. Cosmic's own menus keep the default, whatever font a theme is set to. */
val LocalFont = compositionLocalOf { Jost }

/** Behind text that stands on a picture, whose bright parts would otherwise swallow it. */
val LocalTextShadow = compositionLocalOf<Shadow?> { null }

val PictureShadow = Shadow(Color.Black.copy(alpha = 0.38f), Offset(0f, 1f), blurRadius = 9f)

/** Text with no Material theming, so a theme fully decides how it looks. */
@Composable
fun Label(
    text: String,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    font: FontFamily = LocalFont.current,
    weight: FontWeight = FontWeight.Normal,
    tracking: TextUnit = 0.02.em,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Unspecified,
    struck: Boolean = false,
    /** Of the font, as CSS writes them: "lnum" for figures that stand on the line. */
    features: String? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    /**
     * Whether [lineHeight], in em, also holds for the first and last line, which otherwise keep the room their font
     * asks for. [maxLines] must be how many there are.
     */
    snug: Boolean = false,
) {
    BasicText(
        text = text,
        modifier = if (snug) modifier.cutTo(size * lineHeight.value * maxLines) else modifier,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontFamily = font,
            fontWeight = weight,
            letterSpacing = tracking,
            textAlign = align,
            textDecoration = if (struck) TextDecoration.LineThrough else null,
            shadow = LocalTextShadow.current,
            fontFeatureSettings = features,
            lineHeight = lineHeight,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Makes text this tall, taking the difference from above and below. */
private fun Modifier.cutTo(height: TextUnit): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val wanted = height.toPx().roundToInt()
    layout(placeable.width, wanted) { placeable.place(0, (wanted - placeable.height) / 2) }
}

/**
 * A tap with a soft spring. It never takes long presses: on the home screen those belong to the
 * launcher, which uses them to pick a widget up.
 */
fun Modifier.pressable(scale: Float = 0.96f, role: Role = Role.Button, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val current by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
        label = "press",
    )
    graphicsLayer {
        scaleX = current
        scaleY = current
    }.clickable(source, indication = null, role = role, onClick = onClick)
}

@Composable
fun IconTap(icon: ImageVector, description: String, tint: Color, size: Dp, target: Dp = 36.dp, onClick: () -> Unit) {
    Box(Modifier.pressable(0.88f, onClick = onClick).size(target), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(size), tint = tint)
    }
}

/** Lets content be as big as it likes, then scales it down if that is more than the space it has. */
fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    var fit = 1f
    if (constraints.hasBoundedWidth) fit = min(fit, constraints.maxWidth / placeable.width.coerceAtLeast(1).toFloat())
    if (constraints.hasBoundedHeight) fit = min(fit, constraints.maxHeight / placeable.height.coerceAtLeast(1).toFloat())
    layout((placeable.width * fit).roundToInt(), (placeable.height * fit).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            scaleX = fit
            scaleY = fit
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** Pulls an element up over the one above it, for display fonts with tall line boxes. */
fun Modifier.overlapTop(amount: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = amount.roundToPx()
    layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) { placeable.place(0, -shift) }
}

/** The current minute. */
@Composable
fun rememberNow(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        value = LocalDateTime.now()
        delay(60_000L - System.currentTimeMillis() % 60_000L + 20)
    }
}

@Composable
fun rememberTimeFormat(padHour: Boolean): DateTimeFormatter {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    return remember(is24Hour, padHour) {
        val hour = when {
            is24Hour -> if (padHour) "HH" else "H"
            else -> if (padHour) "hh" else "h"
        }
        DateTimeFormatter.ofPattern("$hour:mm", Locale.getDefault())
    }
}

/** As the phone writes times, with the half of the day where that is used. */
@Composable
fun clockTime(time: LocalDateTime): String =
    DateFormat.getTimeFormat(LocalContext.current).format(Date.from(time.atZone(ZoneId.systemDefault()).toInstant()))

/** Any drawable as an icon. Search engines' come in formats painterResource can't read. */
@Composable
fun anyIcon(@DrawableRes id: Int): Painter {
    val context = LocalContext.current
    return rememberDrawablePainter(remember(id) { context.getDrawable(id) })
}
