package app.cosmic.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.unit.dp
import app.cosmic.core.CosmicSurface
import app.cosmic.core.Skin
import app.cosmic.ui.SearchBar
import app.cosmic.base.launcher

/** The search bar above the dock, on every page. */
class DockSearch(context: Context) : AbstractComposeView(context) {
    @Composable
    override fun Content() {
        // Settings draws a small picture of the home screen, which has no launcher behind it.
        val env = runCatching { context.launcher.cosmicHome.env }.getOrNull() ?: return
        CosmicSurface(env) { SearchBar(Modifier.padding(horizontal = 5.dp)) }
    }
}
