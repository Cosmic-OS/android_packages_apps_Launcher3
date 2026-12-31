package app.cosmic.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.cosmic.base.launcher
import app.cosmic.core.Column
import app.cosmic.core.DockSpec
import app.cosmic.core.DockStyle
import app.cosmic.glass.GlassKind
import app.cosmic.motion.Ring
import app.cosmic.motion.Spring
import app.cosmic.motion.TurnSpeed
import app.cosmic.motion.floorMod
import app.cosmic.sky.smooth
import app.cosmic.theme.HOLE
import app.cosmic.ui.Drawings
import app.cosmic.ui.click
import app.cosmic.ui.turnAround
import com.android.launcher3.BubbleTextView
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.uioverrides.QuickstepLauncher
import java.util.function.BooleanSupplier
import java.util.function.Predicate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Where a theme's dock puts its apps. To the launcher the dock is one row of cells; here each cell gets
 * the place its shape asks for, and the button for all apps gets one after the last. [DockPaint] draws what
 * is behind them.
 */
class DockLayout(private val context: Context, private val spec: DockSpec) {

    private val density = context.resources.displayMetrics.density
    private val places = Array(spec.slots) { Rect() }

    /** For docks that roll: how large and how clear each app is. */
    private val sizes = FloatArray(spec.slots) { 1f }
    private val clear = FloatArray(spec.slots) { 1f }
    val button = Rect()
    var buttonView: View? = null

    private val paint = DockPaint(context, spec)
    private val launcher = runCatching { context.launcher }.getOrNull() as QuickstepLauncher?
    private val sky get() = launcher?.cosmicHome?.env?.sky
    private var icons: ViewGroup? = null
    private var shown: List<Int> = emptyList()
    private var views: Array<View?> = emptyArray()
    private var width = 0
    private var height = 0

    /** Whether all places are laid out to be edited or dropped on, rather than in the dock's own shape. */
    private var spread = false

    private fun px(dp: Float) = (dp * density).roundToInt()

    /** Works out all places in a dock of [width] by [height]. Free ones take room only while they can be used. */
    fun arrange(icons: ViewGroup, width: Int, height: Int) {
        val used = arrayOfNulls<View>(spec.slots)
        for (i in 0 until icons.childCount) {
            val rank = (icons.getChildAt(i).layoutParams as CellLayoutLayoutParams).cellX
            if (rank in used.indices) used[rank] = icons.getChildAt(i)
        }
        val open = runCatching { context.launcher.cosmicHome.edits.dockOpen }.getOrDefault(false)
        this.icons = icons
        this.width = width
        this.height = height
        views = used
        shown = used.indices.filter { open || used[it] != null }
        spread = open && spec.rolls
        settle()
    }

    private fun settle() {
        sizes.fill(1f)
        clear.fill(1f)
        button.setEmpty()
        when (spec.style) {
            DockStyle.RAIL -> rail(shown, width, height)
            DockStyle.PILLS -> pills(shown.associateWith { views[it] }, width, height)
            DockStyle.FLOES -> floes()
            DockStyle.WORDS -> words()
            DockStyle.STONES -> stones()
            DockStyle.BAR -> bar()
            DockStyle.ARC, DockStyle.SPIRAL -> if (spread) spreadOut() else roll()
        }
        // Whatever has no place of its own yet arrives at the end.
        val end = if (button.isEmpty) shown.lastOrNull()?.let { places[it] } ?: Rect(width / 2, 0, width / 2 + 1, height) else button
        places.indices.filter { it !in shown }.forEach { places[it].set(end) }
        if (Utilities.isRtl(context.resources) && !spec.rail) (places.toList() + button).distinct().forEach { it.set(width - it.right, it.top, width - it.left, it.bottom) }
    }

