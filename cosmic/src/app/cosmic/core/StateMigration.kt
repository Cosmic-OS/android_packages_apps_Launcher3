package app.cosmic.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Brings what an earlier Cosmic saved up to date. Works on the saved text's tree and touches nothing
 * else, so it can be checked without a phone.
 *
 * Version 1 had the themes Bloom, Everbloom and Classic, and wrote down only what differed from its
 * defaults: a missing entry there means the default of that time, not today's. In version 2 the ice on
 * Europa began with the calendar.
 */
internal object StateMigration {
    const val VERSION = 3

    /** [files] are the pictures and fonts to take into [CosmicFiles]: where each one is, and its new name. */
    class Upgrade(val state: JsonObject, val files: Map<String, String>)

    fun isCurrent(saved: JsonObject): Boolean = versionOf(saved) >= VERSION

    private fun versionOf(saved: JsonObject) = (saved["version"] as? JsonPrimitive)?.intOrNull ?: 1

    fun upgrade(saved: JsonObject): Upgrade {
        val first = if (versionOf(saved) < 2) fromFirst(saved) else Upgrade(saved, emptyMap())
        val ice = (first.state["ice"] as? JsonObject).orEmpty()
        val untouched = (ice.text("kind") ?: "calendar") == "calendar" && ice.text("note").isNullOrBlank() && ice.text("photo") == null
        val changed = buildMap<String, JsonElement> {
            put("version", JsonPrimitive(VERSION))
            if (untouched) put("ice", JsonObject(ice + ("kind" to JsonPrimitive("quote"))))
        }
        return Upgrade(JsonObject(first.state + changed), first.files)
    }

    private fun fromFirst(saved: JsonObject): Upgrade {
        val files = mutableMapOf<String, String>()
        val theme = if (saved.flag("classic") == true) CosmicThemes.LAUNCHPAD else renamed(saved.text("themeId") ?: "bloom")
        val looks = (saved["looks"] as? JsonObject).orEmpty().entries.associate { (id, look) ->
            renamed(id) to upgradeLook(renamed(id), look as? JsonObject ?: JsonObject(emptyMap()), files)
        }
        val phone = JsonObject(mapOf("wallpaper" to JsonObject(mapOf("kind" to JsonPrimitive(WallpaperKind.PHONE.name)))))
        val changed = mapOf(
            "themeId" to JsonPrimitive(theme),
            // Classic had no wallpaper of its own, so it keeps showing the phone's.
            "looks" to JsonObject(looks + (CosmicThemes.LAUNCHPAD to phone)),
        )
        return Upgrade(JsonObject(saved - setOf("classic", "started") + changed), files)
    }

    private fun upgradeLook(theme: String, look: JsonObject, files: MutableMap<String, String>): JsonObject {
        val old = (look["backdrop"] as? JsonObject).orEmpty()
        val changed = buildMap<String, JsonElement> {
            put("wallpaper", upgradeWallpaper(theme, old, files))
            if (look.flag("tintIcons") == false) put("homeIcons", JsonPrimitive(IconChoice.SYSTEM))
            for (font in listOf("displayFont", "bodyFont")) {
                val path = look.text(font)?.takeIf { it.startsWith(CosmicFonts.FILE) }?.removePrefix(CosmicFonts.FILE) ?: continue
                val name = path.substringAfterLast('/')
                files[path] = name
                put(font, JsonPrimitive(CosmicFonts.FILE + name))
            }
        }
        return JsonObject(look - setOf("backdrop", "tintIcons") + changed)
    }

    private fun upgradeWallpaper(theme: String, old: Map<String, JsonElement>, files: MutableMap<String, String>) = buildJsonObject {
        val photo = old.text("photo")
        val kind = when (old.text("kind")) {
            "PALETTE" -> WallpaperKind.PLAIN
            "WALLPAPER" -> WallpaperKind.PHONE
            "IMAGE" -> WallpaperKind.PICTURE
            // Nobody chose anything unless a photo is named: that is the theme's own wallpaper.
            else -> if (photo == null) WallpaperKind.LIVING else WallpaperKind.PHOTO
        }
        put("kind", JsonPrimitive(kind.name))
        photo?.let { put("photo", JsonPrimitive(it)) }
        old["overlay"]?.takeUnless { it is JsonNull }?.let { put("darken", it) }
        old.text("image")?.let { path ->
            val name = "${theme}_picture_${path.substringAfterLast('_')}"
            files[path] = name
            put("picture", JsonPrimitive(name))
        }
    }

    private fun renamed(theme: String) = when (theme) {
        "bloom" -> "lyra"
        "everbloom" -> "umbra"
        else -> theme
    }

    private fun Map<String, JsonElement>.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun Map<String, JsonElement>.flag(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull
}
