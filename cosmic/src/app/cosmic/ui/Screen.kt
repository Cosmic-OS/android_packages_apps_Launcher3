package app.cosmic.ui

import kotlin.math.abs
import app.cosmic.core.Column
import com.android.launcher3.R
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clipToBounds
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import app.cosmic.core.LocalCosmic
import app.cosmic.motion.Ring
import app.cosmic.motion.TurnSpeed
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt

/** The screen, where on it the page's room for icons begins, and what of it is the world's, in pixels. */
data class ScreenPlace(
    val width: Int,
    val height: Int,
    val page: IntOffset,
    val column: Column = Column.of(width.toFloat(), height.toFloat()),
)

val LocalScreen = compositionLocalOf { ScreenPlace(0, 0, IntOffset.Zero) }

/**
 * What a theme draws to go with its sky. Like the sky it is meant for a screen of 390 by 844: one dp in here
 * is a 390th of the real width, and heights on the screen keep their share of it.
 */
@Composable
fun OnScreen(content: @Composable BoxScope.() -> Unit) {
    val screen = LocalScreen.current
    if (screen.width == 0) return
    val wide = screen.column.width.roundToInt()
    val density = Density(wide / 390f, LocalDensity.current.fontScale.coerceIn(0.85f, 1.15f))
    CompositionLocalProvider(LocalDensity provides density) {
        Layout({ Box(if (wide < screen.width) Modifier else Modifier.clipToBounds(), content = content) }) { measurables, page ->
            val placed = measurables.map { it.measure(Constraints.fixed(wide, screen.height)) }
            layout(page.maxWidth, page.maxHeight) { placed.forEach { it.place(screen.column.left.roundToInt() - screen.page.x, -screen.page.y) } }
        }
    }
}

/** Puts something at [x] and [y] of the screen of 390 by 844. Without a size it takes what it needs. */
fun Modifier.at(x: Float, y: Float, width: Float? = null, height: Float? = null): Modifier = layout { measurable, screen ->
    val unit = screen.maxWidth / 390f
    val limits = Constraints(
        minWidth = width?.let { (it * unit).roundToInt() } ?: 0,
        maxWidth = width?.let { (it * unit).roundToInt() } ?: Constraints.Infinity,
        minHeight = height?.let { (it * unit).roundToInt() } ?: 0,
        maxHeight = height?.let { (it * unit).roundToInt() } ?: Constraints.Infinity,
    )
    val placed = measurable.measure(limits)
    layout(screen.maxWidth, screen.maxHeight) { placed.place((x * unit).roundToInt(), (y / 844f * screen.maxHeight).roundToInt()) }
}

/**
 * Lets a finger turn [ring]. [stops] says by how many, from the finger's last place to its next, in a space of
 * the given size. A tap goes on to whatever is underneath, and what is [upright] leaves a finger that goes sideways to the
 * pages.
 */
fun Modifier.turns(ring: Ring, upright: Boolean = false, stops: (from: Offset, to: Offset, size: Size) -> Float): Modifier = composed {
    val view = LocalView.current
    val sky = LocalCosmic.current.sky
    pointerInput(ring) {
        val speed = TurnSpeed()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Neither the pages nor the drawer may take this finger.
            view.parent?.requestDisallowInterceptTouchEvent(true)
            var last = down.position
            var moved = 0f
            speed.start(down.uptimeMillis)
            val room = Size(size.width.toFloat(), size.height.toFloat())
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (ring.held) {
                        change.consume()
                        ring.release(speed.end(change.uptimeMillis))
                        sky.poke()
                    }
                    break
                }
                val by = stops(last, change.position, room)
                val far = change.position - down.position
                if (upright && !ring.held && far.getDistance() > viewConfiguration.touchSlop && abs(far.x) > abs(far.y)) {
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    break
                }
                moved += (change.position - last).getDistance()
                last = change.position
                if (moved > viewConfiguration.touchSlop) ring.held = true
                if (ring.held) {
                    change.consume()
                    speed.add(by, change.uptimeMillis)
                    ring.drag(by)
                    sky.turned(by)
                }
            }
            if (ring.held) {
                ring.release(0f)
                sky.poke()
            }
        }
    }
}

/** Says what something that is turned by finger is and where it stands, and lets TalkBack turn it. */
@Composable
fun Modifier.steps(name: String, state: String, step: (Int) -> Unit): Modifier {
    val next = stringResource(R.string.cosmic_step_next)
    val back = stringResource(R.string.cosmic_step_back)
    fun by(stops: Int) = { step(stops).let { true } }
    return semantics {
        contentDescription = name
        stateDescription = state
        customActions = listOf(CustomAccessibilityAction(next, by(1)), CustomAccessibilityAction(back, by(-1)))
    }
}

/** For [turns]: round a centre, given as shares of the space, with [count] stops to a full turn. */
fun dial(x: Float, y: Float, count: Float) = { from: Offset, to: Offset, size: Size ->
    -turnAround(Offset(size.width * x, size.height * y), from, to) * count / (2 * PI.toFloat())
}

/** The angle at [centre] from one point to another, the short way. */
fun turnAround(centre: Offset, from: Offset, to: Offset): Float {
    val full = 2 * PI.toFloat()
    val by = atan2(to.y - centre.y, to.x - centre.x) - atan2(from.y - centre.y, from.x - centre.x)
    return if (by > full / 2) by - full else if (by < -full / 2) by + full else by
}

/** One light click, as for each stop of a ring. */
fun View.click() {
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}