    private fun rail(shown: List<Int>, width: Int, height: Int) {
        val item = px(spec.itemHeight)
        val count = shown.size + 1
        val gap = minOf(px(spec.gap), if (count > 1) (height - item * count) / (count - 1) else 0)
        var y = (height - item * count - gap * (count - 1)) / 2
        (shown.map { places[it] } + button).forEach {
            it.set(0, y, width, y + item)
            y += item + gap
        }
    }

    /** Along the whole width, and the one for searching below. */
    private fun floes() {
        val wide = minOf(width / shown.size.coerceAtLeast(1), px(116f))
        val left = (width - wide * shown.size) / 2
        shown.forEachIndexed { i, rank -> places[rank].set(left + i * wide, 0, left + (i + 1) * wide, px(spec.itemHeight)) }
        if (spec.ownSearch) button.set(edge, px(67f), width - edge, px(125f))
    }

    /** Two columns of three, the last word being the one for all apps. */
    private fun words() {
        val item = px(spec.itemHeight)
        val side = px(12f)
        shown.forEachIndexed { i, rank ->
            val x = if (i < 3) edge + side else width / 2
            val wide = ((views[rank] as? TextView)?.let(::wordWidth) ?: px(90f)).coerceIn(px(64f), width / 2 - edge - side)
            places[rank].set(x, i % 3 * item, x + wide, (i % 3 + 1) * item)
        }
        val wide = paint.wordWidth(context.getString(R.string.cosmic_all_apps_word)) + px(8f)
        button.set(width - edge - side - wide, 2 * item, width - edge - side, 3 * item)
    }

    private fun wordWidth(view: TextView): Int =
        paint.wordWidth(view.text?.toString().orEmpty()) + px(8f) + if (spec.pictures) px(spec.iconSize + NAME_GAP) else 0

    private fun stones() {
        val wide = px(60f)
        val room = width - 2 * (edge + px(10f)) - wide
        val step = if (shown.size < 2) 0 else minOf(px(104f), room / (shown.size - 1))
        val left = (width - step * (shown.size - 1) - wide) / 2
        shown.forEachIndexed { i, rank -> places[rank].set(left + i * step, 0, left + i * step + wide, px(spec.itemHeight)) }
    }

    /** From one end of the bar to the other, as far apart as they go. */
    private fun bar() {
        val half = px(32f)
        val from = edge + px(42f)
        val room = width - 2 * from
        shown.forEachIndexed { i, rank ->
            val x = if (shown.size == 1) width / 2 else from + room * i / (shown.size - 1)
            places[rank].set(x - half, 0, x + half, px(spec.itemHeight))
        }
        if (spec.ownSearch) button.set(edge + px(2f), px(88f), width - edge - px(2f), px(140f))
    }

    /** Two rows above the edge of the screen, with every place in reach. */
    private fun spreadOut() {
        buttonView?.visibility = View.INVISIBLE
        val half = px(spec.itemHeight) / 2
        val step = (width - 2 * edge) / 6
        for (rank in places.indices) {
            val x = edge + step / 2 + rank % 6 * step
            val y = height - px(if (rank < 6) 84f else 22f)
            places[rank].set(x - half, y - half, x + half, y + half)
        }
    }

    private fun put(rank: Int, x: Float, y: Float, size: Float, alpha: Float) {
        val half = px(spec.itemHeight) / 2
        // What can't be seen can't be touched.
        val gone = alpha <= 0.02f
        places[rank].set(-half, -half, half, half)
        places[rank].offset(if (gone) -FAR else x.roundToInt(), y.roundToInt())
        sizes[rank] = size
        clear[rank] = if (gone) 0f else alpha
    }

