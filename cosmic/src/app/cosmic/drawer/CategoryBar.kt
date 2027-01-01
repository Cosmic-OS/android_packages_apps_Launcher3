package app.cosmic.drawer

import android.annotation.SuppressLint
import android.widget.RelativeLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicStore
import app.cosmic.core.Jost
import app.cosmic.glass.GlassKind
import app.cosmic.glass.LocalBackdrop
import app.cosmic.glass.glass
import app.cosmic.ui.Label
import app.cosmic.ui.LocalFont
import app.cosmic.ui.Springs
import app.cosmic.ui.pressable
import app.cosmic.ui.readable
import com.android.launcher3.R
import com.android.launcher3.uioverrides.QuickstepLauncher

/** The categories in a pill of glass. They share its width for as long as they fit, and slide when there are more. */
@SuppressLint("ViewConstructor")
class CategoryBar(private val launcher: QuickstepLauncher, private val drawer: CosmicDrawer) : AbstractComposeView(launcher) {
    init {
        layoutParams = RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.WRAP_CONTENT)
    }

    @Composable
    override fun Content() = CompositionLocalProvider(LocalFont provides Jost, LocalBackdrop provides launcher.cosmicHome.env.backdrop) {
        val skin by CosmicStore.get(launcher).skin.collectAsState()
        val row = rememberScrollState()
        LaunchedEffect(drawer.category) { if (drawer.category.isEmpty()) row.animateScrollTo(0) }
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(horizontal = 17.dp).height(HEIGHT.dp).glass(24.dp, skin.palette.sheet, GlassKind.CHIP, skin.look.glass)
                .clip(CircleShape).padding(4.dp),
        ) {
            val least = maxWidth / minOf(5, drawer.shown.size + 1)
            Row(Modifier.horizontalScroll(row)) {
                Chip(stringResource(R.string.cosmic_category_every), least, drawer.category.isEmpty()) { drawer.choose("") }
                drawer.shown.forEach { id ->
                    Chip(drawer.categories.nameOf(id), least, drawer.category == id) { drawer.choose(if (drawer.category == id) "" else id) }
                }
            }
        }
    }

    @Composable
    private fun Chip(name: String, least: Dp, on: Boolean, onClick: () -> Unit) {
        val palette = CosmicStore.get(launcher).skin.collectAsState().value.palette
        val ground by animateColorAsState(if (on) palette.accent else palette.accent.copy(alpha = 0f), Springs.effects(), label = "category")
        Box(
            Modifier.pressable(0.94f, Role.Tab, onClick = onClick).semantics { selected = on }
                .fillMaxHeight().widthIn(min = least).clip(CircleShape).background(ground).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Label(name, 15.sp, if (on) palette.accent.readable() else palette.ink, weight = FontWeight.Medium) }
    }

    companion object {
        const val HEIGHT = 50
    }
}
