package app.cosmic.icons

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.annotation.WorkerThread

/**
 * Finds out what an app is for. Only apps of the system get a drawing by what they do: two browsers that look the same
 * could not be told apart, so all others keep their own mark.
 */
class AppDrawings private constructor(private val context: Context) {

    /** Every activity that answers to something only one kind of app does, and the drawing for it. */
    private val byActivity: Map<ComponentName, String> by lazy {
        val found = LinkedHashMap<ComponentName, String>()
        QUESTIONS.forEach { (intent, name) ->
            context.packageManager
                .queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_SYSTEM_ONLY.toLong()))
                .forEach { found.putIfAbsent(ComponentName(it.activityInfo.packageName, it.activityInfo.name), name) }
        }
        found
    }

    /** Packages of which every answer above was the same. */
    private val byPackage: Map<String, String> by lazy {
        byActivity.entries
            .groupBy({ it.key.packageName }, { it.value })
            .filterValues { it.distinct().size == 1 }
            .mapValues { it.value.first() }
    }

    /** The place in [Drawings][Drawing.names] of the drawing for [app], or -1. */
    @WorkerThread
    fun drawingOf(app: ComponentName): Int {
        val name =
            byActivity[app]
                ?: PACKAGES.firstNotNullOfOrNull { (part, name) -> name.takeIf { part in app.packageName } }
                    ?.takeIf { isSystem(app.packageName) }
                ?: byPackage[app.packageName]
        return if (name == null) -1 else Drawing.names.indexOf(name)
    }

    private fun isSystem(packageName: String): Boolean =
        try {
            context.packageManager.getApplicationInfo(packageName, PackageManager.MATCH_SYSTEM_ONLY).isSystemApp
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

    companion object {
        @Volatile private var instance: AppDrawings? = null

        fun get(context: Context): AppDrawings =
            instance ?: synchronized(this) { instance ?: AppDrawings(context.applicationContext).also { instance = it } }

        private fun app(category: String) = Intent(Intent.ACTION_MAIN).addCategory(category)

        private val QUESTIONS =
            listOf(
                Intent(Intent.ACTION_DIAL) to Drawing.PHONE,
                app(Intent.CATEGORY_APP_MESSAGING) to Drawing.MESSAGES,
                app(Intent.CATEGORY_APP_BROWSER) to Drawing.WEB,
                Intent(Intent.ACTION_VIEW, Uri.parse("http://")).addCategory(Intent.CATEGORY_BROWSABLE) to Drawing.WEB,
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) to Drawing.CAMERA,
                app(Intent.CATEGORY_APP_CALENDAR) to Drawing.CALENDAR,
                app(Intent.CATEGORY_APP_CONTACTS) to Drawing.CONTACTS,
                app(Intent.CATEGORY_APP_CALCULATOR) to Drawing.CALCULATOR,
                app(Intent.CATEGORY_APP_GALLERY) to Drawing.PHOTOS,
                app(Intent.CATEGORY_APP_MUSIC) to Drawing.MUSIC,
                app(Intent.CATEGORY_APP_FILES) to Drawing.FILES,
                app(Intent.CATEGORY_APP_MAPS) to Drawing.MAPS,
                app(Intent.CATEGORY_APP_MARKET) to Drawing.SHOP,
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", "", null)) to Drawing.MAIL,
                Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS) to Drawing.CLOCK,
                Intent(android.provider.Settings.ACTION_SETTINGS) to Drawing.SETTINGS,
            )

        /** For apps that nothing can be asked about. */
        private val PACKAGES =
            listOf(
                "deskclock" to Drawing.CLOCK,
                "gallery" to Drawing.PHOTOS,
                "glimpse" to Drawing.PHOTOS,
                "galaxy" to Drawing.GALAXY,
                "recorder" to Drawing.RECORDER,
                "documentsui" to Drawing.FILES,
                "video" to Drawing.VIDEOS,
                "weather" to Drawing.WEATHER,
                "notes" to Drawing.NOTES,
                "canvas" to Drawing.NOTES,
                "wallet" to Drawing.WALLET,
                "game" to Drawing.GAMES,
                "health" to Drawing.HEALTH,
                "news" to Drawing.NEWS,
                "twelve" to Drawing.MUSIC,
                "aperture" to Drawing.CAMERA,
                "etar" to Drawing.CALENDAR,
            )
    }
}