    private fun roll() {
        val ring = sky?.dock ?: return spreadOut()
        val count = shown.size.coerceAtLeast(1)
        if (ring.count != count || sky?.rolling != spec.style) {
            sky?.rolling = spec.style
            ring.count = count
            ring.set(if (spec.style == DockStyle.ARC) ((count - 1) / 2).toFloat() else 0f)
        }
        if (spec.style == DockStyle.ARC) {
            val middle = arcCentre()
            shown.forEachIndexed { i, rank ->
                val away = ring.away(i) - if (ring.count % 2 == 0) 0.5f else 0f
                val angle = Math.toRadians(away * ARC_STEP).toFloat()
                val near = (1 - abs(away) / 3.4f).coerceIn(0f, 1f)
                val far = ARC_RADIUS * density
                put(rank, middle.x + sin(angle) * far, middle.y - cos(angle) * far, lerp(0.7f, 1.16f, near), if (near <= 0.02f) 0f else lerp(0.35f, 1f, near))
            }
        } else {
            spiral(ring)
        }
    }

    private fun arcCentre() = PointF(width / 2f, height + (BELOW - 102f + ARC_RADIUS) * density)

    // The spiral belongs to what is in the sky, so it keeps to the sky's measures and not to the dock's.
    private val column
        get() = launcher?.deviceProfile?.deviceProperties?.let { Column.of(it.widthPx.toFloat(), it.heightPx.toFloat(), it.isTwoPanels) }
            ?: Column(0f, width.toFloat())
    private val unit get() = column.width / 390f

    /** What a dock along the whole width leaves free on both sides of a wide screen. */
    private val edge get() = ((width - column.width) / 2).roundToInt().coerceAtLeast(0)

    /** Where the middle of the world is, inside the dock. */
    private val middle: Float
        get() = column.let { it.left + it.width / 2 } - ((launcher?.deviceProfile?.deviceProperties?.widthPx ?: width) - width) / 2f

    /** A height on the screen of 844, inside the dock. */
    private fun down(y: Float): Float {
        val profile = launcher?.deviceProfile ?: return 0f
        return y / 844f * profile.deviceProperties.heightPx - (profile.deviceProperties.heightPx - profile.hotseatProfile.barBottomSpacePx - height)
    }

    /** 0 on the first page and 1 on the others. */
    private val sunk get() = smooth(0f, 1f, sky?.page ?: 1f)

    private fun spiral(ring: Ring) {
        val p = sunk
        val count = ring.count.toFloat()
        val y = down(lerp(HOLE, 733f, p))
        shown.forEachIndexed { i, rank ->
            val k = floorMod(i - ring.x + 0.55f, count) - 0.55f
            val a = PI.toFloat() / 2 + k * 2 * PI.toFloat() / count
            val far = 172 * exp(-0.11f * k)
            val round = PI.toFloat() / 2 + ring.away(i) * 2 * PI.toFloat() / count
            val near = (sin(round) + 1) / 2
            val fallen = if (i == falling) fall.x else 0f
            put(
                rank,
                middle + lerp(cos(a) * far, cos(round) * 156, p) * (1 - fallen) * unit,
                y + lerp(sin(a) * far * 0.96f, sin(round) * 34, p) * (1 - fallen) * unit,
                lerp((1.12f * exp(-0.15f * maxOf(k, 0f))).coerceAtMost(1f), lerp(0.5f, 1.02f, near), p) * (1 - fallen * 0.95f),
                lerp(minOf(smooth(-0.55f, -0.2f, k), 1 - smooth(count - 0.8f, count - 0.55f, k)).coerceIn(0f, 1f), lerp(0.45f, 1f, smooth(0.1f, 0.8f, near)), p),
            )
        }
        val half = px(60f)
        val top = down(736f).roundToInt()
        button.set(middle.roundToInt() - half, top, middle.roundToInt() + half, top + px(46f))
        buttonView?.run {
            alpha = (1 - p * 2).coerceIn(0f, 1f)
            visibility = if (alpha > 0.02f) View.VISIBLE else View.INVISIBLE
        }
    }

    /** For a dock whose shape depends on the page. */
    fun onPageMoved() {
        if (spec.style == DockStyle.SPIRAL) refresh()
    }

    /** The app falling into the hole stretches it a little. */
    private fun tellSky() {
        sky?.pull = if (falling >= 0) fall.x else 0f
    }

