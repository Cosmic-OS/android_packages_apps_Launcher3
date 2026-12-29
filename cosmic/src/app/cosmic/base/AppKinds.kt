package app.cosmic.base

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.annotation.WorkerThread
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo

/**
 * What apps are for, from the list in res/raw/cosmic_app_kinds. A line that starts with @ names a kind, and those after it
 * say what belongs to it: a package, :action or ;category for apps that answer to it, or &category|name and &isGame for what
 * an app says of itself.
 */
class AppKinds private constructor(private val context: Context) {
    private val rules: Map<String, List<String>> by lazy {
        val found = LinkedHashMap<String, MutableList<String>>()
        var kind = ""
        context.resources.openRawResource(R.raw.cosmic_app_kinds).bufferedReader().forEachLine { line ->
            when {
                line.isBlank() || line[0] == '#' || line[0] == '$' -> Unit
                line[0] == '@' -> kind = line.drop(1)
                else -> found.getOrPut(kind) { mutableListOf() } += line
            }
        }
        found
    }

    private val packages = HashMap<String, Set<String>>()

    /** Those of [apps] that are of [kind]. Asks the system about each kind once. */
    @WorkerThread
    fun of(kind: String, apps: List<AppInfo>): List<AppInfo> {
        val lines = rules[kind] ?: return emptyList()
        val named =
            synchronized(packages) {
                packages.getOrPut(kind) {
                    lines.flatMapTo(HashSet()) { line ->
                        when (line[0]) {
                            ':' -> answering(Intent(line.drop(1)))
                            ';' -> answering(Intent(Intent.ACTION_MAIN).addCategory(line.drop(1)))
                            '&' -> emptyList()
                            else -> listOf(line)
                        }
                    }
                }
            }
        val said = lines.mapNotNull { SAID[it] }
        return apps.filter { app ->
            val name = app.targetPackage ?: return@filter false
            name in named || said.isNotEmpty() && infoOf(name)?.category in said
        }
    }

    private fun answering(intent: Intent) =
        context.packageManager.queryIntentActivities(intent, 0).mapNotNull { it.activityInfo?.packageName }

    private fun infoOf(name: String): ApplicationInfo? = runCatching { context.packageManager.getApplicationInfo(name, 0) }.getOrNull()

    companion object {
        private val SAID =
            mapOf(
                "&isGame" to ApplicationInfo.CATEGORY_GAME,
                "&category|game" to ApplicationInfo.CATEGORY_GAME,
                "&category|audio" to ApplicationInfo.CATEGORY_AUDIO,
                "&category|video" to ApplicationInfo.CATEGORY_VIDEO,
                "&category|image" to ApplicationInfo.CATEGORY_IMAGE,
                "&category|social" to ApplicationInfo.CATEGORY_SOCIAL,
                "&category|news" to ApplicationInfo.CATEGORY_NEWS,
                "&category|maps" to ApplicationInfo.CATEGORY_MAPS,
                "&category|productivity" to ApplicationInfo.CATEGORY_PRODUCTIVITY,
            )

        @Volatile private var instance: AppKinds? = null

        fun get(context: Context): AppKinds =
            instance ?: synchronized(this) { instance ?: AppKinds(context.applicationContext).also { instance = it } }
    }
}
