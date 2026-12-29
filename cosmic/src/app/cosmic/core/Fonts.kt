package app.cosmic.core

import android.content.Context
import android.graphics.Typeface
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.android.launcher3.R

/** One font, for Compose and for the launcher's own text views. */
@Immutable
class CosmicFont(val key: String, val name: String, val family: FontFamily, val typeface: Typeface)

private fun jost(weight: Int) = Font(
    R.font.cosmic_jost,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Jost = FontFamily(jost(200), jost(300), jost(400), jost(500), jost(600))

object CosmicFonts {
    const val JOST = "jost"
    const val CORMORANT = "cormorant"
    const val ANTON = "anton"
    const val BODONI = "bodoni"
    const val SPACE_MONO = "space_mono"
    const val MICHROMA = "michroma"
    const val BIG_SHOULDERS = "big_shoulders"
    const val B612 = "b612"

    /** Before the name of a font in [CosmicFiles]. */
    const val FILE = "file:"

    @Volatile
    private var builtIn: List<CosmicFont>? = null

    /** The fonts that ship with Cosmic, then the families every Android phone has. */
    fun all(context: Context): List<CosmicFont> = builtIn ?: buildList {
        val resources = context.resources
        add(
            CosmicFont(
                JOST,
                "Jost",
                Jost,
                Typeface.create(resources.getFont(R.font.cosmic_jost), 400, false),
            ),
        )
        add(bundled(context, CORMORANT, "Cormorant", R.font.cosmic_cormorant_garamond))
        add(bundled(context, ANTON, "Anton", R.font.cosmic_anton))
        add(variable(context, BODONI, "Bodoni", R.font.cosmic_bodoni_moda, 400, 500))
        add(bundled(context, SPACE_MONO, "Space Mono", R.font.cosmic_space_mono))
        add(bundled(context, MICHROMA, "Michroma", R.font.cosmic_michroma))
        add(variable(context, BIG_SHOULDERS, "Big Shoulders", R.font.cosmic_big_shoulders, 700, 800))
        add(bundled(context, B612, "B612", R.font.cosmic_b612))
        listOf(
            "sans-serif" to "Sans",
            "sans-serif-light" to "Sans light",
            "sans-serif-condensed" to "Condensed",
            "serif" to "Serif",
            "monospace" to "Mono",
            "serif-monospace" to "Typewriter",
            "casual" to "Casual",
            "cursive" to "Script",
        ).mapTo(this) { (family, name) -> system(family, name) }
    }.also { builtIn = it }

    /** Null when [key] is a font file that is gone or unreadable. */
    fun byKey(context: Context, key: String): CosmicFont? {
        if (!key.startsWith(FILE)) return all(context).firstOrNull { it.key == key }
        val file = CosmicFiles.of(context, key.removePrefix(FILE))
        val typeface = runCatching { Typeface.createFromFile(file) }.getOrNull() ?: return null
        return CosmicFont(key, context.getString(R.string.cosmic_font_own), FontFamily(typeface), typeface)
    }

    fun keyOfFile(name: String) = FILE + name

    private fun bundled(context: Context, key: String, name: String, id: Int) =
        CosmicFont(key, name, FontFamily(Font(id)), context.resources.getFont(id))

    /** A font with many weights in one file, of which only [weights] are used. The first is for plain text views. */
    private fun variable(context: Context, key: String, name: String, id: Int, vararg weights: Int) = CosmicFont(
        key,
        name,
        FontFamily(weights.map { Font(id, FontWeight(it), variationSettings = FontVariation.Settings(*axes(key, it))) }),
        Typeface.create(context.resources.getFont(id), weights.first(), false),
    )

    /** Bodoni's hairlines are for big letters. Its heavier weight, which headings use, is cut for small ones. */
    private fun axes(key: String, weight: Int) = listOfNotNull(
        FontVariation.weight(weight),
        if (key == BODONI) FontVariation.Setting("opsz", if (weight == 400) 96f else 18f) else null,
    ).toTypedArray()

    private fun system(family: String, name: String): CosmicFont {
        val typeface = Typeface.create(family, Typeface.NORMAL)
        return CosmicFont(family, name, FontFamily(typeface), typeface)
    }
}