    /** Puts the apps where they are now, without asking the launcher to lay out anything. */
    private fun refresh() {
        val icons = icons ?: return
        if (icons.isLayoutRequested) return
        settle()
        for (i in 0 until icons.childCount) {
            val child = icons.getChildAt(i)
            val lp = child.layoutParams as CellLayoutLayoutParams
            if (child.visibility == View.GONE || !lp.isLockedToGrid) continue
            place(child, lp)
            child.layout(lp.x, lp.y, lp.x + lp.width, lp.y + lp.height)
        }
        icons.invalidate()
    }

    // ---- Turning -------------------------------------------------------------------------------------

    private val speed = TurnSpeed()
    private var following = false
    private var moved = 0f
    private val last = PointF()
    private val first = PointF()
    private var lastStep = 0L

    /** The app that is falling into the hole, and how far it has come. */
    private var falling = -1
    private val fall = Spring(0f, 260f, 1f)

    private val step = object : Runnable {
        override fun run() {
            val icons = icons ?: return
            val ring = sky?.dock ?: return
            val now = SystemClock.uptimeMillis()
            val seconds = ((now - lastStep) / 1000f).coerceIn(0.001f, 0.05f)
            lastStep = now
            val turning = ring.step(seconds)
            val busy = fall.step(seconds) || turning
            tellSky()
            sky?.poke()
            refresh()
            if (busy) icons.postOnAnimation(this)
        }
    }

    private fun move() {
        val icons = icons ?: return
        lastStep = SystemClock.uptimeMillis()
        icons.removeCallbacks(step)
        icons.postOnAnimation(step)
    }

    val rolls get() = spec.rolls && !spread

    /** Whether a finger at this place could be about to turn the dock. */
    private fun isOnRing(x: Float, y: Float): Boolean = when {
        spec.style == DockStyle.ARC -> y >= 0
        sunk < 0.5f -> hypot(x - middle, y - down(HOLE)) < 205 * unit
        else -> y > down(662f)
    }

    /** Whether a finger at this place is the dock's, for one that lies over the page. */
    fun takes(x: Float, y: Float): Boolean =
        y > height - px(if (spread) spec.height else 74f) || isOnRing(x, y) || sunk < 0.5f && button.contains(x.toInt(), y.toInt())

    /** Turns the dock with a finger, and passes on what isn't meant for that. */
    fun touch(event: MotionEvent, pass: Predicate<MotionEvent>): Boolean {
        val icons = icons ?: return pass.test(event)
        val ring = sky?.dock ?: return pass.test(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                following = isOnRing(event.x, event.y)
                // Before the app hears of the finger: asking for this makes the launcher forget taps and holds.
                if (following) claim(true)
                val taken = pass.test(event)
                if (!following) return taken
                moved = 0f
                first.set(event.x, event.y)
                last.set(first)
                speed.start(event.eventTime)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!following) return pass.test(event)
                moved += hypot(event.x - last.x, event.y - last.y)
                if (!ring.held && moved > ViewConfiguration.get(context).scaledTouchSlop) {
                    // Along the bottom, up is for the drawer.
                    val upright = abs(event.y - first.y) > abs(event.x - first.x)
                    if (upright && !(spec.style == DockStyle.SPIRAL && sunk < 0.5f)) {
                        letGo()
                        return pass.test(event)
                    }
                    ring.held = true
                    ring.click = { icons.click() }
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    pass.test(cancel)
                    cancel.recycle()
                }
                if (!ring.held) {
                    last.set(event.x, event.y)
                    pass.test(event)
                    return true
                }
                val from = Offset(last.x, last.y)
                val to = Offset(event.x, event.y)
                val by = if (spec.style == DockStyle.ARC) {
                    val middle = arcCentre()
                    -Math.toDegrees(turnAround(Offset(middle.x, middle.y), from, to).toDouble()).toFloat() / ARC_STEP.toFloat()
                } else {
                    -turnAround(Offset(middle, down(lerp(HOLE, 733f, sunk))), from, to) * 8.6f / (2 * PI.toFloat())
                }
                last.set(event.x, event.y)
                speed.add(by, event.eventTime)
                ring.drag(by)
                sky?.turned(by)
                move()
                return true
            }

