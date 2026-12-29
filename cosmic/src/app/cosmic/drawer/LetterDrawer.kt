package app.cosmic.drawer

import android.icu.text.AlphabeticIndex
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.os.Looper
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import app.cosmic.core.CosmicStore
import app.cosmic.motion.Ring
import app.cosmic.motion.TurnSpeed
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.BubbleTextView
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.util.Themes
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Apps by letter, beside a bow of the letters there are. Either one moves the other. */
@SuppressLint("ViewConstructor")
class LetterDrawer(private val launcher: QuickstepLauncher) : FrameLayout(launcher) {
    private val dp = resources.displayMetrics.density
    private val store = CosmicStore.get(launcher)
    private var letters = emptyList<String>()
    private var sections = emptyList<Section>()
    private var ring = Ring(1)
    private val list = SectionList()
    private val wheel = Letters()

    private class Section(val letter: Int, val name: String, val apps: List<AppInfo>) {
        var view: SectionView? = null
        var top = 0f
        var height = 0
    }

    init {
        clipChildren = true
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(wheel, LayoutParams(0, LayoutParams.MATCH_PARENT, Gravity.RIGHT))
        makeRoom()
    }

    /** Whether all of the alphabet stands still beside the apps. */
    private var fixed = store.state.value.drawer.fixedLetters
    private var alphabet = emptyList<String>()

    private fun makeRoom() {
        (list.layoutParams as LayoutParams).rightMargin = ((if (fixed) COLUMN_WIDTH - 6 else LIST_END) * dp).toInt()
        wheel.layoutParams.width = ((if (fixed) COLUMN_WIDTH else WHEEL_WIDTH) * dp).toInt()
        requestLayout()
    }

    /** From # to Z, or the same in another alphabet. Writing with too many signs for a column has only those in use. */
    private fun alphabetOf(used: List<String>): List<String> {
        val all = AlphabeticIndex<Any>(resources.configuration.locales[0]).bucketLabels.filter { it != "\u2026" }
        return listOf("#") + if (all.size in 2..MOST_LETTERS) all else used.filter { it != "#" }
    }

    /** The section a letter leads to: its own, or the next that has apps. */
    private fun leadsTo(at: Int): Int {
        for (i in at until alphabet.size) sections.indexOfFirst { it.name == alphabet[i] }.let { if (it >= 0) return it }
        return sections.lastIndex
    }

    fun show(apps: List<AppInfo>) {
        val still = store.state.value.drawer.fixedLetters
        if (still != fixed) {
            fixed = still
            makeRoom()
        }
        if (fixed) alphabet = alphabetOf(apps.map { it.sectionName }.distinct())
        val names = apps.map { it.sectionName }.distinct()
        if (names != letters) {
            letters = names
            ring = Ring(names.size.coerceAtLeast(1), ends = true).apply { click = { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } }
            sections = emptyList()
        }
        list.removeAllViews()
        val had = sections.isNotEmpty()
        sections = apps.groupBy { it.sectionName }.map { (name, some) -> Section(letters.indexOf(name), name, some) }.sortedBy { it.letter }
        if (!had) {
            ring.held = false
            ring.set(0f)
        }
        measureSections()
        prepare()
    }

    /** Back to the beginning, for the next time the drawer opens. */
    fun reset() {
        ring.held = false
        ring.set(0f)
        place()
    }

    fun restyle() {
        sections.forEach { it.view?.restyle() }
        wheel.invalidate()
    }

    /** Makes the icons in quiet moments, so that opening the drawer has nothing left to do. */
    private fun prepare() {
        Looper.myQueue().addIdleHandler {
            val next = sections.filter { it.view == null }.minByOrNull { abs(ring.away(it.letter)) }
            if (next == null || !isAttachedToWindow || list.width == 0) return@addIdleHandler false
            viewOf(next).visibility = INVISIBLE
            true
        }
    }

