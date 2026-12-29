package app.cosmic.ui

import app.cosmic.sky.stars
import app.cosmic.sky.minuteLight
import app.cosmic.sky.globe
import app.cosmic.sky.Light
import androidx.compose.runtime.mutableFloatStateOf
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.cosmic.core.CosmicTheme
import app.cosmic.core.CosmicThemes
import app.cosmic.core.Globe
import app.cosmic.core.LocalCosmic
import app.cosmic.home.Travel
import app.cosmic.motion.Ring
import app.cosmic.motion.Spring
import app.cosmic.motion.TurnSpeed
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** From 0 to 1 with soft ends, as [x] goes from [from] to [to]. */
fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** All themes as worlds on one ring. Turn it, then travel to the one in front. */
object ThemeRing {
    private const val NAME = "themes"

    fun show(launcher: QuickstepLauncher) {
        CosmicOverlay.show(launcher, NAME) { overlay, shown -> Worlds(launcher, overlay, shown) }
    }

    /** Where a world is on the ring, on a screen 390 wide, and how near it is, from 0 to 1. */
    class Spot(val x: Float, val y: Float, val near: Float) {
        val size: Float get() = lerp(11f, 98f, near.pow(4))
    }

    fun spot(away: Float, count: Int): Spot {
        val angle = away / count * 2 * PI.toFloat()
        val near = (cos(angle) + 1) / 2
        return Spot(195 + sin(angle) * 176, 258 + cos(angle) * 72, near)
    }

    /** Some worlds take more room than their globe. */
    fun share(globe: Globe) = when {
        globe.kind == Globe.Kind.HOLE -> 0.46f
        globe.kind == Globe.Kind.ECLIPSE -> 0.8f
        globe.ring != null && globe.kind == Globe.Kind.BANDS -> 0.64f
        else -> 1f
    }

    /**
     * One world filling the screen at [far] 0, all of them on their ring at 1. [shown] lets them grow out of
     * the dark, and [lower] moves the ring down, in the units of a screen 390 wide.
     */
    fun DrawScope.worlds(themes: List<CosmicTheme>, ring: Ring, far: Float, scale: Float, time: Float, shown: Float = 1f, lower: Float = 0f) {
        val dark = smooth(0.08f, 0.6f, far)
        drawRect(Brush.verticalGradient(listOf(Color(0xFF05060A), Color(0xFF0A0C14))), alpha = dark)
        stars(smooth(0.2f, 0.8f, far), lerp(1.6f, 1f, far), ring.x * 0.5f)
        val unit = scale * density
        val side = (size.width - 390 * unit) / 2
        val open = smooth(0f, 1f, far)
        themes.indices.sortedBy { spot(ring.away(it), themes.size).near }.forEach { i ->
            val spot = spot(ring.away(i), themes.size)
            val mine = i == ring.front
            val radius = (if (mine) lerp(430f, spot.size, open) else spot.size * lerp(2.4f, 1f, open)) * share(themes[i].globe) * lerp(0.6f, 1f, shown)
            val spread = lerp(if (mine) 1f else 2.6f, 1f, open)
            val centre = Offset(195 + (spot.x - 195) * spread, lerp(if (mine) 422f else 100f, spot.y + lower, open))
            globe(
                themes[i].globe, Offset(side + centre.x * unit, centre.y * unit), radius * unit,
                shown * smooth(if (mine) 0.12f else 0.35f, if (mine) 0.7f else 1f, far) * lerp(0.45f, 1f, spot.near),
                spin = time * 0.22f + i, light = if (themes[i].globe.kind == Globe.Kind.ECLIPSE) minuteLight() else themes[i].globe.light ?: Light(-0.6f, -0.45f, 0.65f),
            )
        }
    }

    /** Dragging turns the ring, a tap brings a world to the front or enters the one that is there. */
    fun Modifier.turnsWorlds(
        ring: Ring,
        themes: List<CosmicTheme>,
        scale: Float,
        lower: Float,
        enabled: () -> Boolean,
        moved: () -> Unit,
        enter: () -> Unit,
    ) = pointerInput(ring) {
        awaitEachGesture {
            val down = awaitFirstDown()
            if (!enabled()) return@awaitEachGesture
            val speed = TurnSpeed().apply { start(down.uptimeMillis) }
            var dragged = false
            while (true) {
                val change = awaitPointerEvent().changes.first()
                val by = change.position.x - change.previousPosition.x
                if (!dragged && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    dragged = true
                    ring.held = true
                    moved()
                }
                if (dragged) {
                    val turn = -by / density / scale / 150f
                    ring.drag(turn)
                    speed.add(turn, change.uptimeMillis)
                    change.consume()
                }
                if (change.pressed) continue
                if (dragged) {
                    ring.release(speed.end(change.uptimeMillis))
                } else {
                    val side = (size.width / density - 390 * scale) / 2
                    val at = Offset((down.position.x / density - side) / scale, down.position.y / density / scale)
                    themes.indices.filter { i ->
                        val spot = spot(ring.away(i), themes.size)
                        (at - Offset(spot.x, spot.y + lower)).getDistance() < max(30f, spot.size)
                    }.maxByOrNull { spot(ring.away(it), themes.size).near }?.let { if (it == ring.front) enter() else ring.bring(it) }
                }
                moved()
                break
            }
        }
    }

