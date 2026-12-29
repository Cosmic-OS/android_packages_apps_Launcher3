package app.cosmic.home

import app.cosmic.core.DockStyle
import android.graphics.Rect
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.ui.AppPicker
import app.cosmic.ui.CosmicOverlay
import app.cosmic.ui.Drawn
import app.cosmic.ui.IconSheet
import app.cosmic.ui.Label
import app.cosmic.ui.LocalSheet
import app.cosmic.ui.OverlayChoice
import app.cosmic.ui.pressable
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.launcher
import com.android.launcher3.BubbleTextView
import com.android.launcher3.DropTarget
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.touch.ItemLongClickListener
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Editing the dock, which holding anything in it starts: a minus on each icon, a plus where there is
 * room, and icons that move as soon as they are dragged.
 */
object DockEditor {
    private const val NAME = "dock"

    /** One of the dock's places, in the launcher's window. [icon] is null when nothing of the person's is there. */
    private class Slot(val rank: Int, val cell: Rect, val badge: Offset, val icon: View?) {
        val info get() = icon?.tag as? ItemInfo
    }

    private fun launcherOf(view: View) = runCatching { view.context.launcher }.getOrNull() as QuickstepLauncher?

    /** Whether holding [view] is about the dock. */
    @JvmStatic
    fun takesHold(view: View): Boolean {
        val container = (view.tag as? ItemInfo)?.container ?: return false
        if (container != Favorites.CONTAINER_HOTSEAT && container != Favorites.CONTAINER_HOTSEAT_PREDICTION) return false
        val launcher = launcherOf(view) ?: return false
        return launcher.isInState(LauncherState.NORMAL) && !launcher.cosmicHome.edits.isLocked
    }

    /** Starts editing. The icon that is held comes along if the finger moves, and stays if it lets go. */
    @JvmStatic
    fun hold(view: View): DragOptions.PreDragCondition {
        val launcher = launcherOf(view)!!
        launcher.hotseat.dock?.letGo()
        open(launcher)
        val threshold = view.resources.getDimensionPixelSize(R.dimen.deep_shortcuts_start_drag_threshold)
        return object : DragOptions.PreDragCondition {
            override fun shouldStartDrag(distanceDragged: Double) = distanceDragged > threshold

            override fun onPreDragStart(dragObject: DropTarget.DragObject, options: DragOptions) {
                view.setIconShown(false)
                view.visibility = View.VISIBLE
            }

            override fun onPreDragEnd(dragObject: DropTarget.DragObject, dragStarted: Boolean) {
                view.setIconShown(true)
                view.visibility = if (dragStarted) View.INVISIBLE else View.VISIBLE
            }
        }
    }

    private fun View.setIconShown(shown: Boolean) = when (this) {
        is BubbleTextView -> setIconVisible(shown)
        is FolderIcon -> setIconVisible(shown)
        else -> Unit
    }

    /** Puts the badges away while something is carried. */
    fun close(launcher: QuickstepLauncher) {
        val edits = launcher.cosmicHome.edits
        val editing = edits.editingDock
        CosmicOverlay.find(launcher, NAME)?.close(false)
        edits.editingDock = editing
    }

    fun finish(launcher: QuickstepLauncher) {
        launcher.cosmicHome.edits.editingDock = false
        CosmicOverlay.find(launcher, NAME)?.close(false)
    }

    /** Back to editing, once what was carried has landed. */
    fun reopen(launcher: QuickstepLauncher) = launcher.whenSettled {
        if (launcher.cosmicHome.edits.editingDock) open(launcher)
    }

    private fun open(launcher: QuickstepLauncher) {
        val edits = launcher.cosmicHome.edits
        if (CosmicOverlay.find(launcher, NAME) != null) return
        edits.editingDock = true
        CosmicOverlay.show(launcher, NAME, onClosed = {
            edits.editingDock = false
            suggestions(launcher).forEach { it.alpha = 1f }
        }) { overlay, shown -> Editor(launcher, overlay, shown) }
    }

    private fun suggestions(launcher: QuickstepLauncher): List<View> = listOf(launcher.hotseat).flatMap { page ->
        val icons = page.shortcutsAndWidgets
        List(icons.childCount, icons::getChildAt)
    }.filter { (it.tag as? ItemInfo)?.container == Favorites.CONTAINER_HOTSEAT_PREDICTION }

