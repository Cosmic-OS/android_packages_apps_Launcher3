package app.cosmic.ui

import app.cosmic.glass.glass
import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicSheet
import app.cosmic.core.LocalSkin
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.compat.AccessibilityManagerCompat
import com.android.launcher3.popup.WorkspaceLongPressOptions
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** What holding an empty spot opens: a few choices around the finger, or the same as a list. */
object HomeMenu {
    const val RING = "ring"
    const val LIST = "list"

    class Entry(val icon: String, val name: Int, val note: Int, val open: () -> Unit)

    /** [x] and [y] are where the finger is, in the launcher's window. */
    fun show(launcher: QuickstepLauncher, x: Float, y: Float) {
        val prefs = CosmicPrefs.getInstance(launcher)
        val asList = prefs.homeMenuStyle.firstCached() == LIST || AccessibilityManagerCompat.isAccessibilityEnabled(launcher) &&
            launcher.getSystemService(android.view.accessibility.AccessibilityManager::class.java).isTouchExplorationEnabled
        val entries = entries(launcher)
        launcher.cosmicHome.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        CosmicOverlay.show(launcher, "menu") { overlay, shown ->
            val pick = { entry: Entry ->
                overlay.close(true)
                entry.open()
            }
            Box(
                Modifier.fillMaxSize().drawBehind { drawRect(Color(0xFF040508), alpha = (shown() * 0.86f).coerceIn(0f, 1f)) }
                    .pointerInput(Unit) { detectTapGestures { overlay.close(true) } },
            )
            if (asList) MenuList(entries, y, shown, pick) else MenuRing(entries, Offset(x, y), shown, { overlay.close(true) }, pick)
        }
    }

    private fun entries(launcher: QuickstepLauncher): List<Entry> {
        val home = launcher.cosmicHome
        val open = { sheet: CosmicSheet -> home.env.sheet = sheet }
        val editing = listOf(
            Entry("widget", R.string.cosmic_menu_widgets, R.string.cosmic_menu_widgets_note) { WorkspaceLongPressOptions.openWidgetPicker(launcher) },
            Entry("grid", R.string.cosmic_menu_apps, R.string.cosmic_menu_apps_note) { AppPicker.showAdd(launcher) },
            Entry("pages", R.string.cosmic_menu_pages, R.string.cosmic_menu_pages_note) { PagesOverview.show(launcher) },
        )
        return (if (home.edits.isLocked) emptyList() else editing) + listOf(
            Entry("star", R.string.cosmic_menu_icons, R.string.cosmic_menu_icons_note) { open(CosmicSheet.Customise(CosmicSheet.Customise.ICONS)) },
            Entry("world", R.string.cosmic_themes, R.string.cosmic_menu_themes_note) { ThemeRing.show(launcher) },
            Entry("tune", R.string.cosmic_customise, R.string.cosmic_menu_customise_note) { open(CosmicSheet.Customise()) },
        )
    }

    /** What the list has room for besides. */
    private fun extras(launcher: QuickstepLauncher): List<Entry> {
        val prefs = CosmicPrefs.getInstance(launcher)
        val locked = launcher.cosmicHome.edits.isLocked
        return listOf(
            Entry("key", if (locked) R.string.cosmic_home_unlock else R.string.cosmic_home_lock, 0) {
                prefs.lockHomeScreen.setBlocking(!locked)
            },
            Entry("grid", R.string.all_apps_button_label, 0) { launcher.stateManager.goToState(LauncherState.ALL_APPS) },
            Entry("screen", R.string.cosmic_system_settings, 0) {
                launcher.cosmicHome.env.open(Intent(android.provider.Settings.ACTION_SETTINGS))
            },
        )
    }

