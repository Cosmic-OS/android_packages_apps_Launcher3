package app.cosmic.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser

/** Cosmic's own line drawings: on its menus, and to give an app instead of its icon. Each is 24 by 24. */
object Drawings {

    /** Those offered for an app, in this order. Saved with what was changed, so names must stay. */
    val forApps = listOf(
        "chat", "web", "photo", "mail", "cal", "map", "phone", "cam", "note", "play", "cart", "bolt", "moon", "sun", "cloud", "clock",
        "world", "star", "drop", "pen", "case", "key", "book", "heart", "person", "folder", "game", "mic", "news", "wallet", "ticket",
        "run", "radio", "house",
    )

    fun has(name: String) = name in data

    fun path(name: String): Path = PathParser.createPathFromPathData(data.getValue(name))

    /** Draws [name] in a square of [size], for icons that are bitmaps. */
    fun draw(canvas: Canvas, name: String, size: Float, color: Int, stroke: Float = 1.7f) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.save()
        canvas.scale(size / 24f, size / 24f)
        canvas.drawPath(path(name), paint)
        canvas.restore()
    }

    private val data = mapOf(
        "chat" to "M4 5h16v11H11l-4 4v-4H4z",
        "web" to "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM3.5 12h17M12 3.5c5 5 5 12 0 17M12 3.5c-5 5-5 12 0 17",
        "photo" to "M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1 -3 3h-10a3 3 0 0 1 -3 -3v-10a3 3 0 0 1 3 -3zM4 16l5-5 4 4 3-3 4 4",
        "mail" to "M5.5 5.5h13a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2zM4 7l8 6 8-6",
        "cal" to "M6.5 5h11a2.5 2.5 0 0 1 2.5 2.5v10a2.5 2.5 0 0 1 -2.5 2.5h-11a2.5 2.5 0 0 1 -2.5 -2.5v-10a2.5 2.5 0 0 1 2.5 -2.5zM4 10h16M8.5 3v4M15.5 3v4",
        "map" to "M12 21s-6.5-6.3-6.5-11a6.5 6.5 0 0 1 13 0c0 4.7-6.5 11-6.5 11zM9.7 10a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0z",
        "phone" to "M6 4h3.5l1.5 4-2 1.5a11 11 0 0 0 5.5 5.5l1.5-2 4 1.5V18a2 2 0 0 1-2 2A14 14 0 0 1 4 6a2 2 0 0 1 2-2z",
        "cam" to "M4 8h3.5L9 5.5h6L16.5 8H20v11H4zM8.7 13a3.3 3.3 0 1 0 6.6 0a3.3 3.3 0 1 0 -6.6 0z",
        "note" to "M9 18V6l10-2v12M4 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM14 16a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z",
        "play" to "M8 5l11 7-11 7z",
        "next" to "M6 6l8 6-8 6zM18 6v12",
        "cart" to "M4 5h2.5l2 10h9l2-7H7.5M8.7 19a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0zM15.2 19a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z",
        "bolt" to "M13 3L5 14h6l-1 7 8-11h-6z",
        "grid" to "M5 5h5.5v5.5h-5.5zM13.5 5h5.5v5.5h-5.5zM5 13.5h5.5v5.5h-5.5zM13.5 13.5h5.5v5.5h-5.5z",
        "moon" to "M19 14.5A8 8 0 0 1 9.5 5 7.5 7.5 0 1 0 19 14.5z",
        "sun" to "M8.2 12a3.8 3.8 0 1 0 7.6 0a3.8 3.8 0 1 0 -7.6 0zM12 4v2M12 18v2M4 12h2M18 12h2M6.3 6.3l1.4 1.4M16.3 16.3l1.4 1.4M17.7 6.3l-1.4 1.4M7.7 16.3l-1.4 1.4",
        "cloud" to "M7.5 18a4 4 0 0 1-.3-8A5 5 0 0 1 17 10.5a3.8 3.8 0 0 1-.5 7.5z",
        "plus" to "M12 5v14M5 12h14",
        "x" to "M6 6l12 12M18 6L6 18",
        "find" to "M5 11a6 6 0 1 0 12 0a6 6 0 1 0 -12 0zM15.5 15.5L20 20",
        "tick" to "M5 12.5l4.5 4.5L19 7.5",
        "clock" to "M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0zM12 7.5V12l3 2",
        "world" to "M7 12a5 5 0 1 0 10 0a5 5 0 1 0 -10 0zM5.5 15.5c-3 2.5-2.5 4 1.5 2.8s9-4.3 11-7 1.2-4-2-3.3",
        "star" to "M12 4c.6 5 3 7.4 8 8-5 .6-7.4 3-8 8-.6-5-3-7.4-8-8 5-.6 7.4-3 8-8z",
        "parts" to "M6 4h3a2 2 0 0 1 2 2v5a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-5a2 2 0 0 1 2 -2zM15 4h3a2 2 0 0 1 2 2v1a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-1a2 2 0 0 1 2 -2zM15 11h3a2 2 0 0 1 2 2v5a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-5a2 2 0 0 1 2 -2zM6 15h3a2 2 0 0 1 2 2v1a2 2 0 0 1 -2 2h-3a2 2 0 0 1 -2 -2v-1a2 2 0 0 1 2 -2z",
        "drop" to "M12 4s6 6.3 6 10.3a6 6 0 0 1-12 0C6 10.3 12 4 12 4z",
        "dock" to "M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1 -3 3h-10a3 3 0 0 1 -3 -3v-10a3 3 0 0 1 3 -3zM7.5 16.5h9",
        "gear" to "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0zM12 4v3M12 17v3M4 12h3M17 12h3M6.3 6.3l2.1 2.1M15.6 15.6l2.1 2.1M17.7 6.3l-2.1 2.1M8.4 15.6l-2.1 2.1",
        "list" to "M9 7h11M9 12h11M9 17h11M4.5 7h.1M4.5 12h.1M4.5 17h.1",
        "pen" to "M14 5l5 5-9 9H5v-5z",
        "screen" to "M9.5 3h5a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-5a3 3 0 0 1 -3 -3v-12a3 3 0 0 1 3 -3zM9.5 6h5M10.5 18h3",
        "swipe" to "M8.5 16.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0zM12 10V4M9 6.5L12 3.5l3 3",
        "case" to "M6.5 8h11a2.5 2.5 0 0 1 2.5 2.5v6a2.5 2.5 0 0 1 -2.5 2.5h-11a2.5 2.5 0 0 1 -2.5 -2.5v-6a2.5 2.5 0 0 1 2.5 -2.5zM9 8V5.5h6V8M4 13h16",
        "pages" to "M6 6h5a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-5a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2zM16 4.5h2a2 2 0 0 1 2 2V17",
        "widget" to "M6.5 4h11a2.5 2.5 0 0 1 2.5 2.5v3a2.5 2.5 0 0 1 -2.5 2.5h-11a2.5 2.5 0 0 1 -2.5 -2.5v-3a2.5 2.5 0 0 1 2.5 -2.5zM5.8 15h3.4a1.8 1.8 0 0 1 1.8 1.8v1.4a1.8 1.8 0 0 1 -1.8 1.8h-3.4a1.8 1.8 0 0 1 -1.8 -1.8v-1.4a1.8 1.8 0 0 1 1.8 -1.8zM15.8 15h2.4a1.8 1.8 0 0 1 1.8 1.8v1.4a1.8 1.8 0 0 1 -1.8 1.8h-2.4a1.8 1.8 0 0 1 -1.8 -1.8v-1.4a1.8 1.8 0 0 1 1.8 -1.8z",
        "tune" to "M4 8h9M18 8h2M4 16h3M12 16h8M13.2 8a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0zM7.2 16a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0z",
        "house" to "M4.5 11L12 4.5 19.5 11v8.5h-5V14h-5v5.5h-5z",
        "up" to "M5 14.5l7-7 7 7",
        "down" to "M5 9.5l7 7 7-7",
        "back" to "M14.5 5l-7 7 7 7",
        "more" to "M9.5 5l7 7-7 7",
        "pause" to "M8.5 5v14M15.5 5v14",
        "key" to "M4 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM12 12h8.5M17 12v3.5",
        "book" to "M12 6.5C9.5 5 7 5 4 5.5v13c3-.5 5.5-.5 8 1 2.5-1.5 5-1.5 8-1v-13c-3-.5-5.5-.5-8 1zM12 6.5v13",
        "heart" to "M12 19.5S4.5 15 4.5 9.5a3.8 3.8 0 0 1 7.5-1 3.8 3.8 0 0 1 7.5 1C19.5 15 12 19.5 12 19.5z",
        "calc" to "M8 4h8a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-8a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5zM9 8h6M9 12.5h.1M12 12.5h.1M15 12.5h.1M9 16h.1M12 16h.1M15 16h.1",
        "person" to "M8.5 8.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0zM5 19.5c1-4 4-5 7-5s6 1 7 5",
        "folder" to "M4 6.5h5.5l2 2.5H20v10H4z",
        "game" to "M7.5 8h9a4.5 4.5 0 0 1 4 6.5c-1 3-3.5 2.5-5 .5h-7c-1.5 2-4 2.5-5-.5A4.5 4.5 0 0 1 7.5 8zM8.5 10.5v3M7 12h3M15.5 12h.1",
        "mic" to "M12 4h0a3 3 0 0 1 3 3v4a3 3 0 0 1 -3 3h0a3 3 0 0 1 -3 -3v-4a3 3 0 0 1 3 -3zM6 11.5a6 6 0 0 0 12 0M12 17.5V20",
        "news" to "M4 5.5h13V19H5.5A1.5 1.5 0 0 1 4 17.5zM17 9h3v8.5a1.5 1.5 0 0 1-3 0M7 9h7M7 12h7M7 15h4",
        "wallet" to "M4 7.5h14.5v11H4zM4 7.5L15 4.5v3M15 13h3.5",
        "ticket" to "M4 7h16v3.5a1.8 1.8 0 0 0 0 3.5V17H4v-3a1.8 1.8 0 0 0 0-3.5zM14 7v10",
        "run" to "M12.4 5a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0zM7 11l4-3 3.5 2 3 1M11 8l-1 6 4 2 .5 4M10 14l-4 4",
        "radio" to "M6.5 8.5h11a2.5 2.5 0 0 1 2.5 2.5v6a2.5 2.5 0 0 1 -2.5 2.5h-11a2.5 2.5 0 0 1 -2.5 -2.5v-6a2.5 2.5 0 0 1 2.5 -2.5zM7 8.5L17 4M6.5 14a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM15 12.5h2M15 15.5h2",
        "talk" to "M4 6h9M8.5 4v2M11 6c-.5 4-3 6.5-6.5 8M6.5 9c1 2 2.5 3.5 5 4.5M12 20l4-9 4 9M13.5 17h5",
        "swap" to "M5 9h13l-3.5-3.5M19 15H6l3.5 3.5",
    )
}

@Composable
fun Drawn(
    name: String,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    description: String? = null,
    stroke: Float = 1.6f,
) {
    val path = remember(name) { Drawings.path(name).asComposePath() }
    val named = if (description == null) modifier else modifier.semantics { contentDescription = description }
    ComposeCanvas(named.size(size)) {
        scale(this.size.width / 24f, androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