            else -> {
                val turned = ring.held
                val was = following
                following = false
                if (turned) {
                    ring.release(if (event.actionMasked == MotionEvent.ACTION_UP) speed.end(event.eventTime) else 0f)
                    move()
                    return true
                }
                if (was && event.actionMasked == MotionEvent.ACTION_UP && swallow(event, pass)) return true
                return pass.test(event)
            }
        }
    }

    /** Lets the app that was tapped fall into the hole before it opens. */
    private fun swallow(event: MotionEvent, pass: Predicate<MotionEvent>): Boolean {
        if (spec.style != DockStyle.SPIRAL || sunk > 0.1f || !fall.moves || event.eventTime - event.downTime > ViewConfiguration.getLongPressTimeout()) return false
        val rank = shown.firstOrNull { places[it].contains(event.x.toInt(), event.y.toInt()) } ?: return false
        val view = views[rank] as? BubbleTextView ?: return false
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        pass.test(cancel)
        cancel.recycle()
        falling = shown.indexOf(rank)
        fall.set(0f)
        fall.go(1f)
        move()
        view.postDelayed({ view.performClick() }, 230)
        view.postDelayed({
            falling = -1
            fall.set(0f)
            tellSky()
            refresh()
        }, 900)
        return true
    }

    /** Leaves the finger to the launcher again, as when it holds an app. */
    fun letGo() {
        following = false
        sky?.dock?.held = false
        claim(false)
    }

    /** Asked of the view above the page of the dock: the page itself forgets with every new finger, and wouldn't pass it on. */
    private fun claim(mine: Boolean) = icons?.parent?.parent?.requestDisallowInterceptTouchEvent(mine)

    // ---- Drawing -------------------------------------------------------------------------------------

    /** What lies under all apps: the ring they roll on, or the sheet of ice. */
    fun drawUnder(canvas: Canvas) {
        when (spec.style) {
            DockStyle.ARC -> if (!spread) {
                paint.rings(canvas, arcCentre(), width, height + px(BELOW))
                paint.name(canvas, frontName(), width / 2f, height + (BELOW - 44f) * density, 1f)
            }

            DockStyle.SPIRAL -> if (!spread) paint.name(canvas, frontName(), middle, down(HOLE + 215f), 1 - sunk)

            DockStyle.FLOES -> {
                shown.forEachIndexed { i, rank -> if (views[rank] != null) paint.floe(canvas, places[rank], i) }
                if (!button.isEmpty) paint.searchFloe(canvas, button)
            }

            DockStyle.BAR -> icons?.let { paint.bar(canvas, it, edge + 2 * density, width - edge - 2 * density, spec.itemHeight * density) }

            else -> Unit
        }
    }

    private fun frontName(): String {
        val rank = shown.getOrNull(sky?.dock?.front ?: 0) ?: return ""
        val info = views.getOrNull(rank)?.tag as? ItemInfo ?: return ""
        return launcher?.cosmicHome?.edits?.nameOf(info).orEmpty()
    }

    /** Draws an app with what is behind it. [draw] draws only the app. */
    fun drawChild(canvas: Canvas, child: View, draw: BooleanSupplier): Boolean {
        val lp = child.layoutParams as? CellLayoutLayoutParams
        val rank = lp?.cellX ?: -1
        if (lp == null || rank !in places.indices || spec.style == DockStyle.PILLS || spec.rail || spec.style == DockStyle.FLOES || spec.style == DockStyle.BAR) return draw.asBoolean
        if (spec.style == DockStyle.WORDS) {
            val name = child as? TextView ?: (child as? FolderIcon)?.folderName
            if (spec.pictures || name == null) return draw.asBoolean
            paint.word(canvas, name.text?.toString().orEmpty(), child.left + child.translationX, child.top + child.translationY, child.height, (child as? BubbleTextView)?.hasDot() == true)
            return false
        }
        val alpha = clear[rank]
        if (alpha <= 0.02f) return false
        val size = sizes[rank]
        val x = child.left + child.width / 2f + child.translationX
        val y = child.top + child.height / 2f + child.translationY
        val half = px(spec.itemHeight) / 2f
        val before = canvas.save()
        canvas.scale(size, size, x, y)
        if (alpha < 1f) canvas.saveLayerAlpha(x - half * 2, y - half * 2, x + half * 2, y + half * 2, (alpha * 255).toInt())
        val front = spec.style == DockStyle.SPIRAL && !spread && shown.indexOf(rank) == sky?.dock?.front && !spec.pictures
        when (spec.style) {
            DockStyle.STONES -> paint.stone(canvas, x, y, shown.indexOf(rank))
            else -> paint.disc(canvas, x, y, half, front, icons ?: child, rank, size)
        }
        val more = if (front) paint.inFront(canvas, x, y, half) { draw.asBoolean } else draw.asBoolean
        canvas.restoreToCount(before)
        return more
    }

    /** Rows in the middle, each pill as wide as its name. Names give way when they would need a third row. */
    private fun pills(shown: Map<Int, View?>, width: Int, height: Int) {
        val item = px(spec.itemHeight)
        val gap = px(spec.gap)
        val bare = px(spec.iconSize + 2 * SIDE)
        val wanted = shown.map { (_, view) -> if (view is BubbleTextView && spec.names) wide(view).coerceAtLeast(bare) else bare } + bare
        var most = wanted.max()
        var rows = rowsOf(wanted, most, width, gap)
        while (rows.size > ROWS && most > bare) {
            most = (most * 0.96f).toInt().coerceAtLeast(bare)
            rows = rowsOf(wanted, most, width, gap)
        }
        val all = shown.keys.map { places[it] } + button
        var y = (height - rows.size * item - (rows.size - 1) * gap) / 2
        rows.forEach { row ->
            var x = (width - row.sumOf { minOf(wanted[it], most) } - gap * (row.size - 1)) / 2
            row.forEach { i ->
                val wide = minOf(wanted[i], most)
                all[i].set(x, y, x + wide, y + item)
                x += wide + gap
            }
            y += item + gap
        }
    }

    private fun rowsOf(wanted: List<Int>, most: Int, width: Int, gap: Int): List<List<Int>> {
        val rows = mutableListOf(mutableListOf<Int>())
        var room = width
        wanted.forEachIndexed { i, want ->
            val wide = minOf(want, most)
            if (wide > room && rows.last().isNotEmpty()) {
                rows += mutableListOf<Int>()
                room = width
            }
            rows.last() += i
            room -= wide + gap
        }
        return rows
    }

    private fun wide(view: BubbleTextView): Int =
        px(spec.iconSize + 2 * SIDE + NAME_GAP + 2) + ceil(view.paint.measureText(view.text?.toString().orEmpty())).toInt()

    /** The place of the app at [rank], inside the dock. */
    fun placeOf(rank: Int, result: Rect) = result.set(places[rank.coerceIn(places.indices)])

    fun place(child: View, lp: CellLayoutLayoutParams) {
        if (!lp.isLockedToGrid) return
        val place = places[(if (lp.useTmpCoords) lp.tmpCellX else lp.cellX).coerceIn(places.indices)]
        // A folder draws itself at page size and is scaled down, so it needs that much more room to fill its place.
        val scale = (child as? FolderIcon)?.cosmicScale ?: 1f
        lp.width = (place.width() / scale).roundToInt()
        lp.height = (place.height() / scale).roundToInt()
        lp.x = place.centerX() - lp.width / 2
        lp.y = place.centerY() - lp.height / 2
    }

    companion object {
        /** Beside the icon in a pill, and between it and the name. */
        const val SIDE = 12f
        const val NAME_GAP = 8f
        private const val ROWS = 2

        /** From the dock's own lower edge to the one of the screen it was drawn for. */
        private const val BELOW = 34f
        private const val ARC_RADIUS = 390f
        private const val ARC_STEP = 10.8
        private const val FAR = 20000

        /** Where a dock that lies over the page begins, on a screen of 844. */
        const val TALL_TOP = 95f

        @JvmStatic
        fun of(context: Context, spec: DockSpec?): DockLayout? = spec?.let { DockLayout(context, it) }

        /** The button for all apps, which belongs to the theme and so can't be moved or taken out. */
        @JvmStatic
        fun newButton(context: Context): View? = CosmicHome.skin(context)?.takeIf { it.dock.style != DockStyle.ARC && it.dock.style != DockStyle.STONES && (it.dock.style != DockStyle.BAR || it.dock.ownSearch) }?.let { AllAppsButton(context) }
    }
}