    private fun slots(launcher: QuickstepLauncher): List<Slot> {
        val dock = launcher.hotseat
        val profile = launcher.deviceProfile
        val count = profile.hotseatProfile.numShownIcons
        val density = launcher.resources.displayMetrics.density
        val first = 0
        val page = dock
        return List(count) { local ->
            val rank = first + local
            val x = dock.getCellXFromOrder(rank)
            val y = dock.getCellYFromOrder(rank)
            val cell = Rect()
            page.cellToRect(x, y, 1, 1, cell)
            val width = cell.width()
            val height = cell.height()
            val corner = floatArrayOf(cell.left.toFloat(), cell.top.toFloat())
            launcher.dragLayer.getDescendantCoordRelativeToSelf(page, corner)
            cell.offsetTo(corner[0].toInt(), corner[1].toInt())
            val icon = page.getChildAt(x, y)?.takeIf { (it.tag as? ItemInfo)?.container == Favorites.CONTAINER_HOTSEAT }
            // The badge sits on the icon's shoulder, or on that of the pill the icon is in.
            val shape = Rect()
            val style = CosmicHome.dock(launcher)?.style
            val bare = style == null || style == DockStyle.PILLS || style == DockStyle.RAIL
            if (icon != null && !bare) shape.set(0, 0, width, height)
            else when (icon) {
                is BubbleTextView -> if (icon.cosmicStyle?.horizontal == true) {
                    shape.set(0, 0, width, height)
                } else {
                    icon.getIconBounds(shape)
                }

                is FolderIcon -> icon.getPreviewBounds(shape)
            }
            // A word has no edge to sit on, so there the badge comes after it.
            if (style == DockStyle.WORDS) return@List Slot(rank, cell, Offset(cell.right + 6 * density, cell.exactCenterY()), icon)
            val shoulder = if (icon is FolderIcon || (icon as? BubbleTextView)?.cosmicStyle?.horizontal != true) shape.width() * 0.13f else 5 * density
            Slot(rank, cell, Offset(cell.left + shape.left + shoulder, cell.top + shape.top + shoulder), icon)
        }
    }

