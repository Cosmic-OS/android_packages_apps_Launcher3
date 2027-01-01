package app.cosmic.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.unit.sp
import app.cosmic.base.rememberDrawablePainter
import app.cosmic.core.Jost
import app.cosmic.core.LocalSkin
import app.cosmic.core.Skin
import app.cosmic.lock.ClockPainter
import app.cosmic.lock.LockLook
import app.cosmic.lock.LockScenes
import app.cosmic.lock.Moment
import app.cosmic.lock.rememberMoment
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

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
fun Modifier.pressable(scale: Float = 0.96f, role: Role = Role.Button, touch: MutableInteractionSource? = null, onClick: () -> Unit): Modifier = composed {
    val source = touch ?: remember { MutableInteractionSource() }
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
fun rememberNow(): State<LocalDateTime> {
    val context = LocalContext.current
    val now = remember { mutableStateOf(LocalDateTime.now()) }
    // The system tells when a minute is over. A timer of our own would stand still while the phone sleeps.
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                now.value = LocalDateTime.now()
            }
        }
        val filter = IntentFilter(Intent.ACTION_TIME_TICK)
        filter.addAction(Intent.ACTION_TIME_CHANGED)
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED)
        context.registerReceiver(receiver, filter)
        now.value = LocalDateTime.now()
        onDispose { context.unregisterReceiver(receiver) }
    }
    return now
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

/** The clock of the lock screen as this home wears it: in the colours and over the picture that somebody has chosen. */
private fun clockOf(skin: Skin): LockLook.Clock {
    val clock = LockScenes.ofWorld(skin.theme.id).look.clock
    val own = skin.palette.accent == skin.theme.palettes.first().accent
    val ink = skin.look.ink ?: clock.hours
    return clock.copy(
        hours = ink,
        minutes = if (clock.minutes == clock.hours) ink else if (own) clock.minutes else skin.palette.accent.toArgb(),
        dateColour = skin.look.ink ?: clock.dateColour,
        shadow = if (skin.overPicture) 0.3f else clock.shadow,
    )
}

/**
 * The time in the numerals of the lock screen, [wide] dp from one side to the other. [change] sets them differently, and
 * lines such as the date stand beside them without taking room. A font that somebody has chosen for the clock is used instead.
 */
@Composable
fun Numerals(wide: Float, modifier: Modifier = Modifier, change: (LockLook.Clock) -> LockLook.Clock = { it.copy(dateAt = LockLook.Place.NONE, fade = 0f) }) {
    val skin = LocalSkin.current
    val context = LocalContext.current
    if (skin.look.displayFont != null) {
        val now by rememberNow()
        Label(
            now.format(rememberTimeFormat(padHour = false)), (wide * 0.4f).sp, skin.palette.ink, modifier.widthIn(max = wide.dp).shrinkToFit(), skin.display.family,
            tracking = 0.sp, lineHeight = 1.em, snug = true,
        )
        return
    }
    val clock = remember(skin, wide) { change(clockOf(skin)).copy(x = 0.5f, y = 0.5f, size = wide / 390f) }
    val moment by rememberMoment(clock)
    val painter = remember { ClockPainter(context) }
    val inks = ClockPainter.Inks(skin.palette.ink.toArgb(), skin.palette.accent.toArgb())
    var before by remember { mutableStateOf<Moment?>(null) }
    var shown by remember { mutableStateOf(moment) }
    val turned = remember { Animatable(1f) }
    LaunchedEffect(moment) {
        if (moment == shown) return@LaunchedEffect
        before = shown
        shown = moment
        turned.snapTo(0f)
        turned.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        before = null
    }
    val spoken = "${moment.hours}:${moment.minutes}, ${moment.date}"
    fun box(unit: Float) = painter.bounds(clock.copy(dateAt = LockLook.Place.NONE, words = ""), moment, 390 * unit, 1688 * unit)
    Canvas(
        modifier.layout { measurable, room ->
            val unit = 1.dp.toPx()
            val box = box(unit)
            // In less room than it wants it is smaller.
            val by = minOf(1f, room.maxWidth / box.width(), room.maxHeight / box.height())
            val placed = measurable.measure(Constraints.fixed((box.width() * by).roundToInt(), (box.height() * by).roundToInt()))
            layout(placed.width, placed.height) { placed.place(0, 0) }
        }.semantics { contentDescription = spoken },
    ) {
        val unit = 1.dp.toPx()
        val box = box(unit)
        val by = size.width / box.width()
        withTransform({
            scale(by, by, Offset.Zero)
            translate(-box.left, -box.top)
        }) { drawIntoCanvas { painter.draw(it.nativeCanvas, clock, shown, inks, 390 * unit, 1688 * unit, before = before, turned = turned.value) } }
    }
}

/**
 * The clock of the lock screen in the very place it has there, so that it stays where it is while the phone is unlocked.
 * [up] moves it, as a share of the screen's height, and [fade] is how much of it sinks into the picture, if not as much.
 */
@Composable
fun SceneClock(up: Float = 0f, size: Float = 1f, fade: Float = 1f) {
    val skin = LocalSkin.current
    val clock = LockScenes.ofWorld(skin.theme.id).look.clock
    // A dock at the side takes room from it.
    val rail = skin.dock.railWidth
    Box(
        Modifier.fillMaxSize().layout { measurable, room ->
            val taken = rail.dp.roundToPx()
            val left = if (skin.dock.left) taken else 0
            val placed = measurable.measure(Constraints(maxWidth = room.maxWidth - taken - if (taken > 0) 40.dp.roundToPx() else 0, maxHeight = room.maxHeight))
            layout(room.maxWidth, room.maxHeight) {
                placed.place((left + (room.maxWidth - taken) * clock.x - placed.width / 2f).roundToInt(), (room.maxHeight * (clock.y - up) - placed.height / 2f).roundToInt())
            }
        },
    ) { Numerals(390 * clock.size * size * minOf(skin.clockScale, 1.1f)) { it.copy(fade = minOf(it.fade, fade)) } }
}
