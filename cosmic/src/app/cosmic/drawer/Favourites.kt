package app.cosmic.drawer

import app.cosmic.core.CosmicStore
import com.android.launcher3.uioverrides.QuickstepLauncher

/** The apps in the row above the others. */
object Favourites {
    /** Puts [key] in the row, or takes it out. True means it is in it now. */
    fun toggle(launcher: QuickstepLauncher, key: String): Boolean {
        val room = launcher.deviceProfile.allAppsProfile.numShownAllAppsColumns
        var isIn = false
        CosmicStore.get(launcher).update { all ->
            val now = all.drawer.favourites
            isIn = key !in now
            all.copy(drawer = all.drawer.copy(favourites = if (isIn) (now + key).takeLast(room) else now - key, row = DrawerLook.ROW_FAVOURITES))
        }
        return isIn
    }
}
