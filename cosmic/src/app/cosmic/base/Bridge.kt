package app.cosmic.base

import com.android.launcher3.util.ComponentKey
import com.android.launcher3.model.data.AppInfo
import android.app.role.RoleManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.LayoutDirection
import com.android.launcher3.uioverrides.QuickstepLauncher
import kotlin.math.roundToInt

/** The home screen a view belongs to. Throws where there is none, as in the taskbar and in previews. */
val Context.launcher: QuickstepLauncher
    get() {
        var at: Context? = this
        while (at is ContextWrapper) {
            if (at is QuickstepLauncher) return at
            at = at.baseContext
        }
        error("Not in the launcher")
    }

/** Every app in the drawer has one. */
fun AppInfo.toComponentKey(): ComponentKey = componentKey!!

fun Context.isDefaultLauncher(): Boolean = getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true

/** Any drawable as a picture for Compose, which only reads some kinds itself. */
@Composable
fun rememberDrawablePainter(drawable: Drawable?): Painter = remember(drawable) { DrawablePainter(drawable?.mutate()) }

private class DrawablePainter(private val drawable: Drawable?) : Painter(), RememberObserver {
    private var changes by mutableIntStateOf(0)

    private val callback =
        object : Drawable.Callback {
            private val handler = Handler(Looper.getMainLooper())

            override fun invalidateDrawable(who: Drawable) {
                changes++
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) {
                handler.postAtTime(what, time)
            }

            override fun unscheduleDrawable(who: Drawable, what: Runnable) = handler.removeCallbacks(what)
        }

    override val intrinsicSize: Size
        get() =
            if (drawable == null || drawable.intrinsicWidth <= 0 || drawable.intrinsicHeight <= 0) Size.Unspecified
            else Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())

    override fun onRemembered() {
        drawable?.callback = callback
        drawable?.setVisible(true, true)
        (drawable as? Animatable)?.start()
    }

    override fun onAbandoned() = onForgotten()

    override fun onForgotten() {
        (drawable as? Animatable)?.stop()
        drawable?.setVisible(false, false)
        drawable?.callback = null
    }

    override fun applyAlpha(alpha: Float): Boolean {
        drawable?.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        return true
    }

    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean {
        drawable?.colorFilter = colorFilter?.asAndroidColorFilter()
        return true
    }

    override fun applyLayoutDirection(layoutDirection: LayoutDirection): Boolean =
        drawable?.setLayoutDirection(if (layoutDirection == LayoutDirection.Rtl) 1 else 0) ?: false

    override fun DrawScope.onDraw() {
        changes
        drawIntoCanvas { canvas ->
            drawable?.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            drawable?.draw(canvas.nativeCanvas)
        }
    }
}