/** Opens all apps, looking the way the dock does. On the ice it is where you search. */
@SuppressLint("ViewConstructor")
private class AllAppsButton(context: Context) : View(context) {
    private val drawing = Drawings.path("grid")
    private val scaled = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        val search = CosmicHome.dock(context)?.style.let { it == DockStyle.FLOES || it == DockStyle.BAR }
        contentDescription = context.getString(if (search) R.string.cosmic_search_or_open else R.string.all_apps_label)
        accessibilityDelegate = object : AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Button"
            }
        }
        setOnClickListener {
            runCatching {
                val launcher: QuickstepLauncher = context.launcher
                launcher.cosmicHome.env.voiceSearch()?.takeIf { onMic }?.let { return@runCatching launcher.cosmicHome.env.open(it) }
                if (search) launcher.appsView!!.searchUiManager.editText?.showKeyboard()
                launcher.stateManager.goToState(LauncherState.ALL_APPS)
            }
        }
        restyle()
    }

    fun restyle() {
        val skin = CosmicHome.skin(context) ?: return
        background = when (skin.dock.style) {
            DockStyle.BAR -> skin.glass(this, 26.dp, GlassKind.CHIP)
            DockStyle.SPIRAL -> skin.glass(this, 23.dp, GlassKind.CHIP)
            else -> CosmicHome.dockStyle(context, skin).newBackground(this)
        }
        paint.color = skin.theme.iconInk(skin.palette).toArgb()
        invalidate()
    }

    /** The last touch was on the microphone at the end of the search bar. */
    private var onMic = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val end = 56 * resources.displayMetrics.density
            onMic = CosmicHome.dock(context)?.style == DockStyle.BAR && if (layoutDirection == LAYOUT_DIRECTION_RTL) event.x < end else event.x > width - end
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val skin = CosmicHome.skin(context) ?: return
        val spec = skin.dock
        val painter = DockPaint(context, spec)
        val density = resources.displayMetrics.density
        when (spec.style) {
            DockStyle.FLOES -> Unit
            DockStyle.WORDS -> painter.allApps(canvas, width.toFloat(), height.toFloat())
            DockStyle.SPIRAL -> painter.allAppsPill(canvas, width.toFloat(), height.toFloat())

            DockStyle.BAR -> painter.search(canvas, width.toFloat(), height.toFloat())

            else -> icon(canvas, spec.iconSize * density, 0f)
        }
    }

    private fun icon(canvas: Canvas, size: Float, lower: Float) {
        val matrix = Matrix().apply {
            setScale(size / 24, size / 24)
            postTranslate((width - size) / 2, (height - size) / 2 + lower)
        }
        drawing.transform(matrix, scaled)
        paint.strokeWidth = 1.6f * size / 24
        canvas.drawPath(scaled, paint)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }
}

/** Recolours the button after a change of colours. */
internal fun View.restyleDockButton() = (this as? AllAppsButton)?.restyle()
