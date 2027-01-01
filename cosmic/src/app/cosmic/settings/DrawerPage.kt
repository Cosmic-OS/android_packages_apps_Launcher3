package app.cosmic.settings

import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import app.cosmic.core.IconChoice
import app.cosmic.drawer.Categories
import app.cosmic.drawer.Category
import app.cosmic.drawer.CosmicDrawer
import app.cosmic.drawer.DrawerLook
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.R
import com.android.launcher3.pm.UserCache
import com.android.settingslib.widget.SliderPreference

/** Everything about the app drawer. */
class DrawerPage : HomePage() {
    private fun change(block: (DrawerLook) -> DrawerLook) = store.update { it.copy(drawer = block(it.drawer)) }
    private fun names(vararg names: Pair<String, Int>) = names.map { it.first to getString(it.second) }

    override fun PreferenceGroup.build() {
        group("drawer_layout", R.string.cosmic_home_layout) {
            choice(
                "layout", R.string.cosmic_set_layout,
                names(DrawerLook.WHEEL to R.string.cosmic_set_wheel, DrawerLook.GRID to R.string.cosmic_set_grid, DrawerLook.LIST to R.string.cosmic_set_list, DrawerLook.GROUPS to R.string.cosmic_set_groups),
            ) { layout -> change { it.copy(layout = layout) } }
            choice("letters", R.string.cosmic_set_letters, names("wheel" to R.string.cosmic_set_letters_wheel, "fixed" to R.string.cosmic_set_letters_fixed)) { letters ->
                change { it.copy(fixedLetters = letters == "fixed") }
            }
            choice(
                "sort", R.string.cosmic_set_sort,
                names(DrawerLook.BY_NAME to R.string.cosmic_set_sort_name, DrawerLook.BY_USE to R.string.cosmic_set_sort_use, DrawerLook.BY_AGE to R.string.cosmic_set_sort_age),
            ) { sort -> change { it.copy(sort = sort) } }
            switch("folders", R.string.cosmic_set_folders, R.string.cosmic_set_folders_note) { on -> change { it.copy(folders = on) } }
            choice("place", R.string.cosmic_set_place, names("top" to R.string.cosmic_set_top, "bottom" to R.string.cosmic_set_bottom)) { place ->
                change { it.copy(onTop = place == "top") }
            }
            choice(
                "row", R.string.cosmic_set_row,
                names(DrawerLook.ROW_NONE to R.string.cosmic_set_row_none, DrawerLook.ROW_SUGGESTED to R.string.cosmic_set_row_suggested, DrawerLook.ROW_FAVOURITES to R.string.cosmic_set_row_favourites),
            ) { row -> change { it.copy(row = row) } }
            way("favourites", getString(R.string.cosmic_set_favourites), HomeSettings.Place.FAVOURITES)
            switch("keep", R.string.cosmic_set_keep_place) { prefs.rememberPosition.setBlocking(it) }
        }
        group("drawer_icons", R.string.cosmic_set_drawer_icons) {
            choice("icons", R.string.cosmic_set_icon_look, names(IconChoice.SYSTEM to R.string.cosmic_drawer_own, IconChoice.THEME to R.string.cosmic_drawer_same)) { icons ->
                change { it.copy(icons = icons) }
            }
            val size = SliderPreference(context)
            size.min = 7
            size.max = 13
            size.setUpdatesContinuously(false)
            put(size, "size", getString(R.string.cosmic_set_icon_size)).setOnPreferenceChangeListener { row, value ->
                change { it.copy(iconSize = value as Int * 10) }
                row.summary = getString(R.string.cosmic_percent, value as Int * 10)
                true
            }
            choice("columns", R.string.cosmic_set_columns, (3..6).map { "$it" to "$it" }) { columns -> change { it.copy(columns = columns.toInt()) } }
            switch("names", R.string.cosmic_app_names) { on -> change { it.copy(names = on) } }
        }
        group("drawer_apps", R.string.cosmic_set_drawer_apps) {
            switch("bar", R.string.cosmic_set_cat_show, R.string.cosmic_set_cat_show_note) { on -> change { it.copy(showCategories = on) } }
            switch("smart", R.string.cosmic_set_smart, R.string.cosmic_set_smart_note) { Categories.get(requireContext()).setSorting(it) }
            way("categories", getString(R.string.cosmic_set_cat_edit), HomeSettings.Place.CATEGORIES, getString(R.string.cosmic_set_cat_edit_note))
            way("hidden", getString(R.string.cosmic_set_hidden), HomeSettings.Place.HIDDEN)
        }
        val users = UserCache.INSTANCE.get(context)
        if (users.userProfiles.any { users.getUserInfo(it).isWork }) {
            group("drawer_work", R.string.cosmic_set_work) {
                switch("work_tab", R.string.cosmic_set_work_tab, R.string.cosmic_set_work_tab_note) { on -> change { it.copy(workTab = on) } }
                switch("work_search", R.string.cosmic_set_work_search) { on -> change { it.copy(searchWork = on) } }
            }
        }
    }

