package app.cosmic.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.android.launcher3.uioverrides.QuickstepLauncher
import app.cosmic.base.launcher
import com.android.launcher3.CellLayout
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.util.GridOccupancy

/** What a page or the dock shows while something is carried: the free cells, and where it would land. */
class GridCells private constructor(private val context: Context) {

    private val dp = context.resources.displayMetrics.density
    private val corner = 16 * dp
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dashes = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * dp
        pathEffect = DashPathEffect(floatArrayOf(4 * dp, 4 * dp), 0f)
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * dp
    }
    private val cell = Rect()
    private val box = RectF()

    /** [shown] fades the free cells in and out; [alphas] do so for each of the places in [landings]. */
    fun draw(
        canvas: Canvas,
        page: CellLayout,
        used: GridOccupancy,
        shown: Float,
        landings: Array<CellLayoutLayoutParams>,
        alphas: FloatArray,
    ) {
        if (shown <= 0f && alphas.all { it <= 0f }) return
        val ink = CosmicHome.ink(context)
        val accent = CosmicHome.accent(context)
        if (shown > 0f) {
            fill.color = ink
            fill.alpha = (0.06f * 255 * shown).toInt()
            dashes.color = ink
            dashes.alpha = (0.62f * 255 * shown).toInt()
            for (y in 0 until page.countY) {
                for (x in 0 until page.countX) {
                    if (used.cells[x][y]) continue
                    page.cellToRect(x, y, 1, 1, cell)
                    outline()
                    canvas.drawRoundRect(box, corner, corner, fill)
                    canvas.drawRoundRect(box, corner, corner, dashes)
                }
            }
        }
        landings.forEachIndexed { index, place ->
            val alpha = (alphas[index] / 255f).coerceIn(0f, 1f)
            if (alpha <= 0f) return@forEachIndexed
            page.cellToRect(place.cellX, place.cellY, place.cellHSpan, place.cellVSpan, cell)
            outline()
            fill.color = accent
            fill.alpha = (0.38f * 255 * alpha).toInt()
            line.color = accent
            line.alpha = (255 * alpha).toInt()
            canvas.drawRoundRect(box, corner, corner, fill)
            canvas.drawRoundRect(box, corner, corner, line)
        }
    }

    private fun outline() {
        box.set(cell)
        box.inset(4 * dp, 4 * dp)
    }

    companion object {
        /** Null where there is no home screen, as in the small pictures of one that settings draw. */
        @JvmStatic
        fun of(context: Context): GridCells? {
            val launcher: QuickstepLauncher? = runCatching { context.launcher }.getOrNull()
            return launcher?.let { GridCells(context) }
        }
    }
}
