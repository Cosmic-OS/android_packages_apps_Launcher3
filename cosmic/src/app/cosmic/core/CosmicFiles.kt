package app.cosmic.core

import android.content.Context
import java.io.File

/**
 * The person's own pictures and fonts. What is saved about them is only the name, never the path: a
 * backup may come back on another phone, where the path is different.
 */
object CosmicFiles {
    /** Backups take the whole folder, so nothing that can be made again belongs in it. */
    const val FOLDER = "cosmic"

    @JvmStatic
    fun folder(context: Context) = File(context.filesDir, FOLDER)

    fun of(context: Context, name: String) = File(folder(context), name)

    /**
     * Deletes the files that [saved], the state as text, no longer names. A new one is kept for a while, as
     * it may have been picked but not saved yet, or be about to come back with Undo.
     */
    internal fun sweep(context: Context, saved: String) {
        val before = System.currentTimeMillis() - 60 * 60 * 1000L
        folder(context).listFiles()?.filter { it.lastModified() < before && it.name !in saved }?.forEach(File::delete)
    }

    /** Takes a file an earlier version kept elsewhere. Safe to repeat if it was cut short. */
    internal fun adopt(context: Context, path: String, name: String) {
        val source = File(path)
        val target = of(context, name)
        if (!source.exists() || target.exists()) return
        folder(context).mkdirs()
        source.renameTo(target)
    }
}
