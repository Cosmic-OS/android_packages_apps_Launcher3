package app.cosmic.core

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** A picture that comes with Cosmic, composed for a phone: calm behind the clock and quiet behind the icons. */
@Serializable
data class ThemePhoto(
    val name: String,
    val title: String = "",
    /** Whose it is, if that has to be said. */
    val credit: String = "",
    /** How strongly to cover it so that text can be read. Null measures the picture. */
    val darken: Float? = null,
) {
    val file: String get() = "$PHOTO_FOLDER/$name.webp"
}

private const val PHOTO_FOLDER = "cosmic/photos"

/**
 * The photos, sorted by the theme they were picked for. They are assets that the repository does not
 * hold, so a build may have none. Themes then stand on their palette's gradient.
 */
object ThemePhotos {
    private var loaded: Map<String, List<ThemePhoto>>? = null

    @Synchronized
    private fun byTheme(context: Context) = loaded ?: read(context).also { loaded = it }

    /** The theme's own first, then every other theme's. */
    fun all(context: Context, theme: CosmicTheme): List<ThemePhoto> {
        val photos = byTheme(context)
        return (photos[theme.id].orEmpty() + (photos - theme.id).values.flatten()).distinctBy { it.name }
    }

    private fun read(context: Context): Map<String, List<ThemePhoto>> = runCatching {
        val index = context.assets.open("$PHOTO_FOLDER/index.json").bufferedReader().use { it.readText() }
        CosmicStore.json.decodeFromString(MapSerializer(String.serializer(), ListSerializer(ThemePhoto.serializer())), index)
    }.getOrDefault(emptyMap())
}
