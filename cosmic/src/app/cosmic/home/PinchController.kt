package app.cosmic.home

import android.view.MotionEvent
import app.cosmic.ui.PagesOverview
import app.cosmic.ui.ThemeRing
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.CosmicPrefs
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.util.TouchController
import kotlin.math.hypot

/** Two fingers drawn together on a page open its overview, or the themes. */
class PinchController(private val launcher: QuickstepLauncher) : TouchController {

    private val prefs = CosmicPrefs.getInstance(launcher)
    private var apart = 0f
    private var opened = false

    /** A second finger means nothing else here, and a page being swiped would not give the touch up later. */
    override fun onControllerInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_POINTER_DOWN || event.pointerCount != 2) return false
        val takes = launcher.isInState(LauncherState.NORMAL) && !launcher.dragController.isDragging &&
            prefs.pinchGesture.firstCached() != NONE && AbstractFloatingView.getTopOpenView(launcher) == null
        apart = distance(event)
        opened = false
        return takes
    }

    override fun onControllerTouchEvent(event: MotionEvent): Boolean {
        if (opened || event.actionMasked != MotionEvent.ACTION_MOVE || event.pointerCount != 2) return true
        val now = distance(event)
        apart = maxOf(apart, now)
        if (now < apart * CLOSED && apart - now > launcher.resources.displayMetrics.density * 40) {
            opened = true
            open()
        }
        return true
    }

    private fun distance(event: MotionEvent) = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))

    private fun open() {
        if (prefs.pinchGesture.firstCached() == THEMES) {
            ThemeRing.show(launcher)
        } else {
            PagesOverview.show(launcher)
        }
    }

    companion object {
        const val PAGES = "pages"
        const val THEMES = "themes"
        const val NONE = "none"

        /** How near the fingers must come to each other, as a part of how far apart they were. */
        private const val CLOSED = 0.75f
    }
}