    override fun read() {
        val context = requireContext()
        val look = state.drawer
        val layout = CosmicDrawer.layoutOf(context)
        val row = CosmicDrawer.rowOf(context)
        val hasColumns = layout == DrawerLook.WHEEL || layout == DrawerLook.GRID
        choose("layout", layout)
        choose("letters", if (look.fixedLetters) "fixed" else "wheel")
        show("letters", layout == DrawerLook.WHEEL)
        choose("sort", look.sort)
        show("sort", layout != DrawerLook.WHEEL)
        tick("folders", look.folders)
        show("folders", layout == DrawerLook.GRID)
        choose("place", if (look.onTop) "top" else "bottom")
        choose("row", row)
        show("favourites", row == DrawerLook.ROW_FAVOURITES)
        of<Preference>("favourites").summary = many(look.favourites.size)
        tick("keep", prefs.rememberPosition.firstCached())
        choose("icons", look.icons)
        of<SliderPreference>("size").apply {
            value = look.iconSize / 10
            summary = getString(R.string.cosmic_percent, look.iconSize)
        }
        choose("columns", "${if (look.columns > 0) look.columns else room(context)}")
        show("columns", hasColumns)
        tick("names", look.names)
        show("names", hasColumns)
        tick("bar", look.showCategories)
        tick("smart", look.sortApps)
        val hidden = prefs.hiddenApps.firstCached().size
        of<Preference>("hidden").summary = if (hidden == 0) getString(R.string.cosmic_set_hidden_none) else many(hidden)
        if (findPreference<Preference>("work_tab") != null) {
            tick("work_tab", look.workTab)
            tick("work_search", look.searchWork)
        }
    }

    private fun many(count: Int) = resources.getQuantityString(R.plurals.cosmic_apps_count, count, count)

    companion object {
        /** How many apps are side by side in the drawer. */
        fun room(context: android.content.Context) = InvariantDeviceProfile.INSTANCE.get(context).getDeviceProfile(context).allAppsProfile.numShownAllAppsColumns
    }
}

/** The apps in the row above the others. */
class FavouritesPage : AppsPage() {
    private val room by lazy { DrawerPage.room(requireContext()) }

    override fun PreferenceGroup.build() {
        put(Preference(context), "note", getString(R.string.cosmic_set_favourites_note, room)).isSelectable = false
    }

    override fun chosen() = state.drawer.favourites

    override fun lineOf(app: String) = chosen().indexOf(app).takeIf { it >= 0 }?.let { "${it + 1}" }

    /** The first to be tapped is the first in the row. */
    override fun turn(app: String, on: Boolean) = store.update { all ->
        val now = all.drawer.favourites - app
        all.copy(drawer = all.drawer.copy(favourites = if (on) (now + app).takeLast(room) else now))
    }
}

/** Which apps the drawer leaves out. */
class HiddenPage : AppsPage() {
    override fun PreferenceGroup.build() {
        put(Preference(context), "note", getString(R.string.cosmic_set_hidden_note)).isSelectable = false
    }

    override fun chosen() = prefs.hiddenApps.firstCached()

    override fun turn(app: String, on: Boolean) = prefs.hiddenApps.run { setBlocking(if (on) firstCached() + app else firstCached() - app) }
}

/** The drawer's categories. */
class CategoriesPage : HomePage() {
    private val categories get() = Categories.get(requireContext())

    override fun PreferenceGroup.build() {
        put(Preference(context), "note", getString(R.string.cosmic_categories_intro)).isSelectable = false
        group("list", R.string.cosmic_set_categories) { }
        row("add", R.string.cosmic_category_add) {
            categories.change { it + Category("own" + System.currentTimeMillis(), getString(R.string.cosmic_category_new)) }
            read()
        }
    }

    /** They may have another name, another place or be gone. */
    override fun read() {
        val list = of<PreferenceGroup>("list")
        val counts = categories.sorted.value.values.groupingBy { it }.eachCount()
        list.removeAll()
        categories.all().forEach { category ->
            val count = counts[category.id] ?: 0
            list.way("category ${category.id}", categories.nameOf(category), HomeSettings.Place.CATEGORY, resources.getQuantityString(R.plurals.cosmic_apps_count, count, count), category.id)
        }
    }
}

/** One of them: its name, its place among the others, and what is in it. */
class CategoryPage : AppsPage() {
    private val categories get() = Categories.get(requireContext())
    private val at get() = categories.all().indexOfFirst { it.id == about }

    override fun PreferenceGroup.build() {
        val name = categories.nameOf(about)
        val field = put(EditTextPreference(context), "name", getString(R.string.cosmic_category_name), name)
        field.text = name
        field.dialogTitle = field.title
        field.setOnBindEditTextListener {
            it.isSingleLine = true
            it.setSelection(it.text.length)
        }
        field.setOnPreferenceChangeListener { _, typed ->
            val text = (typed as String).trim()
            categories.change { all -> all.map { if (it.id == about) it.copy(name = text.ifEmpty { null }) else it } }
            field.summary = categories.nameOf(about)
            activity?.title = field.summary
            true
        }
        row("up", R.string.cosmic_category_up) { shift(-1) }
        row("down", R.string.cosmic_category_down) { shift(1) }
        row("remove", R.string.cosmic_category_remove, R.string.cosmic_category_remove_note) {
            categories.change { all -> all.filter { it.id != about } }
            activity?.finish()
        }
    }

    private fun shift(by: Int) {
        val from = at
        categories.change { all -> all.toMutableList().apply { add((from + by).coerceIn(0, size - 1), removeAt(from)) } }
        read()
    }

    override fun read() {
        super.read()
        of<Preference>("up").isEnabled = at > 0
        of<Preference>("down").isEnabled = at < categories.all().lastIndex
    }

    /** Sorting goes on in the background, so what was moved by hand counts at once. */
    private fun home(app: String): String? = state.drawer.moved[app]?.takeIf { it != REST } ?: if (app in state.drawer.moved) null else categories.sorted.value[app]

    override fun chosen() = (categories.sorted.value.keys + state.drawer.moved.keys).filter { home(it) == about }

    override fun lineOf(app: String) = home(app)?.takeIf { it != about }?.let(categories::nameOf)?.ifEmpty { null }

    override fun turn(app: String, on: Boolean) = categories.move(app, if (on) about else REST)

    private companion object {
        /** In none of them. */
        const val REST = ""
    }
}
