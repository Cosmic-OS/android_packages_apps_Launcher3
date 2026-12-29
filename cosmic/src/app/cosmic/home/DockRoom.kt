package app.cosmic.home

import app.cosmic.core.DockStyle
import android.widget.FrameLayout
import android.view.ViewGroup
import android.view.Gravity
import app.cosmic.core.Column
import android.graphics.Rect
import android.util.DisplayMetrics
import app.cosmic.core.DockSpec
import com.android.launcher3.deviceprofile.DeviceProperties
import com.android.launcher3.deviceprofile.HotseatProfile
import com.android.launcher3.util.window.WindowManagerProxy
import kotlin.math.max
import kotlin.math.roundToInt

/** How much of the screen a theme's dock takes, for the launcher's own measurements. */
object DockRoom {
    private fun px(dp: Float, metrics: DisplayMetrics) = (dp * metrics.density).roundToInt()

    /** The launcher sees one row of cells. [DockLayout] gives each its place. */
    fun bar(dock: DockSpec, stock: HotseatProfile, properties: DeviceProperties, metrics: DisplayMetrics): HotseatProfile {
        val inset = properties.insets.bottom
        // A rail takes nothing from the bottom of the pages but the room for their dots.
        val below = when {
            dock.rail -> inset
            // The dots of the pages go under the stones.
            dock.style == DockStyle.STONES -> max(inset + px(20f, metrics), px(42f, metrics))
            else -> max(inset + px(10f, metrics), px(LOW, metrics))
        }
        val bar = if (dock.rail) below + px(4f, metrics) else px(dock.height, metrics) + px(dock.searchHeight, metrics) + below
        return stock.copy(
            numShownIcons = dock.slots,
            cellHeightPx = px(dock.itemHeight, metrics),
            barBottomSpacePx = below,
            barSizePx = bar,
            borderSpace = 0,
            isQsbInline = false,
            qsbHeight = 0,
            qsbShadowHeight = 0,
            qsbVisualHeight = 0,
            qsbSpace = 0,
            qsbWidth = properties.availableWidthPx,
        )
    }

    /** The room around the dock's apps. A rail has the whole side of the screen. */
    @JvmStatic
    fun around(dock: DockSpec, insets: Rect, bottom: Int, metrics: DisplayMetrics): Rect {
        if (dock.rail) return Rect(if (dock.left) insets.left else 0, insets.top, if (dock.left) 0 else insets.right, insets.bottom)
        val side = px(14f, metrics)
        return Rect(insets.left + side, px(dock.searchHeight, metrics), insets.right + side, bottom)
    }

    /**
     * Themes draw their pages to go with their skies, so the room for icons begins and ends at the same share of every
     * screen.
     */
    fun pages(dock: DockSpec, padding: Rect, properties: DeviceProperties, metrics: DisplayMetrics) {
        val high = properties.heightPx
        val side = (Column.of(properties.widthPx.toFloat(), high.toFloat()).width * (if (dock.rail) 8f else 16f) / 390f).roundToInt()
        val rail = if (dock.rail) px(dock.railWidth, metrics) else 0
        padding.left = side + if (dock.left) rail else 0
        padding.right = side + if (dock.left) 0 else rail
        padding.top = max(0, (high * 62f / 844f).roundToInt() - properties.insets.top)
        padding.bottom = max(0, (high * 202f / 844f).roundToInt() - properties.insets.bottom)
    }

    /** Puts the dots of the pages where they are in the design, of which every dock leaves another place free. */
    @JvmStatic
    fun dots(dock: DockSpec, properties: DeviceProperties, bar: Int, place: FrameLayout.LayoutParams, metrics: DisplayMetrics) {
        fun up(y: Float) = ((844f - y) / 844f * properties.heightPx).roundToInt() - place.height / 2
        val low = properties.insets.bottom
        // With buttons at the bottom the dock stands higher than drawn, and the dots go along.
        val raised = max(0, low + px(10f, metrics) - px(LOW, metrics))
        place.bottomMargin = when (dock.style) {
            DockStyle.RAIL -> max(up(803f), low)
            DockStyle.STONES, DockStyle.SPIRAL -> max(up(815f), low + px(3f, metrics) - (place.height - px(6f, metrics)) / 2)
            DockStyle.WORDS -> up(665f) + raised
            DockStyle.ARC -> max(up(693f) + raised, bar)
            DockStyle.FLOES -> max(up(671f) + raised, bar)
            else -> max(up(665f) + raised, bar)
        }
        place.width = ViewGroup.LayoutParams.MATCH_PARENT
        val rail = if (dock.rail) px(dock.railWidth, metrics) else 0
        place.leftMargin = if (dock.left) rail else 0
        place.rightMargin = if (dock.left) 0 else rail
        if (dock.style == DockStyle.WORDS) {
            place.width = ViewGroup.LayoutParams.WRAP_CONTENT
            place.gravity = Gravity.START or Gravity.BOTTOM
            place.marginStart = px(14f, metrics)
        }
    }

    /** How far from the edge of the screen docks end, in dp. */
    private const val LOW = 34f
}