    @Composable
    private fun BoxScope.MenuList(entries: List<Entry>, y: Float, shown: () -> Float, pick: (Entry) -> Unit) {
        val colors = LocalSheet.current
        val launcher = app.cosmic.core.LocalCosmic.current.launcher
        val all = remember { entries + extras(launcher) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val tall = 50.dp * all.size + 16.dp
            val finger = with(androidx.compose.ui.platform.LocalDensity.current) { y.toDp() }
            val top = (finger - 190.dp).coerceIn(60.dp, (maxHeight - tall - 60.dp).coerceAtLeast(60.dp))
            Column(
                Modifier.align(Alignment.TopCenter).offset(y = top)
                    .graphicsLayer {
                        alpha = shown().coerceIn(0f, 1f)
                        translationY = (1 - shown()) * 40.dp.toPx()
                    }
                    .width(256.dp).clip(RoundedCornerShape(26.dp)).background(colors.sheet).padding(8.dp),
            ) {
                all.forEach { entry ->
                    Row(
                        Modifier.pressable(0.98f) { pick(entry) }.fillMaxWidth().height(50.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Drawn(entry.icon, 20.dp, colors.ink)
                        Label(stringResource(entry.name), 16.sp, colors.ink, Modifier.padding(start = 16.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun MenuRing(entries: List<Entry>, at: Offset, shown: () -> Float, close: () -> Unit, pick: (Entry) -> Unit) {
        val count = entries.size
        val colors = LocalSheet.current
        val dark = LocalSkin.current.palette.dark
        val scope = rememberCoroutineScope()
        val view = LocalView.current
        val turn = remember { Animatable(entries.indexOfFirst { it.icon == "tune" }.coerceAtLeast(0).toFloat()) }
        val front by remember { derivedStateOf { Math.floorMod(turn.value.roundToInt(), count) } }
        LaunchedEffect(Unit) {
            snapshotFlow { front }.distinctUntilChanged().drop(1)
                .collect { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val radius = with(density) { RADIUS.toPx() }
            val hub = with(density) {
                Offset(
                    at.x.coerceIn(154.dp.toPx(), (maxWidth - 154.dp).coerceAtLeast(154.dp).toPx()),
                    at.y.coerceIn(206.dp.toPx(), (maxHeight - 220.dp).coerceAtLeast(206.dp).toPx()),
                )
            }
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color.White, radius * shown(), hub, alpha = 0.24f * shown().coerceIn(0f, 1f), style = Stroke(1.dp.toPx()))
            }
            // One place takes every touch: the buttons move under the finger while the ring turns.
            Box(
                Modifier.fillMaxSize().pointerInput(count, hub) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        var point = down.position
                        var speed = 0f
                        var moved = false
                        var at = turn.value
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            val next = change.position
                            if (!moved && (next - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                            if (moved) {
                                val by = -between(point - hub, next - hub) * count / (2 * PI).toFloat()
                                val time = (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1)
                                speed = speed * 0.6f + by / time * 0.4f
                                at += by
                                val to = at
                                scope.launch { turn.snapTo(to) }
                                point = next
                            }
                            change.consume()
                            if (!change.pressed) break
                        }
                        if (moved) {
                            val rest = (at + speed * 160).roundToInt().toFloat()
                            scope.launch { turn.animateTo(rest, Springs.spatial(), initialVelocity = speed * 1000) }
                            return@awaitEachGesture
                        }
                        val touched = entries.indices.firstOrNull { index ->
                            (point - spotOf(hub, radius, turn.value, index, count)).getDistance() < 38.dp.toPx()
                        }
                        when {
                            touched != null -> pick(entries[touched])
                            (point - hub).getDistance() < 60.dp.toPx() -> pick(entries[front])
                            (point - hub).getDistance() > radius * 1.5f -> close()
                        }
                    }
                },
            )
            Box(
                Modifier.offset { IntOffset((hub.x - 60.dp.toPx()).roundToInt(), (hub.y - 48.dp.toPx()).roundToInt()) }
                    .size(120.dp, 96.dp).graphicsLayer { alpha = shown().coerceIn(0f, 1f) },
                Alignment.Center,
            ) { Label(stringResource(entries[front].note), 16.sp, Color(0xFFD5D8DE), maxLines = 3, align = TextAlign.Center) }
            entries.forEachIndexed { index, entry ->
                val name = stringResource(entry.name)
                val note = stringResource(entry.note)
                val nearness = { (1f - abs(awayFrom(turn.value, index, count))).coerceIn(0f, 1f) }
                Box(
                    Modifier
                        .graphicsLayer {
                            val m = shown()
                            val spot = spotOf(hub, radius * m, turn.value, index, count, wound = (1 - m) * 1.9f)
                            translationX = spot.x - 28.dp.toPx()
                            translationY = spot.y - 28.dp.toPx()
                            alpha = m.coerceIn(0f, 1f)
                            scaleX = 0.94f + 0.14f * nearness()
                            scaleY = scaleX
                        }
                        .size(56.dp)
                        .clearAndSetSemantics {
                            contentDescription = "$name. $note"
                            role = Role.Button
                            onClick { pick(entry).let { true } }
                        },
                ) {
                    val rest = if (dark) lerp(colors.sheet, colors.ink, 0.12f).copy(alpha = 1f) else Color.White
                    Box(
                        Modifier.fillMaxSize().glass(28.dp, colors.sheet, plain = rest).drawBehind {
                            drawCircle(colors.accent, alpha = 0.86f * nearness())
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Drawn(entry.icon, 23.dp, if (index == front) colors.onAccent else if (dark) colors.ink else Color(0xFF1D2A34))
                    }
                    Label(
                        name, 13.5.sp, Color.White,
                        Modifier.align(Alignment.BottomCenter).offset(y = 22.dp).wrapContentWidth(unbounded = true),
                    )
                }
            }
        }
    }

    private val RADIUS = 122.dp
}

/** How many places [index] is from the front, the shorter way round. */
private fun awayFrom(turn: Float, index: Int, count: Int): Float {
    val away = (index - turn).mod(count.toFloat())
    return if (away > count / 2f) away - count else away
}

private fun spotOf(hub: Offset, radius: Float, turn: Float, index: Int, count: Int, wound: Float = 0f): Offset {
    val angle = awayFrom(turn, index, count) / count * 2 * PI - PI / 2 - wound
    return hub + Offset((cos(angle) * radius).toFloat(), (sin(angle) * radius).toFloat())
}

/** The angle from one direction to another, the shorter way round. */
private fun between(from: Offset, to: Offset): Float {
    val angle = atan2(to.y, to.x) - atan2(from.y, from.x)
    val whole = (2 * PI).toFloat()
    return if (angle > PI) angle - whole else if (angle < -PI) angle + whole else angle
}
