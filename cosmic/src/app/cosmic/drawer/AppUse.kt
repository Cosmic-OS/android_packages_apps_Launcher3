package app.cosmic.drawer

import android.content.Context
import android.content.pm.LauncherApps
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.util.ComponentKey
import kotlin.math.exp

/** Which apps are opened from home and how often lately. It stays in the launcher and counts nothing else. */
class AppUse private constructor(context: Context) {
    private val file = context.getSharedPreferences("cosmic_use", Context.MODE_PRIVATE)

    fun note(info: ItemInfo) {
        val key = Categories.keyOf(info).ifEmpty { return }
        val now = System.currentTimeMillis()
        file.edit().putString(key, "${scoreOf(key, now) + 1},$now").apply()
    }

    /** One for every time it was opened, each worth half as much a week later. */
    fun scoreOf(key: String, now: Long = System.currentTimeMillis()): Float {
        val (score, then) = file.getString(key, null)?.split(',')?.takeIf { it.size == 2 } ?: return 0f
        val age = (now - (then.toLongOrNull() ?: return 0f)).coerceAtLeast(0)
        return (score.toFloatOrNull() ?: 0f) * exp(-0.693f * age / WEEK)
    }

    /** The apps that were opened, most first. */
    fun most(apps: List<AppInfo>): List<AppInfo> {
        val now = System.currentTimeMillis()
        return apps.map { it to scoreOf(Categories.keyOf(it), now) }.filter { it.second > 0.05f }.sortedByDescending { it.second }.map { it.first }
    }

    companion object {
        private const val WEEK = 7 * 24 * 3_600_000f

        @Volatile private var instance: AppUse? = null

        @JvmStatic
        fun get(context: Context): AppUse =
            instance ?: synchronized(this) { instance ?: AppUse(context.applicationContext).also { instance = it } }

        fun installed(context: Context, apps: List<AppInfo>): Map<String, Long> {
            val launcherApps = context.getSystemService(LauncherApps::class.java)
            return apps.map { it.user }.distinct().flatMap { user -> runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList()) }
                .associate { ComponentKey(it.componentName, it.user).toString() to it.firstInstallTime }
        }
    }
}
