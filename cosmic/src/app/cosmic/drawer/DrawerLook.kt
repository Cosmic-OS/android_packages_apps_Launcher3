package app.cosmic.drawer

import app.cosmic.core.IconChoice
import kotlinx.serialization.Serializable

/** What was chosen for the app drawer. Shared by all themes. */
@Serializable
data class DrawerLook(
    /** One of the names below. Null until chosen: see [CosmicDrawer.layoutOf]. */
    val layout: String? = null,
    /** Of the grid. 0 is as many as the launcher gives it. */
    val columns: Int = 0,
    /** How icons are drawn, see [IconChoice]. */
    val icons: String = IconChoice.SYSTEM,
    val showCategories: Boolean = true,
    /** Whether new apps are put in a category by themselves. */
    val sortApps: Boolean = true,
    /** Whether the grid has a folder for each category, with the apps that are in it. */
    val folders: Boolean = false,
    val hideSingles: Boolean = true,
    /** In order. Null is the usual ones. */
    val categories: List<Category>? = null,
    /** The category of each app that was moved by hand, by its component. Blank for none. */
    val moved: Map<String, String> = emptyMap(),
    /** The order of the grid, the list and the folders: one of the names below. */
    val sort: String = BY_NAME,
    /** Whether the letters are in a fixed column, with all of the alphabet in sight, rather than on a wheel. */
    val fixedLetters: Boolean = false,
    /** The row of apps above the others: one of the names below. Null until chosen: see [CosmicDrawer.rowOf]. */
    val row: String? = null,
    /** Those in the row when it has favourites, in order, by their components. */
    val favourites: List<String> = emptyList(),
    /** Whether search and the categories are at the top. */
    val onTop: Boolean = false,
    /** In percent of the launcher's own. */
    val iconSize: Int = 100,
    val names: Boolean = true,
    val workTab: Boolean = true,
    val searchWork: Boolean = true,
) {
    companion object {
        const val WHEEL = "wheel"
        const val GRID = "grid"
        const val LIST = "list"
        const val GROUPS = "groups"

        const val BY_NAME = "name"
        const val BY_USE = "use"
        const val BY_AGE = "age"

        const val ROW_NONE = "none"
        const val ROW_SUGGESTED = "suggested"
        const val ROW_FAVOURITES = "favourites"
    }
}

/** [name] is null for the usual ones as long as they keep their name. */
@Serializable
data class Category(val id: String, val name: String? = null)
