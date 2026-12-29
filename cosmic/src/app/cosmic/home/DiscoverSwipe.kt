package app.cosmic.home

import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.R
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayTouchProxy

/**
 * Discover for when Google won't embed its panel in this launcher. The page still follows the finger
 * past the first screen, and letting go far enough along opens the Google app, whose first tab is
 * Discover. Back returns here.
 */
class DiscoverSwipe(private val launcher: QuickstepLauncher) : LauncherOverlayTouchProxy {

    private var settle: ValueAnimator? = null
    private var progress = 0f
    private var velocity = 0f

    override fun onFlingVelocity(velocity: Float) {
        this.velocity = velocity
    }

    override fun onOverlayMotionEvent(event: MotionEvent, scrollProgress: Float) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                settle?.cancel()
                velocity = 0f
            }

            MotionEvent.ACTION_MOVE -> move(scrollProgress)

            MotionEvent.ACTION_UP -> {
                val flung = velocity > FLING_DP * launcher.resources.displayMetrics.density && progress > 0.04f
                if (progress > OPEN_AT || flung) open()
                settle()
            }

            MotionEvent.ACTION_CANCEL -> settle()
        }
    }

    private fun move(to: Float) {
        progress = to.coerceIn(0f, 1f)
        val workspace = launcher.workspace
        val shift = workspace.width * progress * 0.7f
        listOfNotNull(workspace, launcher.hotseat, workspace.pageIndicator as? View).forEach { it.translationX = shift }
        launcher.cosmicHome.env.discoverPull = (progress / OPEN_AT).coerceAtMost(1f)
    }

    private fun settle() {
        settle?.cancel()
        settle = ValueAnimator.ofFloat(progress, 0f).apply {
            duration = 300
            interpolator = DecelerateInterpolator()
            addUpdateListener { move(it.animatedValue as Float) }
            start()
        }
    }

    private fun open() {
        val intent = launcher.packageManager.getLaunchIntentForPackage(GOOGLE) ?: return
        val options = ActivityOptions.makeCustomAnimation(launcher, R.anim.cosmic_slide_in, R.anim.cosmic_slide_out)
        runCatching { launcher.startActivity(intent, options.toBundle()) }
    }

    companion object {
        const val GOOGLE = "com.google.android.googlequicksearchbox"
        private const val OPEN_AT = 0.3f
        private const val FLING_DP = 300f
    }
}
