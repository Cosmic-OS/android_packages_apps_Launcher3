package app.cosmic.drawer

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.widget.RelativeLayout
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.uioverrides.QuickstepLauncher

/** One row of apps that stays in place above the others. */
@SuppressLint("ViewConstructor")
class AppRow(private val launcher: QuickstepLauncher) : ViewGroup(launcher) {
    private var apps = emptyList<AppInfo>()

    val isEmpty: Boolean get() = apps.isEmpty()

    init {
        layoutParams = RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.WRAP_CONTENT)
        clipChildren = false
    }

    fun show(apps: List<AppInfo>) {
        this.apps = apps
        removeAllViews()
        apps.forEach { addView(drawerIcon(launcher, this, R.layout.all_apps_icon, it)) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        launcher.appsView?.appsStore?.registerIconContainer(this)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        launcher.appsView?.appsStore?.unregisterIconContainer(this)
    }

    private val profile get() = launcher.deviceProfile.allAppsProfile
    private val cell get() = (width.takeIf { it > 0 } ?: measuredWidth).minus(profile.padding.left + profile.padding.right) / profile.numShownAllAppsColumns

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wide = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(wide, if (isEmpty) 0 else profile.cellHeightPx)
        val cell = (wide - profile.padding.left - profile.padding.right) / profile.numShownAllAppsColumns
        for (i in 0 until childCount) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(profile.cellHeightPx, MeasureSpec.EXACTLY))
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        for (i in 0 until childCount) {
            val x = profile.padding.left + (if (rtl) profile.numShownAllAppsColumns - 1 - i else i) * cell
            getChildAt(i).layout(x, 0, x + cell, b - t)
        }
    }
}
