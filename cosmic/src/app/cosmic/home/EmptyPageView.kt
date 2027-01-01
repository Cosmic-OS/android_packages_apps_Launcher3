package app.cosmic.home

import android.annotation.SuppressLint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.CosmicSurface
import app.cosmic.core.LocalSkin
import app.cosmic.glass.GlassKind
import app.cosmic.glass.glass
import app.cosmic.ui.AppPicker
import app.cosmic.ui.Drawn
import app.cosmic.ui.Label
import app.cosmic.ui.LocalTextShadow
import app.cosmic.ui.PictureShadow
import app.cosmic.ui.pressable
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.R
import com.android.launcher3.popup.WorkspaceLongPressOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember

/** What an empty page says, and three ways to start it. */
@SuppressLint("ViewConstructor")
class EmptyPageView(private val launcher: QuickstepLauncher, private val screenId: Int) : AbstractComposeView(launcher) {

    @Composable
    override fun Content() = CosmicSurface(launcher.cosmicHome.env) {
        val edits = launcher.cosmicHome.edits
        val seen by animateFloatAsState(if (edits.carrying) 0f else 1f, label = "prompt")
        val skin = LocalSkin.current
        // Launchpad stands on the phone's wallpaper, which the launcher has judged for its own labels.
        val ink = if (skin.theme.plain) Color(CosmicHome.ink(launcher)) else skin.palette.ink
        val overPicture = skin.theme.plain || skin.overPicture
        if (seen == 0f || edits.isLocked) return@CosmicSurface
        CompositionLocalProvider(LocalTextShadow provides PictureShadow.takeIf { overPicture && ink.luminance() > 0.5f }) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen }, contentAlignment = Alignment.Center) {
                Column(
                    Modifier.padding(horizontal = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Label(
                        stringResource(R.string.cosmic_empty_title), 30.sp, ink,
                        font = skin.display.family, tracking = 0.sp, maxLines = 2, align = TextAlign.Center,
                    )
                    Label(
                        stringResource(R.string.cosmic_empty_note), 16.sp, ink.copy(alpha = 0.85f),
                        Modifier.padding(bottom = 14.dp), maxLines = 4, align = TextAlign.Center,
                    )
                    Choice("widget", R.string.cosmic_menu_widgets, ink) { WorkspaceLongPressOptions.openWidgetPicker(launcher) }
                    Choice("grid", R.string.cosmic_menu_apps, ink) { AppPicker.showAdd(launcher) }
                    Choice("star", R.string.cosmic_empty_fill, ink) { edits.fill(screenId) }
                }
            }
        }
    }

    @Composable
    private fun Choice(icon: String, name: Int, ink: Color, onClick: () -> Unit) {
        val dark = ink.luminance() > 0.5f
        val touch = remember { MutableInteractionSource() }
        Row(
            Modifier.pressable(1f, touch = touch, onClick = onClick).width(206.dp).height(50.dp)
                .glass(25.dp, LocalSkin.current.palette.sheet, GlassKind.CHIP, LocalSkin.current.look.glass, plain = if (dark) Color(0xA60A0D14) else Color(0xA6FFFFFF), touch = touch)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Drawn(icon, 20.dp, ink)
            CompositionLocalProvider(LocalTextShadow provides null) { Label(stringResource(name), 16.sp, ink) }
        }
    }
}
