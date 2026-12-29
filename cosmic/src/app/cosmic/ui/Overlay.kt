package app.cosmic.ui

import android.annotation.SuppressLint
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicSurface
import app.cosmic.core.Jost
import app.cosmic.core.LocalSkin
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.R
import com.android.launcher3.util.SystemUiController
import com.android.launcher3.views.BaseDragLayer

/** Cosmic's movement: how stiff and how damped each kind of spring is. */
object Springs {
    fun <T> spatial() = spring<T>(stiffness = 380f, dampingRatio = 0.8f)
    fun <T> fast() = spring<T>(stiffness = 800f, dampingRatio = 0.6f)
    fun <T> slow() = spring<T>(stiffness = 200f, dampingRatio = 0.8f)
    fun <T> travel() = spring<T>(stiffness = 60f, dampingRatio = 0.95f)
    fun <T> effects() = spring<T>(stiffness = 1600f, dampingRatio = 1f)
}

/**
 * Something of Cosmic's over the home screen, as one of the launcher's own floating views. So Back and
 * Home close it, and what is held in it can be carried onto a page, which a dialog could not do.
 */
@SuppressLint("ViewConstructor")
class CosmicOverlay private constructor(
    val launcher: QuickstepLauncher,
    private val name: String,
    private val onClosed: () -> Unit,
) : AbstractFloatingView(launcher, null) {

    private var showing by mutableStateOf(true)

    /** Set to deal with Back first, as an overlay with something open inside it does. True means it did. */
    var onBack: (() -> Boolean)? = null

    fun interface Content {
        @Composable
        fun BoxScope.Draw(overlay: CosmicOverlay, shown: () -> Float)
    }

    private fun open(content: @Composable BoxScope.(shown: () -> Float) -> Unit) {
        val view = ComposeView(launcher)
        view.setContent {
            CosmicSurface(launcher.cosmicHome.env) {
                CompositionLocalProvider(LocalFont provides Jost, LocalSheet provides SheetColors.of(LocalSkin.current.palette)) {
                    val shown = remember { Animatable(0f) }
                    LaunchedEffect(showing) {
                        shown.animateTo(if (showing) 1f else 0f, if (showing) Springs.spatial() else Springs.effects())
                        if (!showing) detach()
                    }
                    Box(Modifier.fillMaxSize()) { content { shown.value } }
                }
            }
        }
        addView(view, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        layoutParams = BaseDragLayer.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { ignoreInsets = true }
        mIsOpen = true
        launcher.dragLayer.addView(this)
        // Overlays are dark or cover the bars, so the bars' icons turn light.
        launcher.systemUiController?.updateUiState(
            SystemUiController.UI_STATE_WIDGET_BOTTOM_SHEET,
            SystemUiController.FLAG_DARK_NAV or SystemUiController.FLAG_DARK_STATUS,
        )
    }

    override fun handleClose(animate: Boolean) {
        if (!mIsOpen) return
        launcher.hideKeyboard()
        launcher.systemUiController?.updateUiState(SystemUiController.UI_STATE_WIDGET_BOTTOM_SHEET, 0)
        onClosed()
        if (animate) {
            showing = false
            // In case the launcher is left before the last frame is drawn.
            postDelayed(::detach, 700)
        } else {
            detach()
        }
    }

    private fun detach() {
        (parent as? BaseDragLayer<*>)?.removeView(this)
    }

    override fun onBackInvoked() {
        if (onBack?.invoke() != true) super.onBackInvoked()
    }

    override fun isOfType(type: Int) = type and TYPE_COSMIC != 0

    /** Everything inside takes its own touches. Once closed, touches go to what is behind. */
    override fun dispatchTouchEvent(event: android.view.MotionEvent) = mIsOpen && super.dispatchTouchEvent(event)

    override fun onControllerInterceptTouchEvent(event: android.view.MotionEvent) = false

    companion object {
        /** Opens an overlay called [name], in place of one of the same name. */
        fun show(
            launcher: QuickstepLauncher,
            name: String,
            onClosed: () -> Unit = {},
            content: @Composable BoxScope.(overlay: CosmicOverlay, shown: () -> Float) -> Unit,
        ): CosmicOverlay {
            find(launcher, name)?.close(false)
            val overlay = CosmicOverlay(launcher, name, onClosed)
            overlay.open { shown -> content(overlay, shown) }
            return overlay
        }

        fun find(launcher: QuickstepLauncher, name: String): CosmicOverlay? {
            val layer = launcher.dragLayer
            return (0 until layer.childCount).map(layer::getChildAt)
                .firstOrNull { it is CosmicOverlay && it.isOpen && it.name == name } as CosmicOverlay?
        }
    }
}

/** A panel along the bottom of an overlay, with a title and a way to close it. */
@Composable
fun BoxScope.OverlaySheet(
    overlay: CosmicOverlay,
    shown: () -> Float,
    title: String?,
    onClose: () -> Unit = { overlay.close(true) },
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalSheet.current
    Box(
        Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = (shown() * 0.35f).coerceIn(0f, 1f)) }
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    )
    Column(
        Modifier.align(Alignment.BottomCenter)
            .graphicsLayer { translationY = (1f - shown()) * size.height }
            .widthIn(max = 520.dp).fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
            .background(colors.sheet)
            .pointerInput(Unit) { detectTapGestures { } }
            .navigationBarsPadding().imePadding()
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(title, 21.sp, colors.ink, Modifier.weight(1f), weight = FontWeight.Normal, maxLines = 2)
                RoundTap("x", stringResource(R.string.cosmic_close)) { onClose() }
            }
        }
        content()
    }
}

/** One line of a small menu: a drawing and what it does. */
@Composable
fun OverlayChoice(icon: String, name: String, onClick: () -> Unit) = Row(
    Modifier.pressable(0.98f, onClick = onClick).fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Drawn(icon, 19.dp, LocalSheet.current.ink)
    Label(name, 16.sp, LocalSheet.current.ink, maxLines = 2)
}

/** A small round button with one of Cosmic's drawings. */
@Composable
fun RoundTap(name: String, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = LocalSheet.current
    Box(
        modifier.pressable(0.9f, onClick = onClick).size(40.dp).clip(CircleShape).background(colors.raised),
        contentAlignment = Alignment.Center,
    ) { Drawn(name, 18.dp, colors.ink, description = description) }
}