    @Composable
    private fun BoxScope.Worlds(launcher: QuickstepLauncher, overlay: CosmicOverlay, shown: () -> Float) {
        val store = LocalCosmic.current.store
        val themes = CosmicThemes.all
        val home = remember { themes.indexOfFirst { it.id == store.state.value.themeId }.coerceAtLeast(0) }
        val ring = remember { Ring(themes.size, home.toFloat()) }
        // 1 is far enough to see them all, 0 is standing in one.
        val far = remember { Spring(0f, 60f, 0.95f).apply { go(1f) } }
        var frame by remember { mutableIntStateOf(0) }
        var time by remember { mutableFloatStateOf(0f) }
        var moving by remember { mutableIntStateOf(0) }
        var front by remember { mutableIntStateOf(home) }
        var leaving by remember { mutableStateOf(false) }
        remember {
            ring.click = {
                front = it
                launcher.dragLayer.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }

        LaunchedEffect(moving) {
            var last = withFrameNanos { it }
            var waited = 0f
            // The worlds go on turning for a while after the last touch.
            var energy = 1f
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                // The new home is loaded behind the world that is coming nearer.
                val loading = leaving && waited < 4f && (launcher.isWorkspaceLoading || !launcher.model.isModelLoaded())
                if (loading) waited += dt
                val turning = ring.step(dt)
                val going = if (loading && far.x < 0.42f) true else far.step(dt)
                frame++
                time += dt * energy
                energy *= 1 - dt * 0.3f
                if (leaving && far.x < 0.02f) {
                    overlay.close(false)
                    return@LaunchedEffect
                }
                if (!turning && !going && energy < 0.05f) return@LaunchedEffect
            }
        }

        fun enter() {
            if (leaving) return
            leaving = true
            Travel.to(launcher, themes[ring.front])
            far.go(0f)
            moving++
        }

        fun back() {
            if (leaving) return
            leaving = true
            ring.bring(home)
            far.go(0f)
            moving++
        }
        overlay.onBack = {
            back()
            true
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val scale = minOf(maxWidth / 390.dp, maxHeight / 844.dp)
            Canvas(
                Modifier.fillMaxSize().graphicsLayer { alpha = if (leaving) 1f else shown().coerceIn(0f, 1f) }
                    .turnsWorlds(ring, themes, scale, 0f, { !leaving }, { moving++ }, ::enter),
            ) {
                frame
                worlds(themes, ring, far.x.coerceIn(0f, 1.1f), scale, time)
            }
            val theme = themes[front]
            val font = remember(theme) { store.skinOf(theme) }
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 470.dp * scale).padding(horizontal = 28.dp).widthIn(max = 460.dp).fillMaxWidth()
                    .graphicsLayer {
                        frame
                        alpha = smooth(0.6f, 1f, far.x)
                    }
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(launcher.getString(R.string.cosmic_next_theme)) {
                                ring.bring((front + 1) % themes.size)
                                moving++
                                true
                            },
                            CustomAccessibilityAction(launcher.getString(R.string.cosmic_previous_theme)) {
                                ring.bring((front + themes.size - 1) % themes.size)
                                moving++
                                true
                            },
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label(
                    stringResource(theme.nameRes), 58.sp, Color.White, Modifier.shrinkToFit(), font.display.family, theme.nameWeight, tracking = 0.sp,
                )
                Label(
                    stringResource(theme.descriptionRes), 15.5.sp, Color(0xFFC9C9CF),
                    Modifier.padding(top = 10.dp, bottom = 16.dp).heightIn(min = 62.dp), maxLines = 6, align = TextAlign.Center,
                )
                Row(Modifier.padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    theme.palettes.forEach { Box(Modifier.size(18.dp).clip(CircleShape).background(it.accent)) }
                }
                Box(
                    Modifier.pressable { if (front == home) back() else enter() }.height(50.dp).clip(CircleShape).background(Color.White)
                        .padding(horizontal = 30.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val name = stringResource(theme.nameRes)
                    Label(
                        stringResource(if (front == home) R.string.cosmic_back_to else R.string.cosmic_travel_to, name),
                        16.sp, Color(0xFF111111), weight = FontWeight.Medium,
                    )
                }
                Box(Modifier.navigationBarsPadding())
            }
        }
    }
}