    @Composable
    private fun BoxScope.Editor(launcher: QuickstepLauncher, overlay: CosmicOverlay, shown: () -> Float) {
        val edits = launcher.cosmicHome.edits
        var all by remember { mutableStateOf(slots(launcher)) }
        var chosen by remember { mutableStateOf<Slot?>(null) }
        LaunchedEffect(edits.version) {
            // Icons take a moment to arrive, and suggestions may move into a place that became free.
            repeat(6) {
                all = slots(launcher)
                suggestions(launcher).forEach { it.alpha = 0f }
                delay(100)
            }
        }
        overlay.onBack = { (chosen != null).also { chosen = null } }
        val top = all.minOfOrNull { it.cell.top }?.toFloat() ?: 0f
        val density = LocalDensity.current

        Box(
            Modifier.fillMaxSize()
                .drawBehind {
                    val edge = (top - 14.dp.toPx()).coerceAtLeast(0f)
                    // A dock down the side leaves no edge above it to stop at.
                    val until = if (edge > size.height / 2) edge else size.height
                    if (until < size.height) drawRect(Color.Black, size = Size(size.width, until), alpha = 0.5f * shown().coerceIn(0f, 1f))
                }
                .pointerInput(Unit) { detectTapGestures { if (chosen != null) chosen = null else overlay.close(true) } },
        )
        Row(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 20.dp, vertical = 6.dp)
                .graphicsLayer {
                    alpha = shown().coerceIn(0f, 1f)
                    translationY = (shown() - 1) * 40.dp.toPx()
                }
                .fillMaxWidth().height(54.dp).clip(CircleShape).background(Color.White).padding(start = 20.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(stringResource(R.string.cosmic_dock_edit), 15.5.sp, Ink, Modifier.weight(1f))
            Box(
                Modifier.pressable { overlay.close(true) }.height(42.dp).clip(CircleShape).background(Ink).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Label(stringResource(R.string.cosmic_done), 15.5.sp, Color.White) }
        }

        all.forEach { slot ->
            val icon = slot.icon
            Box(
                Modifier.offset { IntOffset(slot.cell.left, slot.cell.top) }
                    .size(with(density) { slot.cell.width().toDp() }, with(density) { slot.cell.height().toDp() })
                    .semantics {
                        contentDescription = slot.info?.let(edits::nameOf) ?: launcher.getString(R.string.cosmic_dock_add)
                        onClick { if (icon == null) pick(launcher, slot) else chosen = slot; true }
                    }
                    .pointerInput(slot) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var moved = false
                            val lifted = withTimeoutOrNull(HOLD_MS) {
                                while (true) {
                                    val change = awaitPointerEvent().changes.first()
                                    if (!change.pressed) break
                                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        moved = true
                                        break
                                    }
                                }
                            }
                            when {
                                icon == null -> if (lifted != null && !moved) pick(launcher, slot)

                                lifted == null || moved -> if (ItemLongClickListener.canStartDrag(launcher)) {
                                    chosen = null
                                    ItemLongClickListener.beginDrag(icon, launcher, icon.tag as ItemInfo, DragOptions())
                                }

                                else -> chosen = slot
                            }
                        }
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                if (icon == null) {
                    val ink = Color(CosmicHome.ink(launcher))
                    val size = with(density) { minOf(launcher.deviceProfile.workspaceProfile.iconSizePx, slot.cell.width(), slot.cell.height()).toDp() } * 0.92f
                    Box(
                        Modifier.align(Alignment.Center).size(size)
                            .graphicsLayer { alpha = shown().coerceIn(0f, 1f) }
                            .drawBehind {
                                drawRoundRect(
                                    ink, cornerRadius = CornerRadius(this.size.width * 0.34f),
                                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) { Drawn("plus", 22.dp, ink) }
                }
            }
        }
        all.forEach { slot ->
            val icon = slot.icon ?: return@forEach
            val name = stringResource(R.string.cosmic_dock_remove, edits.nameOf(icon.tag as ItemInfo))
            Box(
                Modifier.offset { IntOffset((slot.badge.x - 22.dp.toPx()).toInt(), (slot.badge.y - 22.dp.toPx()).toInt()) }
                    .graphicsLayer {
                        scaleX = shown()
                        scaleY = shown()
                    }
                    .pressable(0.85f) { edits.takeOutOfDock(icon) }
                    .size(44.dp).semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(10.dp, 2.2.dp).clip(CircleShape).background(Color(0xFFC0271F)))
                }
            }
        }
        chosen?.let { slot -> Choices(launcher, slot) { chosen = null } }
    }

    /** Asks which app goes in an empty place. */
    private fun pick(launcher: QuickstepLauncher, slot: Slot) =
        AppPicker.show(launcher, launcher.getString(R.string.cosmic_dock_add)) { launcher.cosmicHome.edits.addToDock(it, slot.rank) }

    @Composable
    private fun Choices(launcher: QuickstepLauncher, slot: Slot, onClose: () -> Unit) {
        val icon = slot.icon ?: return
        val info = icon.tag as ItemInfo
        val edits = launcher.cosmicHome.edits
        val colors = LocalSheet.current
        val name = edits.nameOf(info)
        val screen = launcher.dragLayer
        var tall by remember { mutableIntStateOf(0) }
        Column(
            Modifier
                .offset {
                    val wide = 272.dp.roundToPx()
                    val edge = 14.dp.roundToPx()
                    IntOffset(
                        (slot.cell.centerX() - wide / 2).coerceIn(edge, (screen.width - wide - edge).coerceAtLeast(edge)),
                        (slot.cell.top - tall - 12.dp.roundToPx()).coerceAtLeast(60.dp.roundToPx()),
                    )
                }
                .onSizeChanged { tall = it.height }
                .width(272.dp).clip(RoundedCornerShape(24.dp)).background(colors.sheet).padding(8.dp),
        ) {
            Label(name, 14.sp, colors.muted, Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp), weight = FontWeight.Medium)
            OverlayChoice("swap", stringResource(R.string.cosmic_dock_swap)) {
                onClose()
                AppPicker.show(launcher, launcher.getString(R.string.cosmic_dock_instead, name)) { edits.addToDock(it, slot.rank, icon) }
            }
            if (info.isApp) {
                OverlayChoice("pen", stringResource(R.string.cosmic_change_icon)) {
                    onClose()
                    IconSheet.show(launcher, info)
                }
            }
            OverlayChoice("x", stringResource(R.string.cosmic_dock_out)) {
                onClose()
                edits.takeOutOfDock(icon)
            }
        }
    }


    private const val HOLD_MS = 300L
    private val Ink = Color(0xFF14181D)
}
