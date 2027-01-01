package app.cosmic.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import androidx.core.os.bundleOf
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import app.cosmic.core.CosmicSheet
import app.cosmic.home.AtHome
import app.cosmic.home.DiscoverSwipe
import app.cosmic.ui.HomeMenu
import app.cosmic.ui.Welcome
import com.android.launcher3.Flags
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.SessionCommitReceiver
import com.android.launcher3.notification.NotificationListener
import com.android.launcher3.settings.SettingsActivity
import com.android.launcher3.settings.SettingsUtils
import com.android.launcher3.shapes.ShapesProvider
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.util.SettingsCache

/** The home screen, whichever theme it wears. */
class HomeScreenPage : HomePage() {
    private val profile get() = InvariantDeviceProfile.INSTANCE.get(requireContext())

    override fun PreferenceGroup.build() {
        group("home_look", R.string.cosmic_home_look) {
            row("theme", R.string.cosmic_customise, R.string.cosmic_menu_customise_note) {
                AtHome.open(requireContext()) { it.cosmicHome.env.sheet = CosmicSheet.Customise() }
            }
            way("drawer", getString(R.string.cosmic_set_drawer), HomeSettings.Place.DRAWER, getString(R.string.cosmic_drawer_settings_line))
            choice(
                "shape", R.string.cosmic_icons_shape,
                listOf(
                    ShapesProvider.CIRCLE_KEY to getString(R.string.cosmic_shape_circle),
                    ShapesProvider.SQUARE_KEY to getString(R.string.cosmic_shape_squircle),
                    ShapesProvider.FOUR_SIDED_COOKIE_KEY to getString(R.string.cosmic_shape_square),
                ),
            ) { prefs.iconShape = it }
            val name = put(EditTextPreference(context), "name", getString(R.string.cosmic_name))
            name.dialogTitle = name.title
            name.setOnBindEditTextListener {
                it.isSingleLine = true
                it.setSelection(it.text.length)
            }
            name.setOnPreferenceChangeListener { _, typed ->
                store.update { it.copy(name = (typed as String).trim().take(Welcome.LONGEST)) }
                name.summary = nameLine()
                true
            }
        }
        group("home_layout", R.string.cosmic_home_layout) {
            val grids = profile.parseAllGridOptions(requireContext()).distinctBy { it.numColumns to it.numRows }
                .sortedWith(compareBy({ it.numColumns }, { it.numRows }))
            choice("grid", R.string.cosmic_set_home_grid, grids.map { it.name to getString(R.string.cosmic_set_grid_of, it.numColumns, it.numRows) }) {
                profile.setCurrentGrid(it)
            }
            show("grid", grids.size > 1)
            switch("lock", R.string.cosmic_set_lock, R.string.cosmic_set_lock_note) { prefs.lockHomeScreen.setBlocking(it) }
            switch("add", R.string.auto_add_shortcuts_label, R.string.auto_add_shortcuts_description) {
                LauncherPrefs.getPrefs(requireContext()).edit().putBoolean(SessionCommitReceiver.ADD_ICON_PREFERENCE_KEY, it).apply()
            }
        }
        group("home_touch", R.string.cosmic_home_touch) {
            choice("menu", R.string.cosmic_menu_style, listOf(HomeMenu.RING to getString(R.string.cosmic_menu_ring), HomeMenu.LIST to getString(R.string.cosmic_menu_list))) {
                prefs.homeMenuStyle.setBlocking(it)
            }
            switch("discover", R.string.cosmic_set_discover, R.string.cosmic_set_discover_note) {
                prefs.discover.setBlocking(it)
                Launcher.ACTIVITY_TRACKER.getCreatedContext<Launcher>()?.let { home -> (home as? QuickstepLauncher)?.recreateOverlay() }
            }
            show("discover", requireContext().packageManager.getLaunchIntentForPackage(DiscoverSwipe.GOOGLE) != null)
            row("dots", R.string.notification_dots_title) {
                startActivity(if (Dots.of(requireContext()) == Dots.NO_ACCESS) Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) else Dots.settings())
            }
            show("dots", resources.getBoolean(R.bool.config_notification_dots_enabled))
            row("search", R.string.search_bar_settings) {
                startActivity(Intent(requireContext(), SettingsActivity::class.java).putExtra(SettingsUtils.EXTRA_FRAGMENT_ROOT_KEY, "home_search_bar_settings"))
            }
            show("search", Flags.enableFixedQsbAtBottom())
        }
    }

    override fun read() {
        val context = requireContext()
        val theme = getString(store.skin.value.theme.nameRes)
        of<Preference>("theme").title = getString(R.string.cosmic_customise_theme, theme)
        // As long as nobody has chosen, it is the one of the phone, which is a circle.
        choose("shape", prefs.iconShape.ifEmpty { ShapesProvider.CIRCLE_KEY })
        of<EditTextPreference>("name").apply {
            text = state.name
            summary = nameLine()
        }
        val now = profile
        choose("grid", now.parseAllGridOptions(context).firstOrNull { it.numColumns == now.numColumns && it.numRows == now.numRows }?.let { found ->
            of<app.cosmic.pages.ChoicePreference>("grid").run { values.getOrNull(names.indexOf(getString(R.string.cosmic_set_grid_of, found.numColumns, found.numRows))) }
        })
        tick("lock", prefs.lockHomeScreen.firstCached())
        tick("add", SessionCommitReceiver.isEnabled(context, Process.myUserHandle()))
        choose("menu", prefs.homeMenuStyle.firstCached())
        tick("discover", prefs.discover.firstCached())
        of<Preference>("dots").setSummary(Dots.of(context).note)
    }

    private fun nameLine() = state.name.ifBlank { getString(R.string.cosmic_name_note) }
}

/** Notification dots belong to the phone. This is where they stand. */
private enum class Dots(val note: Int) {
    ON(R.string.notification_dots_desc_on),
    OFF(R.string.notification_dots_desc_off),
    NO_ACCESS(R.string.title_missing_notification_access);

    companion object {
        fun of(context: Context): Dots {
            if (!SettingsCache.INSTANCE.get(context).getValue(SettingsCache.NOTIFICATION_BADGING_URI)) return OFF
            val listeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val ours = ComponentName(context, NotificationListener::class.java)
            return if (listeners.split(':').any { ComponentName.unflattenFromString(it) == ours }) ON else NO_ACCESS
        }

        fun settings() = Intent("android.settings.NOTIFICATION_SETTINGS")
            .putExtra(":settings:show_fragment_args", bundleOf(":settings:fragment_args_key" to "notification_badging"))
    }
}
