package app.cosmic.icons

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.core.graphics.PathParser
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Part of a drawing. A [line] of 0 is a filled shape; [filled] shapes with a line have round corners. */
private class Mark(val path: Path, val line: Float = 0f, val filled: Boolean = line == 0f) {

    /** Draws it [grow] wider than it is. */
    fun draw(canvas: Canvas, paint: Paint, grow: Float) {
        if (filled) {
            paint.style = Paint.Style.FILL
            canvas.drawPath(path, paint)
        }
        if (line + grow > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = line + grow
            canvas.drawPath(path, paint)
        }
    }
}

private fun shape(d: String) = Mark(PathParser.createPathFromPathData(d))

private fun line(d: String, width: Float = 3.4f) = Mark(PathParser.createPathFromPathData(d), width)

private fun dot(x: Float, y: Float, r: Float) = Mark(Path().apply { addCircle(x, y, r, Path.Direction.CW) })

private fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
    Mark(Path().apply { addRoundRect(RectF(x, y, x + w, y + h), r, r, Path.Direction.CW) })

/**
 * One app's picture on a 48 by 48 field. The body is cut back around the detail, so that both can be told apart in any
 * two colours.
 */
class Drawing
private constructor(
    private val body: List<Mark>,
    private val detail: List<Mark>,
    private val cuts: List<Mark> = emptyList(),
) {

    /** Draws the body with [one], which may hold a shader, and the detail in the colour [two]. */
    fun draw(canvas: Canvas, one: Paint, two: Int, x: Float, y: Float, scale: Float, alpha: Int = 255) {
        canvas.withTranslation(x, y) {
            scale(scale, scale)
            saveLayerAlpha(-4f, -4f, 52f, 52f, alpha)
            one.round()
            body.forEach { it.draw(this, one, 0f) }
            val eraser = Paint(Paint.ANTI_ALIAS_FLAG).round()
            eraser.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            detail.forEach { it.draw(this, eraser, GAP) }
            cuts.forEach { it.draw(this, eraser, 0f) }
            val pen = Paint(Paint.ANTI_ALIAS_FLAG).round()
            pen.color = two
            detail.forEach { it.draw(this, pen, 0f) }
            restore()
        }
    }

    private fun Paint.round() = apply {
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    companion object {
        private const val GAP = 4f

        const val MESSAGES = "messages"
        const val PHONE = "phone"
        const val WEB = "web"
        const val CAMERA = "camera"
        const val PHOTOS = "photos"
        const val MAIL = "mail"
        const val CALENDAR = "calendar"
        const val MAPS = "maps"
        const val MUSIC = "music"
        const val VIDEOS = "videos"
        const val CLOCK = "clock"
        const val WEATHER = "weather"
        const val NOTES = "notes"
        const val FILES = "files"
        const val CONTACTS = "contacts"
        const val CALCULATOR = "calculator"
        const val RECORDER = "recorder"
        const val SHOP = "shop"
        const val WALLET = "wallet"
        const val GAMES = "games"
        const val HEALTH = "health"
        const val NEWS = "news"
        const val SETTINGS = "settings"
        const val GALAXY = "galaxy"

        /** The order counts: a drawing's place decides how its stone or piece of ice is turned. */
        val names =
            listOf(
                MESSAGES, PHONE, WEB, CAMERA, PHOTOS, MAIL, CALENDAR, MAPS, MUSIC, VIDEOS, CLOCK, WEATHER, NOTES, FILES,
                CONTACTS, CALCULATOR, RECORDER, SHOP, WALLET, GAMES, HEALTH, NEWS, SETTINGS, GALAXY,
            )

        private val made = arrayOfNulls<Drawing>(names.size)

        fun at(index: Int): Drawing = synchronized(made) { made[index] ?: make(names[index]).also { made[index] = it } }

        private fun make(name: String): Drawing =
            when (name) {
                MESSAGES ->
                    Drawing(
                        listOf(shape("M12 9h24a6 6 0 0 1 6 6v13a6 6 0 0 1-6 6H23l-9 7.5V34h-2a6 6 0 0 1-6-6V15a6 6 0 0 1 6-6z")),
                        listOf(dot(15.5f, 21.5f, 2.5f), dot(24f, 21.5f, 2.5f), dot(32.5f, 21.5f, 2.5f)),
                    )
                PHONE ->
                    Drawing(
                        listOf(shape("M13.2 21.6c2.9 5.7 7.5 10.3 13.2 13.2l4.4-4.4c.5-.5 1.3-.7 2-.5 2.2.7 4.7 1.1 7.2 1.1 1.1 0 2 .9 2 2" + "V40c0 1.1-.9 2-2 2C21.2 42 6 26.8 6 8c0-1.1.9-2 2-2h7c1.1 0 2 .9 2 2 0 2.5.4 4.9 1.1 7.1" + ".2.7.1 1.5-.5 2z")),
                        listOf(line("M27 14.5a6.5 6.5 0 0 1 6.5 6.5M27 7a14 14 0 0 1 14 14")),
                    )
                WEB ->
                    Drawing(
                        listOf(dot(23f, 23f, 17f)),
                        listOf(shape("M27 26.5l16.5 6-7 3-3.2 7z")),
                        listOf(line("M15.5 23a7.5 17 0 1 0 15 0a7.5 17 0 1 0-15 0z", 2.4f), line("M6 23h34", 2.4f)),
                    )
                CAMERA ->
                    Drawing(
                        listOf(shape("M9 14h6.5l3-5h11l3 5H39a4 4 0 0 1 4 4v17a4 4 0 0 1-4 4H9a4 4 0 0 1-4-4V18a4 4 0 0 1 4-4z")),
                        listOf(dot(24f, 26f, 6.5f)),
                    )
                PHOTOS ->
                    Drawing(
                        listOf(box(6f, 8f, 36f, 32f, 7f)),
                        listOf(shape("M11.5 34.5l8-10.5 5.5 6 4-4 7.5 8.5z"), dot(31.5f, 17.5f, 3.2f)),
                    )
                MAIL ->
                    Drawing(
                        listOf(shape("M6 17l18 13 18-13v17a5 5 0 0 1-5 5H11a5 5 0 0 1-5-5z")),
                        listOf(shape("M11 9h26a5 5 0 0 1 4.6 3.2L24 25 6.4 12.2A5 5 0 0 1 11 9z")),
                    )
                CALENDAR ->
                    Drawing(
                        listOf(shape("M8 19.5h32V35a6 6 0 0 1-6 6H14a6 6 0 0 1-6-6z")),
                        listOf(shape("M14 8h20a6 6 0 0 1 6 6v2H8v-2a6 6 0 0 1 6-6z")),
                        // Days instead of a date, which would be wrong tomorrow.
                        listOf(dot(15.5f, 26.5f, 2.2f), dot(24f, 26.5f, 2.2f), dot(32.5f, 26.5f, 2.2f), dot(15.5f, 34f, 2.2f), dot(24f, 34f, 2.2f)),
                    )
                MAPS ->
                    Drawing(
                        listOf(shape("M24 5C15.7 5 10 11 10 18.6 10 28.5 24 43 24 43s14-14.5 14-24.4C38 11 32.3 5 24 5z")),
                        listOf(dot(24f, 18.8f, 5.4f)),
                    )
                MUSIC ->
                    Drawing(
                        listOf(shape("M17 17.8L39 13v18.5a6 5.2 0 1 1-3.5-4.7V17.5l-15 3.3v15.4a6 5.2 0 1 1-3.5-4.7z")),
                        listOf(shape("M17 9.5L39 5v5L17 14.6z")),
                    )
                VIDEOS ->
                    Drawing(
                        listOf(box(5f, 9f, 38f, 30f, 8f)),
                        listOf(Mark(PathParser.createPathFromPathData("M20.5 18l10 6-10 6z"), 2.4f, filled = true)),
                    )
                CLOCK ->
                    Drawing(
                        listOf(dot(24f, 24f, 18.5f)),
                        listOf(line("M24 24L17.8 19.8", 3.2f), line("M24 24L33.5 17.5", 2.4f)),
                        listOf(line("M24 7.2v3M24 37.8v3M7.2 24h3M37.8 24h3", 2.4f)),
                    )
                WEATHER ->
                    Drawing(
                        listOf(shape("M15 40a9 9 0 0 1-1-17.9A12 12 0 0 1 36.8 22 9.1 9.1 0 0 1 35.5 40z")),
                        listOf(dot(34.5f, 13f, 6.5f)),
                    )
                NOTES ->
                    Drawing(
                        listOf(box(7f, 6f, 29f, 36f, 6f)),
                        listOf(shape("M22.5 33.5L37 19l5.5 5.5L28 39l-7 1.5z")),
                        listOf(line("M13 14h17M13 20.5h13M13 27h8", 2.6f)),
                    )
                FILES ->
                    Drawing(
                        listOf(shape("M6 13a4 4 0 0 1 4-4h9l5 5h14a4 4 0 0 1 4 4v17a4 4 0 0 1-4 4H10a4 4 0 0 1-4-4z")),
                        listOf(box(17f, 25f, 14f, 5f, 2.5f)),
                    )
                CONTACTS ->
                    Drawing(
                        listOf(shape("M7 42c0-9.5 7.5-14.5 17-14.5S41 32.5 41 42z")),
                        listOf(dot(24f, 14.5f, 8.8f)),
                    )
                CALCULATOR ->
                    Drawing(
                        listOf(box(9f, 5f, 30f, 38f, 7f)),
                        listOf(box(14.5f, 10.5f, 19f, 8f, 2.5f)),
                        listOf(dot(16.5f, 26f, 2.3f), dot(24f, 26f, 2.3f), dot(31.5f, 26f, 2.3f), dot(16.5f, 34f, 2.3f), dot(24f, 34f, 2.3f), dot(31.5f, 34f, 2.3f)),
                    )
                RECORDER ->
                    Drawing(
                        listOf(box(5f, 20f, 4.6f, 8f, 2.3f), box(12.6f, 13f, 4.6f, 22f, 2.3f), box(30.8f, 13f, 4.6f, 22f, 2.3f), box(38.4f, 20f, 4.6f, 8f, 2.3f)),
                        listOf(box(21.7f, 6f, 4.6f, 36f, 2.3f)),
                    )
                SHOP ->
                    Drawing(
                        listOf(shape("M11 16h26a2 2 0 0 1 2 1.8L41 38a4 4 0 0 1-4 4.4H11A4 4 0 0 1 7 38l2-20.2A2 2 0 0 1 11 16z")),
                        listOf(line("M17 23v-8.5a7 7 0 0 1 14 0V23", 3.2f)),
                    )
                WALLET ->
                    Drawing(
                        listOf(box(5f, 12f, 37f, 28f, 7f)),
                        listOf(shape("M30 21.5h13.5v9.5H30a4.75 4.75 0 0 1 0-9.5z")),
                    )
                GAMES ->
                    Drawing(
                        listOf(shape("M15 12h18c6 0 9.6 5 10.7 14.5.7 6-1.7 9.5-5 9.5-4 0-5-5-8-5H17.3c-3 0-4 5-8 5-3.3 0-5.7-3.5-5-9.5" + "C5.4 17 9 12 15 12z")),
                        listOf(line("M16 17.5v8M12 21.5h8", 3f), dot(30f, 24f, 2.2f), dot(34.5f, 19f, 2.2f)),
                    )
                HEALTH ->
                    Drawing(
                        listOf(shape("M24 42S5.5 31 5.5 18.5A9.8 9.8 0 0 1 24 13.5a9.8 9.8 0 0 1 18.5 5C42.5 31 24 42 24 42z")),
                        listOf(line("M12 24h6l3.5-6 5 11 3-5H36", 3f)),
                    )
                NEWS ->
                    Drawing(
                        listOf(shape("M6 9h28v30a3 3 0 0 0 3 3H11a5 5 0 0 1-5-5zM37 16h5v21.5a2.5 2.5 0 0 1-5 0z")),
                        listOf(box(11f, 14.5f, 18f, 9f, 2f)),
                        listOf(line("M12 29.5h16M12 35.5h11", 2.6f)),
                    )
                SETTINGS -> Drawing(
                    listOf(shape(gear())),
                    listOf(dot(24f, 24f, 5.8f)),
                )
                else ->
                    Drawing(
                        listOf(dot(24f, 24f, 11f)),
                        listOf(line("M42.73 15.66A20.5 6.5-24 0 1 5.27 32.34", 3.2f), dot(39f, 9.5f, 2.4f)),
                    )
            }

        private fun gear() = buildString {
            for (i in 0 until 8) {
                val a = i * PI / 4
                fun at(r: Double, d: Double) = "${24 + cos(a + d) * r} ${24 + sin(a + d) * r}"
                append(if (i == 0) "M" else "L")
                append("${at(14.5, -.29)}L${at(19.5, -.19)}L${at(19.5, .19)}L${at(14.5, .29)}")
            }
            append('z')
        }
    }
}
