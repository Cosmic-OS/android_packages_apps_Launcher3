package app.cosmic.home

import com.android.launcher3.Utilities
import app.cosmic.ui.HomeMenu
import app.cosmic.theme.PlainFirstPage
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import app.cosmic.core.Column
import app.cosmic.ui.ScreenPlace
import app.cosmic.ui.LocalScreen
import androidx.compose.ui.unit.IntOffset
import android.view.View
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalDensity
import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import app.cosmic.core.CosmicSurface
import app.cosmic.core.LocalSkin
import app.cosmic.core.ThemePart
import app.cosmic.ui.LocalTextShadow
import app.cosmic.ui.PartMenu
import app.cosmic.ui.Piece
import app.cosmic.ui.PictureShadow
import app.cosmic.ui.inside
import app.cosmic.base.launcher
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What a theme puts on its page [index]. It lies under the icons, in the same place: touches on what is
 * drawn here stay here, the rest go to the page. Which cells it covers is up to
 * [app.cosmic.core.ThemePages].
 */
@SuppressLint("ViewConstructor")
class ThemePageView(context: Context, private val index: Int) : AbstractComposeView(context) {

    private var screen by mutableStateOf(ScreenPlace(0, 0, IntOffset.Zero))

    init {
        addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ ->
            val layer = context.launcher.dragLayer
            val twoPages = context.launcher.deviceProfile.deviceProperties.isTwoPanels
            var x = left
            var y = top
            var above = parent
            while (above is View && above !== layer) {
                // The pages lie in a row, and the first is what counts.
                x += above.left
                y += above.top
                above = above.parent
            }
            screen = ScreenPlace(
                layer.width, layer.height, IntOffset(if (twoPages) x else beside(layer.width), y),
                Column.of(layer.width.toFloat(), layer.height.toFloat(), twoPages),
            )
        }
    }

    /** Where the page begins on a screen [wide] pixels wide. It is in the middle of what a rail leaves free. */
    private fun beside(wide: Int): Int {
        val dock = context.launcher.deviceProfile.cosmicDock?.takeIf { it.rail } ?: return (wide - width) / 2
        val rail = Utilities.dpToPx(dock.railWidth)
        return (wide - width - rail) / 2 + if (dock.left) rail else 0
    }

    @Composable
    override fun Content() = CosmicSurface(context.launcher.cosmicHome.env) {
        val skin = LocalSkin.current
        if (skin.theme.plain) return@CosmicSurface
        val shadow = if (skin.overPicture && skin.palette.dark) PictureShadow else null
        // Things are where they would be if the view ended with the page.
        Box(Modifier.fillMaxSize().padding(bottom = with(LocalDensity.current) { reachOf(parent as View).toDp() })) {
            if (index == 0) {
                Box(Modifier.fillMaxSize()) {
                    skin.taken.forEach { Box(Modifier.inside(it).held(null)) }
                    CompositionLocalProvider(LocalTextShadow provides shadow, LocalScreen provides screen) {
                        if (skin.look.mark) skin.theme.FirstPage() else PlainFirstPage()
                    }
                }
            }
            ThemePart.entries.filter { it in skin.parts }.forEach { part ->
                val place = skin.placeOf(part)
                if (place.page == index) {
                    key(part) { Box(Modifier.inside(place.area).held(part)) { Piece(PieceKind.of(part)) } }
                }
            }
        }
    }

    /** Holding a part says what it is and offers to hide it. Null is what the theme itself needs, where the home menu opens. */
    private fun Modifier.held(part: ThemePart?): Modifier = composed {
        val view = LocalView.current
        val name = stringResource(LocalSkin.current.theme.nameRes)
        var place by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
        val open by rememberUpdatedState { at: Offset ->
            val corner = IntArray(2).also(view::getLocationInWindow)
            val inside = place?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
            val finger = Offset(corner[0].toFloat(), corner[1].toFloat()) + inside + at
            if (part == null) HomeMenu.show(context.launcher, finger.x, finger.y) else PartMenu.show(context.launcher, part, finger)
        }
        onGloballyPositioned { place = it }
            .semantics {
                if (part == null) contentDescription = name
                onLongClick {
                    open(Offset.Zero)
                    true
                }
            }
            .pointerInput(part) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val ended = withTimeoutOrNull(HOLD_MS) {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Final).changes.first()
                            if (!change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                        }
                    }
                    if (ended != null) return@awaitEachGesture
                    view.parent.requestDisallowInterceptTouchEvent(true)
                    open(down.position)
                    // The rest of this touch is nobody else's, or lifting the finger would press something.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
    }

    companion object {
        const val HOLD_MS = 430L

        /** How far there is nothing but the theme below [page], down to the dock. */
        @JvmStatic
        fun reachOf(page: View): Int {
            val profile = page.context.launcher.deviceProfile
            if (profile.cosmicDock == null || profile.cosmicDock?.rail == true || profile.deviceProperties.isLandscape) return 0
            return (profile.workspaceProfile.workspacePadding.bottom + page.paddingBottom - profile.hotseatProfile.barSizePx).coerceAtLeast(0)
        }
    }
}
