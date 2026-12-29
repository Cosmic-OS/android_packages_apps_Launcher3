package app.cosmic.core

/** A place on a page. Its edges are fractions of the page's width and height. */
data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Where a part stands: on the page with this index. */
class PartPlace(val page: Int, val area: Area)

/**
 * The room for icons on a theme's page, in dp on the screen of 390 by 844 that themes are drawn for.
 * On any other screen things keep their share of the page.
 */
class PageFrame(private val left: Float, private val top: Float, right: Float, bottom: Float) {
    val width = right - left
    val height = bottom - top

    /** A place given in dp on that screen. */
    fun area(left: Float, top: Float, right: Float, bottom: Float) = Area(
        ((left - this.left) / width).coerceIn(0f, 1f),
        ((top - this.top) / height).coerceIn(0f, 1f),
        ((right - this.left) / width).coerceIn(0f, 1f),
        ((bottom - this.top) / height).coerceIn(0f, 1f),
    )

    /** A place given in cells of a page of 4 by 6. */
    fun cells(page: Int, x: Int, y: Int, width: Int, height: Int) =
        PartPlace(page, Area(x / 4f, y / 6f, (x + width) / 4f, (y + height) / 6f))
}

/**
 * Which cells a theme's own things cover. They are drawn under the icons and are not items, so everything
 * that looks for room, with or without a page on the screen, has to ask here.
 */
object ThemePages {
    /** The first pages belong to the theme. They can't be moved or removed. */
    const val COUNT = 2

    /** Room around an icon that may be shared with a part. */
    private const val SIDE = 10f

    /** By column and row. Null when nothing is covered. */
    fun covered(skin: Skin, page: Int, columns: Int, rows: Int): Array<BooleanArray>? {
        val theme = skin.theme
        if (theme.plain || page !in 0 until COUNT) return null
        val places = skin.parts.map(skin::placeOf).filter { it.page == page }.map { it.area } + if (page == 0) skin.taken else emptyList()
        if (places.isEmpty()) return null
        val wide = theme.frame.width / columns
        val high = theme.frame.height / rows
        val sliver = maxOf(4f, 6 + (high - 78) / 2)
        fun overlap(from: Float, to: Float, size: Float, cell: Int, cellSize: Float) =
            minOf(to * size, (cell + 1) * cellSize) - maxOf(from * size, cell * cellSize)
        return Array(columns) { x ->
            BooleanArray(rows) { y ->
                places.any {
                    overlap(it.left, it.right, theme.frame.width, x, wide) > SIDE &&
                        overlap(it.top, it.bottom, theme.frame.height, y, high) > sliver
                }
            }
        }
    }
}
