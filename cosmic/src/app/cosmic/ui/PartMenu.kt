package app.cosmic.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicSheet
import app.cosmic.core.LocalSkin
import app.cosmic.core.ThemePart
import app.cosmic.home.PieceKind
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.R

/** What holding one of a theme's own parts opens. */
object PartMenu {

    /** [at] is where the finger is. */
    fun show(launcher: QuickstepLauncher, part: ThemePart, at: Offset) {
        val edits = launcher.cosmicHome.edits
        launcher.dragLayer.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (edits.isLocked) return edits.say(R.string.cosmic_locked)
        CosmicOverlay.show(launcher, "part") { overlay, shown ->
            val colors = LocalSheet.current
            val theme = stringResource(LocalSkin.current.theme.nameRes)
            var tall by remember { mutableIntStateOf(0) }
            Box(
                Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 0.3f * shown().coerceIn(0f, 1f)) }
                    .pointerInput(Unit) { detectTapGestures { overlay.close(true) } },
            )
            Column(
                Modifier
                    .offset {
                        val wide = WIDTH.roundToPx()
                        val edge = 14.dp.roundToPx()
                        val above = at.y - tall - 26.dp.toPx()
                        val low = launcher.dragLayer.height - tall - 40.dp.roundToPx()
                        IntOffset(
                            (at.x - wide / 2).toInt().coerceIn(edge, (launcher.dragLayer.width - wide - edge).coerceAtLeast(edge)),
                            (if (above > 60.dp.toPx()) above else at.y + 26.dp.toPx()).toInt().coerceAtMost(low.coerceAtLeast(0)),
                        )
                    }
                    .onSizeChanged { tall = it.height }
                    .graphicsLayer {
                        alpha = shown().coerceIn(0f, 1f)
                        scaleX = 0.8f + 0.2f * shown()
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(0.5f, if (at.y > tall) 1f else 0f)
                    }
                    .width(WIDTH).clip(RoundedCornerShape(24.dp)).background(colors.sheet).padding(8.dp),
            ) {
                Label(
                    stringResource(PieceKind.of(part).label), 16.sp, colors.ink,
                    Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp), weight = FontWeight.Medium,
                )
                Label(
                    stringResource(R.string.cosmic_part_of, theme), 13.5.sp, colors.muted,
                    Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 6.dp), maxLines = 3,
                )
                OverlayChoice("x", stringResource(R.string.cosmic_part_hide)) {
                    overlay.close(true)
                    edits.showPart(part, false)
                }
                OverlayChoice("tune", stringResource(R.string.cosmic_customise_theme, theme)) {
                    overlay.close(true)
                    launcher.cosmicHome.env.sheet = CosmicSheet.Customise(CosmicSheet.Customise.PARTS)
                }
            }
        }
    }

    private val WIDTH = 272.dp
}
