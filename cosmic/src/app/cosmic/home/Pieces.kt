package app.cosmic.home

import android.annotation.SuppressLint
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.unit.dp
import app.cosmic.core.CosmicSurface
import app.cosmic.core.LocalSkin
import app.cosmic.core.ThemePart
import app.cosmic.ui.Piece
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.launcher
import com.android.launcher3.R

/**
 * The widgets Cosmic draws itself, in the active theme. They are ordinary home screen widgets in
 * every other way: placed from the widget list, any number to a page, moved, resized and removed.
 *
 * Saved layouts refer to [id], and widget ids follow the order here, so only ever add to the end.
 */
enum class PieceKind(
    val id: String,
    @StringRes val label: Int,
    val width: Int,
    val height: Int,
    val minWidth: Int = 2,
    val minHeight: Int = 1,
) {
    CLOCK("clock", R.string.cosmic_piece_clock, 4, 2),
    WEATHER("weather", R.string.cosmic_kind_weather, 4, 3),
    TASKS("tasks", R.string.cosmic_kind_todo, 2, 2),
    AGENDA("agenda", R.string.cosmic_kind_calendar, 2, 2),
    MUSIC("music", R.string.cosmic_kind_media, 4, 1),
    NOTES("notes", R.string.cosmic_kind_notes, 2, 2),
    SEARCH("search", R.string.cosmic_piece_search, 4, 1, minWidth = 1),
    ;

    /** The part of a theme that shows the same. The clock is no part: it is always there. */
    val part: ThemePart? get() = ThemePart.entries.firstOrNull { of(it) == this }

    fun component(context: Context) = ComponentName(context.packageName, CLS_CUSTOM_WIDGET_PREFIX + "cosmic." + id)

    companion object {
        private const val CLS_CUSTOM_WIDGET_PREFIX = "#custom-widget-"

        @JvmStatic
        fun of(provider: ComponentName): PieceKind? =
            entries.firstOrNull { provider.className == CLS_CUSTOM_WIDGET_PREFIX + "cosmic." + it.id }

        fun of(part: ThemePart): PieceKind = when (part) {
            ThemePart.WEATHER -> WEATHER
            ThemePart.SEARCH -> SEARCH
            ThemePart.TODO -> TASKS
            ThemePart.CALENDAR -> AGENDA
            ThemePart.MUSIC -> MUSIC
            ThemePart.NOTES -> NOTES
        }

        /** Fills in what the widget list shows about a piece. */
        @JvmStatic
        @Suppress("DEPRECATION")
        fun describe(info: AppWidgetProviderInfo, kind: PieceKind, context: Context) {
            info.label = context.getString(kind.label)
            info.icon = 0
            info.previewImage = 0
            info.previewLayout = 0
            info.initialLayout = 0
            info.initialKeyguardLayout = 0
            info.descriptionRes = 0
            info.configure = null
            info.widgetFeatures = 0
            info.widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
            info.resizeMode = AppWidgetProviderInfo.RESIZE_BOTH
        }

        /**
         * What fills a piece's widget frame. A [preview] stands on the theme's background, for the widget list.
         *
         * Settings and backups draw a small picture of the home screen with no launcher behind it, and
         * sometimes no window either. Compose can't draw without one, so the frame stays empty there.
         */
        @JvmStatic
        fun newView(context: Context, kind: PieceKind, preview: Boolean): View {
            val launcher: QuickstepLauncher? = runCatching { context.launcher }.getOrNull()
            return if (launcher == null) View(context) else PieceView(context, kind, preview)
        }
    }
}

@SuppressLint("ViewConstructor")
private class PieceView(
    context: Context,
    private val kind: PieceKind,
    private val preview: Boolean,
) : AbstractComposeView(context) {

    init {
        // Together these tell the launcher not to round this widget's corners; the theme does that.
        id = android.R.id.background
        outlineProvider = null
        clipToOutline = true
    }

    @Composable
    override fun Content() {
        CosmicSurface(context.launcher.cosmicHome.env) {
            if (preview) {
                val base = LocalSkin.current.palette.base
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(base)) { Piece(kind) }
            } else {
                Piece(kind)
            }
        }
    }
}