    private fun viewOf(section: Section): SectionView = section.view ?: SectionView(section).also {
        section.view = it
        list.addView(it)
        it.measure(MeasureSpec.makeMeasureSpec(list.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(section.height, MeasureSpec.EXACTLY))
        it.layout(0, 0, list.width, section.height)
    }

    private val columns: Int
        get() {
            val chosen = store.state.value.drawer.columns.takeIf { it > 0 } ?: launcher.deviceProfile.allAppsProfile.numShownAllAppsColumns
            return (if (fixed) chosen else chosen - 1).coerceAtLeast(2)
        }

    /** Rows stand close together, as the letters already set the groups apart, but large text gets its room. */
    private val rowHeight: Int
        get() = launcher.deviceProfile.allAppsProfile.run {
            val look = store.state.value.drawer
            if (!look.names) iconSizePx + (18 * dp).roundToInt()
            else if (look.iconSize != 100) iconSizePx + iconDrawablePaddingPx + (iconTextSizePx * 1.4f).roundToInt() + (16 * dp).roundToInt()
            else minOf(cellHeightPx, max((ROW * dp).roundToInt(), iconSizePx + iconDrawablePaddingPx + (iconTextSizePx * 1.4f).roundToInt() + (16 * dp).roundToInt()))
        }

    private fun measureSections() {
        var top = 0f
        sections.forEach { section ->
            section.height = (HEAD * dp).roundToInt() + (section.apps.size + columns - 1) / columns * rowHeight
            section.top = top
            top += section.height
        }
        place()
    }

    /** Lays the sections out for where the ring stands: the letter in front has its apps on top. */
    private fun place() {
        wheel.invalidate()
        if (sections.isEmpty() || list.width == 0) return
        val at = ring.x.coerceIn(0f, (sections.size - 1).toFloat())
        val above = sections[at.toInt()]
        val below = sections.getOrNull(at.toInt() + 1) ?: above
        val y = above.top + (below.top - above.top) * (at - at.toInt()) - 25 * dp
        sections.forEachIndexed { index, section ->
            val off = section.top - y
            if (off > list.height || off + section.height < 0) {
                section.view?.visibility = INVISIBLE
                return@forEachIndexed
            }
            viewOf(section).apply {
                visibility = VISIBLE
                translationY = off
                alpha = (1.25f - abs(index - ring.x) * 0.28f).coerceIn(0.25f, 1f)
            }
        }
    }

    // ---- Moving ------------------------------------------------------------------------------------------------

    private var last = 0L
    private var running = false
    private val frame = Choreographer.FrameCallback(::onFrame)

    private fun onFrame(now: Long) {
        val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.05f)
        last = now
        running = ring.step(dt) && isAttachedToWindow
        place()
        if (running) Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun wake() {
        if (running) return
        running = true
        last = 0L
        Choreographer.getInstance().postFrameCallback(frame)
    }

    /** The nearest stop to [target] with a letter that has apps. */
    private fun settle(target: Int): Int {
        val used = sections.mapTo(HashSet()) { it.letter }
        return (0..letters.size).asSequence().flatMap { sequenceOf(target + it, target - it) }
            .firstOrNull { Math.floorMod(it, letters.size) in used } ?: target
    }

    private fun bring(letter: Int) {
        val target = (ring.x + ring.away(letter)).roundToInt()
        ring.go(settle(target).toFloat())
        wake()
    }

    private fun step(by: Int): Boolean {
        val now = sections.indexOfFirst { it.letter == ring.front }
        val next = sections.getOrNull(now + by) ?: return false
        bring(next.letter)
        return true
    }

    /** Turns the ring with a finger that has moved. */
    private inner class Turner(private val stops: (from: MotionEvent, x: Float, y: Float) -> Float) {
        private val speed = TurnSpeed()
        private var x = 0f
        private var y = 0f

        fun start(event: MotionEvent) {
            x = event.x
            y = event.y
            speed.start(event.eventTime)
        }

        fun move(event: MotionEvent) {
            val by = stops(event, x, y)
            x = event.x
            y = event.y
            ring.held = true
            ring.drag(by)
            speed.add(by, event.eventTime)
            wake()
        }

        fun end(event: MotionEvent) {
            ring.release(speed.end(event.eventTime), ::settle)
            wake()
        }
    }

    private val slop = ViewConfiguration.get(launcher).scaledTouchSlop

    private fun AccessibilityNodeInfo.scrolls() {
        isScrollable = true
        addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    private fun scrolled(action: Int) = when (action) {
        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> step(1)
        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> step(-1)
        else -> false
    }

    // ---- The list ----------------------------------------------------------------------------------------------

    private inner class SectionList : ViewGroup(launcher) {
        private var downX = 0f
        private var downY = 0f
        private val turner = Turner { event, _, y -> (y - event.y) / (126 * dp) }

        init {
            clipChildren = false
            setWillNotDraw(false)
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength((58 * dp).toInt())
        }

        // Apps come and go at both ends rather than being cut.
        override fun getTopFadingEdgeStrength() = 1f

        override fun getBottomFadingEdgeStrength() = 1f

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) = Unit

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            if (w != oldw) {
                sections.forEach { it.view = null }
                removeAllViews()
            }
            post {
                measureSections()
                prepare()
            }
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    turner.start(event)
                    // Touching a list that rolls stops it, and opens nothing.
                    return running && abs(ring.x - ring.to) > 0.3f
                }

                MotionEvent.ACTION_MOVE -> if (abs(event.y - downY) > slop && abs(event.y - downY) > abs(event.x - downX)) {
                    parent.requestDisallowInterceptTouchEvent(true)
                    turner.start(event)
                    return true
                }
            }
            return false
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    downY = event.y
                    turner.start(event)
                    if (running) ring.held = true
                }

                MotionEvent.ACTION_MOVE -> if (ring.held || abs(event.y - downY) > slop) turner.move(event)

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (ring.held) turner.end(event)
            }
            return true
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = "android.widget.ListView"
            info.scrolls()
        }

        override fun performAccessibilityAction(action: Int, arguments: Bundle?) =
            scrolled(action) || super.performAccessibilityAction(action, arguments)
    }

    private inner class SectionView(private val section: Section) : ViewGroup(launcher) {
        private val head = TextView(launcher).apply {
            text = section.name
            textSize = 26f
            includeFontPadding = false
            isAccessibilityHeading = true
        }

        init {
            clipChildren = false
            addView(head)
            section.apps.forEach { addView(drawerIcon(launcher, this, R.layout.all_apps_icon, it)) }
            launcher.appsView!!.appsStore.registerIconContainer(this)
            restyle()
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            launcher.appsView!!.appsStore.unregisterIconContainer(this)
        }

        fun restyle() {
            val skin = store.skin.value
            head.setTextColor(skin.palette.accent.toArgb())
            head.typeface = skin.display.typeface
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
            head.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
            val cell = (measuredWidth - SIDE * dp).toInt() / columns
            for (i in 1 until childCount) {
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(rowHeight, MeasureSpec.EXACTLY))
            }
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val left = (21 * dp).toInt()
            head.layout(left, (4 * dp).toInt(), left + head.measuredWidth, (4 * dp).toInt() + head.measuredHeight)
            val cell = (width - SIDE * dp).toInt() / columns
            for (i in 1 until childCount) {
                val x = (SIDE * dp).toInt() + (i - 1) % columns * cell
                val y = ((HEAD - 6) * dp).toInt() + (i - 1) / columns * rowHeight
                getChildAt(i).layout(x, y, x + cell, y + rowHeight)
            }
        }
    }

    // ---- The wheel ----------------------------------------------------------------------------------------------

    private inner class Letters : View(launcher) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 16 * dp
            typeface = ResourcesCompat.getFont(launcher, R.font.cosmic_jost) ?: Typeface.DEFAULT
        }
        private var downX = 0f
        private var downY = 0f
        private var turning = false
        private val turner = Turner { event, _, y -> (y - event.y) / (BOW * STEP * dp) }

        private fun heightOf(away: Float) = height / 2f + BOW * dp * sin((away * STEP).coerceIn(-1.5f, 1.5f))

        /** The middle of letter [i] of the column. */
        private fun placeOf(i: Int) = EDGE * dp + (height - 2 * EDGE * dp) * (i + 0.5f) / alphabet.size

        private fun drawColumn(canvas: Canvas) {
            val ink = Themes.getAttrColor(context, android.R.attr.textColorPrimary)
            val palette = store.skin.value.palette
            val size = paint.textSize
            val room = (height - 2 * EDGE * dp) / alphabet.size
            val front = sections.getOrNull(ring.front)?.name
            val used = sections.mapTo(HashSet()) { it.name }
            alphabet.forEachIndexed { i, letter ->
                val on = letter == front
                paint.textSize = minOf(14 * dp, room * 0.8f) * if (on) 1.25f else 1f
                paint.color = if (on) palette.accent.toArgb() else ink
                paint.alpha = if (on || letter in used) 255 else 90
                canvas.drawText(letter, width / 2f, placeOf(i) + paint.textSize * 0.35f, paint)
            }
            paint.textSize = size
        }

        private fun point(event: MotionEvent) {
            val at = ((event.y - EDGE * dp) / (height - 2 * EDGE * dp) * alphabet.size).toInt().coerceIn(alphabet.indices)
            val to = leadsTo(at)
            if (to >= 0 && to != ring.to.roundToInt()) {
                ring.go(to.toFloat())
                wake()
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (sections.isEmpty()) return
            if (fixed) return drawColumn(canvas)
            val ink = Themes.getAttrColor(context, android.R.attr.textColorPrimary)
            val accent = store.skin.value.palette.accent.toArgb()
            letters.indices.forEach { i ->
                val letter = letters[i]
                val away = ring.away(i)
                val x = width - 48 * dp * cos((away * 0.2f).coerceIn(-1.5f, 1.5f))
                val scale = 1.9f - 0.9f * abs(away).coerceAtMost(1f)
                paint.color = if (i == ring.front) accent else ink
                paint.alpha = (255 * (1.15f - abs(away) * 0.14f).coerceIn(0.12f, 1f)).toInt()
                canvas.save()
                canvas.translate(x, heightOf(away))
                canvas.scale(scale, scale)
                canvas.drawText(letter, 0f, paint.textSize * 0.35f, paint)
                canvas.restore()
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (fixed) {
                parent.requestDisallowInterceptTouchEvent(true)
                if (sections.isNotEmpty() && alphabet.isNotEmpty() && event.actionMasked in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE)) point(event)
                return true
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    downX = event.x
                    downY = event.y
                    turning = false
                    turner.start(event)
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!turning && hypot(event.x - downX, event.y - downY) > min(slop.toFloat(), 6 * dp)) turning = true
                    if (turning) turner.move(event)
                }

                MotionEvent.ACTION_UP -> if (turning) {
                    turner.end(event)
                } else {
                    letters.indices.minByOrNull { abs(heightOf(ring.away(it)) - event.y) }?.let(::bring)
                }

                MotionEvent.ACTION_CANCEL -> if (turning) turner.end(event)
            }
            return true
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = "android.widget.SeekBar"
            info.contentDescription = context.getString(R.string.cosmic_letters, letters.getOrNull(ring.front).orEmpty())
            info.scrolls()
        }

        override fun performAccessibilityAction(action: Int, arguments: Bundle?) =
            scrolled(action) || super.performAccessibilityAction(action, arguments)
    }

    private companion object {
        const val LIST_END = 78
        const val WHEEL_WIDTH = 104
        const val COLUMN_WIDTH = 34

        /** Above and below the column. */
        const val EDGE = 8

        /** More than this can't be told apart in a column. */
        const val MOST_LETTERS = 36
        const val SIDE = 21
        const val HEAD = 46
        const val ROW = 101

        /** Half of how tall the bow of letters is, and how far each is along it. */
        const val BOW = 295f
        const val STEP = 0.13f
    }
}

/** One of the launcher's own icons, so that it opens, is held and is dragged as anywhere in the drawer. */
fun drawerIcon(launcher: QuickstepLauncher, parent: ViewGroup, layout: Int, app: AppInfo): BubbleTextView =
    (launcher.appsView!!.layoutInflater.inflate(layout, parent, false) as BubbleTextView).apply {
        setLongPressTimeoutFactor(1f)
        setOnClickListener(launcher.itemOnClickListener)
        setOnLongClickListener(launcher.allAppsItemLongClickListener)
        applyFromApplicationInfo(app)
    }
