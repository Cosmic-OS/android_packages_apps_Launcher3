package app.cosmic.drawer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cosmic.base.CosmicPrefs
import app.cosmic.core.CosmicStore
import app.cosmic.core.IconChoice
import app.cosmic.ui.AppGrid
import app.cosmic.ui.AppPicker
import app.cosmic.ui.CosmicOverlay
import app.cosmic.ui.OverlaySheet
import app.cosmic.ui.Segments
import app.cosmic.ui.SheetHeading
import app.cosmic.ui.SheetNote
import app.cosmic.ui.SheetRow
import app.cosmic.ui.SheetStepper
import app.cosmic.ui.SheetSwitch
import com.android.launcher3.R
import com.android.launcher3.pm.UserCache
import com.android.launcher3.uioverrides.QuickstepLauncher

/** Everything about the drawer, behind the three dots in its search field. */
object DrawerSettings {
    fun show(launcher: QuickstepLauncher) =
        CosmicOverlay.show(launcher, "drawer") { overlay, shown ->
            OverlaySheet(overlay, shown, stringResource(R.string.cosmic_set_drawer)) {
                Column(
                    Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.62f).dp).verticalScroll(rememberScrollState()),
                    Arrangement.spacedBy(12.dp),
                ) { Choices(launcher) }
            }
        }

    @Composable
    private fun Choices(launcher: QuickstepLauncher) {
        val store = CosmicStore.get(launcher)
        val prefs = CosmicPrefs.getInstance(launcher)
        val state by store.state.collectAsState()
        val look = state.drawer
        val layout = CosmicDrawer.layoutOf(launcher)
        fun change(block: (DrawerLook) -> DrawerLook) = store.update { it.copy(drawer = block(it.drawer)) }

        Segments(
            listOf(
                DrawerLook.WHEEL to stringResource(R.string.cosmic_set_wheel),
                DrawerLook.GRID to stringResource(R.string.cosmic_set_grid),
                DrawerLook.LIST to stringResource(R.string.cosmic_set_list),
                DrawerLook.GROUPS to stringResource(R.string.cosmic_set_groups),
            ),
            layout,
        ) { choice -> change { it.copy(layout = choice) } }
        if (layout == DrawerLook.WHEEL) {
            SheetHeading(stringResource(R.string.cosmic_set_letters))
            Segments(
                listOf(false to stringResource(R.string.cosmic_set_letters_wheel), true to stringResource(R.string.cosmic_set_letters_fixed)),
                look.fixedLetters,
            ) { fixed -> change { it.copy(fixedLetters = fixed) } }
        } else {
            SheetHeading(stringResource(R.string.cosmic_set_sort))
            Segments(
                listOf(
                    DrawerLook.BY_NAME to stringResource(R.string.cosmic_set_sort_name),
                    DrawerLook.BY_USE to stringResource(R.string.cosmic_set_sort_use),
                    DrawerLook.BY_AGE to stringResource(R.string.cosmic_set_sort_age),
                ),
                look.sort,
            ) { sort -> change { it.copy(sort = sort) } }
        }
        if (layout == DrawerLook.GRID) {
            SheetSwitch(stringResource(R.string.cosmic_set_folders), look.folders, stringResource(R.string.cosmic_set_folders_note)) { on ->
                change { it.copy(folders = on) }
            }
        }

        SheetHeading(stringResource(R.string.cosmic_set_row))
        val row = CosmicDrawer.rowOf(launcher)
        Segments(
            listOf(
                DrawerLook.ROW_NONE to stringResource(R.string.cosmic_set_row_none),
                DrawerLook.ROW_SUGGESTED to stringResource(R.string.cosmic_set_row_suggested),
                DrawerLook.ROW_FAVOURITES to stringResource(R.string.cosmic_set_row_favourites),
            ),
            row,
        ) { choice ->
            change { it.copy(row = choice) }
            if (choice == DrawerLook.ROW_FAVOURITES && look.favourites.isEmpty()) chooseFavourites(launcher)
        }
        if (row == DrawerLook.ROW_FAVOURITES) {
            SheetRow(stringResource(R.string.cosmic_set_favourites), look.favourites.size.toString()) { chooseFavourites(launcher) }
        }

        SheetHeading(stringResource(R.string.cosmic_set_place))
        Segments(listOf(true to stringResource(R.string.cosmic_set_top), false to stringResource(R.string.cosmic_set_bottom)), look.onTop) { top ->
            change { it.copy(onTop = top) }
        }

        SheetHeading(stringResource(R.string.cosmic_set_drawer_icons))
        SheetStepper(stringResource(R.string.cosmic_set_icon_size), look.iconSize / 10, 7..13, { stringResource(R.string.cosmic_percent, it * 10) }) { size ->
            change { it.copy(iconSize = size * 10) }
        }
        if (layout == DrawerLook.WHEEL || layout == DrawerLook.GRID) {
            val usual = launcher.deviceProfile.allAppsProfile.numShownAllAppsColumns
            SheetStepper(stringResource(R.string.cosmic_set_columns), if (look.columns > 0) look.columns else usual, 3..6) { columns ->
                change { it.copy(columns = columns) }
            }
        }
        if (layout == DrawerLook.WHEEL || layout == DrawerLook.GRID) {
            SheetSwitch(stringResource(R.string.cosmic_app_names), look.names) { on -> change { it.copy(names = on) } }
        }
        Segments(
            listOf(IconChoice.SYSTEM to stringResource(R.string.cosmic_drawer_own), IconChoice.THEME to stringResource(R.string.cosmic_drawer_same)),
            look.icons,
        ) { icons -> change { it.copy(icons = icons) } }

        SheetHeading(stringResource(R.string.cosmic_set_categories))
        SheetSwitch(stringResource(R.string.cosmic_set_cat_show), look.showCategories, stringResource(R.string.cosmic_set_cat_show_note)) { on ->
            change { it.copy(showCategories = on) }
        }
        SheetSwitch(stringResource(R.string.cosmic_set_smart), look.sortApps, stringResource(R.string.cosmic_set_smart_note)) { on ->
            Categories.get(launcher).setSorting(on)
        }
        SheetRow(stringResource(R.string.cosmic_set_cat_edit), stringResource(R.string.cosmic_set_cat_edit_note)) { CategoriesOverlay.show(launcher) }

        val hasWork = remember { UserCache.INSTANCE.get(launcher).run { userProfiles.any { getUserInfo(it).isWork } } }
        if (hasWork) {
            SheetHeading(stringResource(R.string.cosmic_set_work))
            SheetSwitch(stringResource(R.string.cosmic_set_work_tab), look.workTab, stringResource(R.string.cosmic_set_work_tab_note)) { on ->
                change { it.copy(workTab = on) }
            }
            SheetSwitch(stringResource(R.string.cosmic_set_work_search), look.searchWork) { on -> change { it.copy(searchWork = on) } }
        }

        SheetHeading(stringResource(R.string.cosmic_set_drawer_more))
        val hidden by prefs.hiddenApps.get().collectAsState(prefs.hiddenApps.firstCached())
        SheetRow(
            stringResource(R.string.cosmic_set_hidden),
            if (hidden.isEmpty()) stringResource(R.string.cosmic_set_hidden_none) else hidden.size.toString(),
        ) { AppPicker.showHidden(launcher) }
        val keeps by prefs.rememberPosition.get().collectAsState(prefs.rememberPosition.firstCached())
        SheetSwitch(stringResource(R.string.cosmic_set_keep_place), keeps) { prefs.rememberPosition.setBlocking(it) }
    }

    /** The first to be tapped is the first in the row. */
    private fun chooseFavourites(launcher: QuickstepLauncher) {
        val store = CosmicStore.get(launcher)
        val room = launcher.deviceProfile.allAppsProfile.numShownAllAppsColumns
        CosmicOverlay.show(launcher, "favourites") { overlay, shown ->
            OverlaySheet(overlay, shown, stringResource(R.string.cosmic_set_favourites)) {
                val state by store.state.collectAsState()
                val chosen = state.drawer.favourites
                SheetNote(stringResource(R.string.cosmic_set_favourites_note, room))
                AppGrid(launcher, Modifier.heightIn(max = 440.dp), chosen = { app -> chosen.indexOf(Categories.keyOf(app)).takeIf { it >= 0 }?.let { "${it + 1}" } }) { app ->
                    val key = Categories.keyOf(app)
                    store.update { all ->
                        val now = all.drawer.favourites
                        val next = if (key in now) now - key else (now + key).takeLast(room)
                        all.copy(drawer = all.drawer.copy(favourites = next))
                    }
                }
            }
        }
    }

    /** Puts [key] in the row, or takes it out. True means it is in it now. */
    fun toggleFavourite(launcher: QuickstepLauncher, key: String): Boolean {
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
