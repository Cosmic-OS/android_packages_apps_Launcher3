package app.cosmic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicEnv
import app.cosmic.core.CosmicTheme
import app.cosmic.core.Stage
import com.android.launcher3.R

/**
 * The living wallpaper is part of most themes. Leaving it shows the result behind this card, which says what
 * goes, what stays, and offers to keep the centrepiece or go back.
 */
object StageCard {

    fun show(env: CosmicEnv, theme: CosmicTheme, stage: Stage, back: () -> Unit, keep: (Boolean) -> Unit) {
        val sheet = env.sheet
        env.sheet = null
        CosmicOverlay.show(env.launcher, "stage") { overlay, shown ->
            val colors = LocalSheet.current
            fun goBack() {
                back()
                overlay.close(true)
                env.sheet = sheet
            }
            overlay.onBack = {
                goBack()
                true
            }
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } })
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(14.dp).widthIn(max = 520.dp).fillMaxWidth()
                    .graphicsLayer {
                        translationY = (1 - shown()) * size.height * 0.4f
                        alpha = shown().coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(30.dp)).background(colors.sheet).padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 14.dp),
            ) {
                Label(stringResource(stage.title), 24.sp, colors.ink, Modifier.padding(bottom = 10.dp).semantics { heading() }, maxLines = 2)
                stage.goes.forEach { Line("x", stringResource(it), Color(0xFFFF8F80)) }
                Line("tick", stringResource(R.string.cosmic_stage_stays, stringResource(stage.stays)), colors.accent)
                Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(6.dp)) {
                    stage.keep?.let {
                        Choice(stringResource(it), true) {
                            keep(true)
                            overlay.close(true)
                        }
                    }
                    Choice(stringResource(R.string.cosmic_stage_anyway), stage.keep == null) {
                        keep(false)
                        overlay.close(true)
                    }
                    Choice(stringResource(R.string.cosmic_stage_back), false, ::goBack)
                }
            }
        }
    }

    @Composable
    private fun Line(icon: String, text: String, color: Color) =
        Row(Modifier.padding(vertical = 5.dp), Arrangement.spacedBy(12.dp)) {
            Box(Modifier.padding(top = 3.dp)) { Drawn(icon, 17.dp, color, stroke = 2f) }
            Label(text, 16.sp, LocalSheet.current.ink, maxLines = 4, lineHeight = 22.sp)
        }

    @Composable
    private fun Choice(text: String, main: Boolean, onClick: () -> Unit) {
        val colors = LocalSheet.current
        Box(
            Modifier.fillMaxWidth().pressable(onClick = onClick).heightIn(min = 50.dp).clip(CircleShape)
                .background(if (main) colors.accent else Color.Transparent).padding(horizontal = 16.dp),
            Alignment.Center,
        ) { Label(text, 16.sp, if (main) colors.onAccent else colors.ink, weight = if (main) FontWeight.Medium else FontWeight.Normal, maxLines = 2) }
    }
}
